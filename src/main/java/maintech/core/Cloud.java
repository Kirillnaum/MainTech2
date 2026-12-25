package maintech.core;

import java.io.*;
import java.util.*;

import maintech.core.Model.*;

/**
 * MainCloud: единственный источник истины на сервере. Все изменения проходят через
 * {@link #handle}, где actor берётся из сетевого соединения, а не из пакета.
 * Не потокобезопасен: вызывать только из серверного потока.
 */
public final class Cloud {
    public interface Sink {
        void notify(UUID to, String type, String title, String body);
        void refresh(UUID player);
        /** Есть ли у игрока заряженное устройство. */
        default boolean hasDevice(UUID player) { return true; }
    }

    static final int MAX_TEXT = 200, MAX_NOTE = 600, MAX_MESSAGES = 5000, MAX_POSTS = 500, MAX_VIDEOS = 500;
    private static final Set<String> PERSONAL = Set.of("bookmarks", "web_history", "reminders",
            "pc_games", "pc_scores", "pc_chess", "pc_puzzle", "pc_wall");
    static final long RING_MILLIS = 30_000, STORY_MILLIS = 86_400_000L;

    private static final class Call {
        UUID caller, callee;
        boolean active;
        long since;
    }

    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final List<Message> messages = new ArrayList<>();
    private final List<Post> posts = new ArrayList<>();
    private final Map<String, Video> videos = new LinkedHashMap<>();
    private final Map<String, Stats> stats = new HashMap<>();
    private long nextId = 1;

    private final Set<UUID> online = new HashSet<>();
    private final List<Call> activeCalls = new ArrayList<>();
    private final Map<UUID, long[]> rate = new HashMap<>();
    private Sink sink = new Sink() {
        public void notify(UUID to, String type, String title, String body) {}
        public void refresh(UUID player) {}
    };
    private boolean dirty;

    public void setSink(Sink sink) { this.sink = sink; }
    public boolean isDirty() { return dirty; }
    public void clearDirty() { dirty = false; }
    public Account account(UUID id) { return accounts.get(id); }

    // ---------------------------------------------------------------- подключение

    public Account join(UUID id, String name) {
        Account a = accounts.computeIfAbsent(id, key -> {
            Account created = new Account(key, name);
            created.installed.addAll(Catalog.DEFAULT_APPS);
            return created;
        });
        a.name = name;
        online.add(id);
        dirty = true;
        deliver(id);
        long unread = messages.stream().filter(m -> m.to.equals(id) && m.status != Message.READ).count();
        if (unread > 0) sink.notify(id, "message", "Сообщения", "Непрочитанных: " + unread);
        return a;
    }

    private void deliver(UUID id) {
        if (!network(accounts.get(id))) return;
        for (Message m : messages) if (m.to.equals(id) && m.status == Message.SENT) {
            m.status = Message.DELIVERED;
            if (online.contains(m.from)) sink.refresh(m.from);
        }
    }

    /** Есть ли связь: не авиарежим и включён Wi-Fi или сотовая сеть. */
    public static boolean network(Account a) {
        return !a.setting("airplane", "0").equals("1")
                && (!a.setting("wifi", "1").equals("0") || !a.setting("cell", "1").equals("0"));
    }

    public void leave(UUID id, long now) {
        Call call = callOf(id);
        if (call != null) finish(call, call.active ? CallEntry.ANSWERED : CallEntry.MISSED, now);
        online.remove(id);
        rate.remove(id);
    }

    public void tick(long now) {
        for (Call c : new ArrayList<>(activeCalls))
            if (!c.active && now - c.since >= RING_MILLIS) finish(c, CallEntry.MISSED, now);
    }

    // ---------------------------------------------------------------- операции

    /** @return false, если запрос отклонён проверкой сервера. */
    public boolean handle(UUID actor, String op, List<String> args, long now) {
        Account me = accounts.get(actor);
        if (me == null || !online.contains(actor) || !allow(actor, now)) return false;
        if (me.loggedOut && !op.equals("login") && !op.equals("sync")) return false;
        try {
            boolean ok = apply(me, op, args, now);
            if (ok) {
                if (!op.equals("sync")) dirty = true;
                sink.refresh(actor);
            }
            return ok;
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            return false; // неверные аргументы от клиента
        }
    }

    private boolean allow(UUID actor, long now) {
        long[] window = rate.computeIfAbsent(actor, k -> new long[] {now, 0});
        if (now - window[0] >= 1000) { window[0] = now; window[1] = 0; }
        return ++window[1] <= 20;
    }

    private boolean apply(Account me, String op, List<String> a, long now) {
        if (Set.of("msg", "call", "accept", "publish", "post", "like", "comment", "sub").contains(op) && !network(me))
            return false;
        switch (op) {
            case "sync": return true;
            case "login": me.loggedOut = false; return true;
            case "logout": {
                Call c = callOf(me.id);
                if (c != null) finish(c, c.active ? CallEntry.ANSWERED : CallEntry.CANCELLED, now);
                me.loggedOut = true;
                return true;
            }
            case "setting": {
                if (!Set.of("dark", "wallpaper", "volume", "notify", "snake_best", "airplane", "wifi", "cell", "brightness").contains(a.get(0))) return false;
                me.settings.put(a.get(0), Integer.toString(Math.max(0, Math.min(100, Integer.parseInt(a.get(1))))));
                if (!network(me)) {
                    Call c = callOf(me.id);
                    if (c != null) finish(c, c.active ? CallEntry.ANSWERED : CallEntry.CANCELLED, now);
                } else deliver(me.id);
                return true;
            }
            case "data": { // личные списки приложений, синхронизируются вместе с аккаунтом
                if (!PERSONAL.contains(a.get(0))) return false;
                String value = a.get(1).replace('\u00a7', ' ');
                me.settings.put(a.get(0), value.length() > 1000 ? value.substring(0, 1000) : value);
                return true;
            }
            case "reset_settings":
                me.settings.keySet().removeIf(k -> !PERSONAL.contains(k) || k.equals("trash"));
                deliver(me.id);
                return true;
            case "install": return Catalog.MARKET_APPS.contains(a.get(0)) && me.installed.add(a.get(0));
            case "uninstall": return me.installed.remove(a.get(0));
            case "contact_add": {
                UUID other = UUID.fromString(a.get(0));
                return accounts.containsKey(other) && !other.equals(me.id) && me.contacts.add(other);
            }
            case "contact_del": return me.contacts.remove(UUID.fromString(a.get(0)));
            case "msg": return send(me, UUID.fromString(a.get(0)), clean(a.get(1), MAX_TEXT), now);
            case "read": return read(me, UUID.fromString(a.get(0)));
            case "note_save": {
                int index = Integer.parseInt(a.get(0));
                String text = clean(a.get(1), MAX_NOTE);
                if (text.isEmpty()) return false;
                if (index < 0) { if (me.notes.size() >= 30) return false; me.notes.add(0, text); }
                else me.notes.set(index, text);
                return true;
            }
            case "note_del": { // удалённая заметка попадает в корзину
                String removed = me.notes.remove(Integer.parseInt(a.get(0))).replace('\n', ' ');
                String trash = removed + "\n" + me.setting("trash", "");
                me.settings.put("trash", trash.substring(0, Math.min(3000, trash.length())));
                return true;
            }
            case "note_restore": {
                List<String> trash = new ArrayList<>(Arrays.asList(me.setting("trash", "").split("\n")));
                String text = trash.remove(Integer.parseInt(a.get(0)));
                if (text.isEmpty() || me.notes.size() >= 30) return false;
                me.notes.add(0, text);
                me.settings.put("trash", String.join("\n", trash));
                return true;
            }
            case "trash_clear": me.settings.remove("trash"); return true;
            case "watch": return watch(me, a.get(0));
            case "like": return like(me, a.get(0), now);
            case "save": {
                if (video(a.get(0)) == null) return false;
                if (!me.saved.remove(a.get(0))) { me.saved.add(a.get(0)); interest(me, video(a.get(0)).category, 2); }
                return true;
            }
            case "sub": return subscribe(me, a.get(0));
            case "comment": return comment(me, a.get(0), clean(a.get(1), MAX_TEXT), now);
            case "publish": {
                int category = Integer.parseInt(a.get(0));
                String title = clean(a.get(2), 60), text = clean(a.get(3), MAX_TEXT);
                if (category < 0 || category >= Catalog.CATEGORIES.length || title.isEmpty()) return false;
                String id = "u" + nextId++;
                videos.put(id, new Video(id, me.id, me.name, title, text.isEmpty() ? title : text, category, a.get(1).equals("1"), now));
                if (videos.size() > MAX_VIDEOS) {
                    String oldest = videos.keySet().iterator().next();
                    videos.remove(oldest); stats.remove(oldest);
                }
                return true;
            }
            case "post": {
                int picture = Integer.parseInt(a.get(0));
                String text = clean(a.get(2), MAX_TEXT);
                if (picture < 0 || picture >= Catalog.CATEGORIES.length) return false;
                posts.add(new Post("p" + nextId++, me.id, text, picture, a.get(1).equals("1"), now));
                if (posts.size() > MAX_POSTS) stats.remove(posts.remove(0).id);
                return true;
            }
            case "call": return startCall(me, UUID.fromString(a.get(0)), now);
            case "accept": {
                Call c = callOf(me.id);
                if (c == null || c.active || !c.callee.equals(me.id)) return false;
                c.active = true; c.since = now;
                sink.refresh(c.caller);
                return true;
            }
            case "hangup": {
                Call c = callOf(me.id);
                if (c == null) return false;
                finish(c, c.active ? CallEntry.ANSWERED : c.callee.equals(me.id) ? CallEntry.REJECTED : CallEntry.CANCELLED, now);
                return true;
            }
            case "calls_clear": me.calls.clear(); return true;
            default: return false;
        }
    }

    private static String clean(String s, int max) {
        String t = s.replace('\u00a7', ' ').strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

    private boolean send(Account me, UUID to, String text, long now) {
        Account other = accounts.get(to);
        if (other == null || to.equals(me.id) || text.isEmpty()) return false;
        boolean here = online.contains(to) && !other.loggedOut && network(other) && sink.hasDevice(to);
        messages.add(new Message(me.id, to, text, now, here ? Message.DELIVERED : Message.SENT));
        if (messages.size() > MAX_MESSAGES) messages.remove(0);
        if (here) { sink.notify(to, "message", me.name, text); sink.refresh(to); }
        return true;
    }

    private boolean read(Account me, UUID peer) {
        boolean changed = false;
        for (Message m : messages)
            if (m.to.equals(me.id) && m.from.equals(peer) && m.status != Message.READ) { m.status = Message.READ; changed = true; }
        if (changed && online.contains(peer)) sink.refresh(peer);
        return changed;
    }

    private Video video(String id) {
        Video v = Catalog.VIDEOS.get(id);
        return v != null ? v : videos.get(id);
    }

    private Post post(String id) {
        for (Post p : posts) if (p.id.equals(id)) return p;
        return null;
    }

    private static void interest(Account a, int category, double amount) {
        a.interests.merge(category, amount, Double::sum);
    }

    private boolean watch(Account me, String id) {
        Video v = video(id);
        if (v == null) return false;
        me.interests.replaceAll((k, w) -> w * 0.95); // старые интересы постепенно угасают
        interest(me, v.category, 1);
        me.history.remove(id);
        me.history.add(0, id);
        if (me.history.size() > 100) me.history.remove(me.history.size() - 1);
        return true;
    }

    private boolean like(Account me, String id, long now) {
        Video v = video(id);
        Post p = v == null ? post(id) : null;
        if (v == null && p == null) return false;
        Stats s = stats.computeIfAbsent(id, k -> new Stats());
        if (s.likes.remove(me.id)) { me.liked.remove(id); return true; }
        s.likes.add(me.id);
        me.liked.add(id);
        if (v != null) interest(me, v.category, 3);
        alert(v != null ? v.author : p.author, me, "like", "Новый лайк", me.name + " оценил вашу запись");
        return true;
    }

    private boolean comment(Account me, String id, String text, long now) {
        Video v = video(id);
        Post p = v == null ? post(id) : null;
        if ((v == null && p == null) || text.isEmpty()) return false;
        Stats s = stats.computeIfAbsent(id, k -> new Stats());
        s.comments.add(new Comment(me.name, text, now));
        if (s.comments.size() > 100) s.comments.remove(0);
        alert(v != null ? v.author : p.author, me, "comment", "Новый комментарий", me.name + ": " + text);
        return true;
    }

    private boolean subscribe(Account me, String key) {
        if (me.subscriptions.remove(key)) return true;
        if (key.startsWith("u:")) {
            UUID other = UUID.fromString(key.substring(2));
            if (!accounts.containsKey(other) || other.equals(me.id)) return false;
            me.subscriptions.add(key);
            alert(other, me, "follower", "Новый подписчик", me.name);
            return true;
        }
        Video first = Catalog.VIDEOS.values().stream().filter(v -> v.channelKey().equals(key)).findFirst().orElse(null);
        if (first == null) return false;
        me.subscriptions.add(key);
        interest(me, first.category, 2);
        return true;
    }

    private void alert(UUID to, Account from, String type, String title, String body) {
        if (!to.equals(from.id) && online.contains(to) && network(accounts.get(to))) { sink.notify(to, type, title, body); sink.refresh(to); }
    }

    // ---------------------------------------------------------------- звонки

    private Call callOf(UUID id) {
        for (Call c : activeCalls) if (c.caller.equals(id) || c.callee.equals(id)) return c;
        return null;
    }

    private boolean startCall(Account me, UUID to, long now) {
        Account other = accounts.get(to);
        if (other == null || to.equals(me.id) || callOf(me.id) != null) return false;
        if (!online.contains(to) || other.loggedOut || !network(other) || !sink.hasDevice(to) || callOf(to) != null) {
            log(me, new CallEntry(to, false, CallEntry.MISSED, 0, now));
            log(other, new CallEntry(me.id, true, CallEntry.MISSED, 0, now));
            sink.notify(me.id, "call", "Абонент недоступен", other.name);
            if (online.contains(to)) sink.notify(to, "call", "Пропущенный вызов", me.name);
            return true;
        }
        Call c = new Call();
        c.caller = me.id; c.callee = to; c.since = now;
        activeCalls.add(c);
        sink.notify(to, "ring", "Входящий звонок", me.name);
        sink.refresh(to);
        return true;
    }

    private static void log(Account a, CallEntry e) {
        a.calls.add(0, e);
        if (a.calls.size() > 50) a.calls.remove(a.calls.size() - 1);
    }

    private void finish(Call c, int result, long now) {
        activeCalls.remove(c);
        int seconds = c.active ? (int) ((now - c.since) / 1000) : 0;
        Account caller = accounts.get(c.caller), callee = accounts.get(c.callee);
        log(caller, new CallEntry(c.callee, false, result, seconds, now));
        log(callee, new CallEntry(c.caller, true, result, seconds, now));
        if (result == CallEntry.MISSED) sink.notify(c.callee, "call", "Пропущенный вызов", caller.name);
        sink.refresh(c.caller);
        sink.refresh(c.callee);
        dirty = true;
    }

    // ---------------------------------------------------------------- выдача данных

    public Snapshot snapshot(UUID id, long now) {
        Account me = accounts.get(id);
        Snapshot s = new Snapshot();
        if (me.loggedOut) {
            s.me = new Account(id, me.name);
            s.me.loggedOut = true;
            return s;
        }
        s.me = me;
        Map<String, Integer> followers = new HashMap<>();
        for (Account a : accounts.values()) for (String key : a.subscriptions) followers.merge(key, 1, Integer::sum);
        for (Account a : accounts.values())
            s.people.add(new Snapshot.Person(a.id, a.name, online.contains(a.id), followers.getOrDefault("u:" + a.id, 0)));

        List<Message> mine = messages.stream().filter(m -> m.from.equals(id) || m.to.equals(id)).toList();
        s.messages.addAll(mine.subList(Math.max(0, mine.size() - 150), mine.size()));

        for (int i = posts.size() - 1; i >= 0 && s.posts.size() < 40; i--) {
            Post p = posts.get(i);
            if (!p.story || now - p.time < STORY_MILLIS) s.posts.add(p);
        }
        List<Video> user = new ArrayList<>(videos.values());
        Collections.reverse(user);
        s.videos.addAll(user.subList(0, Math.min(40, user.size())));

        List<Video> all = new ArrayList<>(s.videos);
        all.addAll(Catalog.VIDEOS.values());
        all.sort(Comparator.comparingDouble((Video v) -> -score(me, v)).thenComparing(v -> v.id));
        for (Video v : all) s.recommended.add(v.id);

        Set<String> visible = new LinkedHashSet<>(s.recommended);
        for (Post p : s.posts) visible.add(p.id);
        for (String key : visible) {
            Stats full = stats.get(key);
            if (full == null) continue;
            Stats cut = new Stats();
            cut.likes.addAll(full.likes);
            cut.comments.addAll(full.comments.subList(Math.max(0, full.comments.size() - 8), full.comments.size()));
            s.stats.put(key, cut);
        }

        Call c = callOf(id);
        if (c != null) {
            s.callState = c.active ? 3 : c.caller.equals(id) ? 1 : 2;
            s.callPeer = c.caller.equals(id) ? c.callee : c.caller;
            s.callSince = c.since;
        }
        return s;
    }

    /** Чем больше интерес к категории и чем новее для игрока ролик, тем выше он в ленте. */
    private double score(Account a, Video v) {
        double total = a.interests.values().stream().mapToDouble(Double::doubleValue).sum();
        double score = total == 0 ? 0 : 10 * a.interests.getOrDefault(v.category, 0.0) / total;
        if (a.subscriptions.contains(v.channelKey())) score += 3;
        if (a.history.contains(v.id)) score -= 4;
        Stats s = stats.get(v.id);
        if (s != null) score += Math.min(2, s.likes.size() * 0.2);
        return score;
    }

    // ---------------------------------------------------------------- сериализация

    byte[] serialize() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bytes);
        o.writeLong(nextId);
        Io.list(o, accounts.values(), (out, a) -> a.write(out));
        Io.list(o, messages, (out, m) -> m.write(out));
        Io.list(o, posts, (out, p) -> p.write(out));
        Io.list(o, videos.values(), (out, v) -> v.write(out));
        Io.list(o, stats.entrySet(), (out, e) -> { out.writeUTF(e.getKey()); e.getValue().write(out); });
        return bytes.toByteArray();
    }

    static Cloud deserialize(byte[] data) throws IOException {
        DataInputStream i = new DataInputStream(new ByteArrayInputStream(data));
        Cloud c = new Cloud();
        c.nextId = i.readLong();
        for (Account a : Io.list(i, Account::read)) c.accounts.put(a.id, a);
        c.messages.addAll(Io.list(i, Message::read));
        c.posts.addAll(Io.list(i, Post::read));
        for (Video v : Io.list(i, Video::read)) c.videos.put(v.id, v);
        for (int n = i.readInt(); n > 0; n--) c.stats.put(i.readUTF(), Stats.read(i));
        return c;
    }
}
