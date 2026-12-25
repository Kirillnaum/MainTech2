package maintech.client;

import java.util.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.lwjgl.glfw.GLFW;

import maintech.PhoneItem;
import maintech.core.Catalog;
import maintech.core.Model;
import maintech.core.Snapshot;
import maintech.net.Net;

import static maintech.client.PhoneScreen.*;

/** MainApps: содержимое всех приложений телефона. */
final class Apps {
    record Info(String title, int color) {}

    private static final int BLUE = 0xFF0A84FF, RED = 0xFFFF453A, GREEN = 0xFF30D158, GRAY = 0xFF636366;

    static Info info(String id) {
        return switch (id) {
            case "phone" -> new Info("Телефон", GREEN);
            case "messages" -> new Info("Чаты", 0xFF34C759);
            case "browser" -> new Info("Браузер", GRAY);
            case "music" -> new Info("Музыка", GRAY);
            case "calendar" -> new Info("Календарь", GRAY);
            case "photos" -> new Info("Фото", GRAY);
            case "camera" -> new Info("Камера", GRAY);
            case "maps" -> new Info("Карты", GRAY);
            case "reminders" -> new Info("Напоминания", GRAY);
            case "clock" -> new Info("Часы", GRAY);
            case "news" -> new Info("News", GRAY);
            case "health" -> new Info("Здоровье", GRAY);
            case "wallet" -> new Info("Кошелёк", GRAY);
            case "market" -> new Info("Market", GRAY);
            case "settings" -> new Info("Настройки", GRAY);
            case "tube" -> new Info("MainTube", GRAY);
            case "tiktok" -> new Info("MainTikTok", GRAY);
            case "social" -> new Info("Social", GRAY);
            case "calc" -> new Info("Калькулятор", GRAY);
            case "notes" -> new Info("Заметки", GRAY);
            case "weather" -> new Info("Погода", GRAY);
            case "snake" -> new Info("Змейка", GRAY);
            default -> new Info(id, GRAY);
        };
    }

    private final PhoneScreen screen;
    private final Ui ui;
    private final SystemApps system;
    private final SettingsApp settings;
    final PcApps pcApps;
    private String tab = "";
    private int category = -1, formCategory, shortIndex;
    private long playStart;
    private String calcShown = "0", calcOp = "";
    private double calcAcc;
    private boolean calcFresh = true;
    private final Deque<int[]> snake = new ArrayDeque<>();
    private int dx = 1, dy, nextDx = 1, nextDy, foodX, foodY, score, snakeTicks;
    private boolean alive;

    Apps(PhoneScreen screen) {
        this.screen = screen;
        this.ui = screen.ui;
        this.system = new SystemApps(screen, this);
        this.settings = new SettingsApp(screen);
        this.pcApps = new PcApps(screen);
    }

    private Snapshot data() { return ClientState.data; }

    void opened() {
        playStart = System.currentTimeMillis();
        if (screen.app.equals("messages") && !screen.arg.isEmpty()) ui.scroll = 100_000; // к последним сообщениям
        if (screen.app.equals("video")) Net.send("watch", screen.arg);
        if (screen.app.equals("tiktok")) watchShort();
        if (screen.app.equals("tube") || screen.app.equals("phone")) tab = "";
        if (screen.app.equals("snake")) resetSnake();
    }

    private void go(String app, String arg) { screen.open(app, arg); }

    private void header(String title, Runnable back) {
        if (back != null) ui.button(6, 22, 18, 14, "<", ui.card, back);
        ui.center(Ui.fit(title, 100), W / 2, 25, ui.text);
    }

    private int scrollFrom(int top) { return ui.beginScroll(top, BOTTOM, screen.originX, screen.originY, screen.scale); }

    private void tabs(int y, String... pairs) {
        int w = (W - 12) / (pairs.length / 2);
        for (int i = 0; i < pairs.length; i += 2) {
            String id = pairs[i];
            ui.button(6 + i / 2 * w, y, w - 2, 14, pairs[i + 1], tab.equals(id) ? BLUE : ui.card, () -> { tab = id; ui.scroll = 0; });
        }
    }

    void render(String app, String arg) {
        if (screen.pc != null && pcApps.render(app)) return;
        if (system.render(app, arg)) return;
        switch (app) {
            case "settings" -> settings.render(arg);
            case "phone" -> phone();
            case "messages" -> { if (arg.isEmpty()) chats(); else chat(UUID.fromString(arg)); }
            case "market" -> market();
            case "tube" -> tube();
            case "video" -> video(arg);
            case "channel" -> channel(arg);
            case "tiktok" -> tiktok();
            case "upload" -> upload();
            case "social" -> social();
            case "newpost" -> newPost();
            case "post" -> postPage(arg);
            case "calc" -> calc();
            case "notes" -> { if (arg.isEmpty()) notes(); else noteEditor(Integer.parseInt(arg)); }
            case "weather" -> weather();
            case "snake" -> snake();
            default -> go("home", "");
        }
    }

    void submit(String field) {
        if (system.submit(field)) return;
        switch (field) {
            case "msg" -> {
                if (!ui.value("msg").isEmpty()) {
                    Net.send("msg", screen.arg, ui.value("msg"));
                    ui.fields.remove("msg");
                    ui.scroll = 100_000;
                }
            }
            case "comment" -> {
                if (!ui.value("comment").isEmpty()) {
                    Net.send("comment", screen.arg, ui.value("comment"));
                    ui.fields.remove("comment");
                }
            }
            default -> ui.focus = null;
        }
    }

    // ------------------------------------------------------------ телефон и чаты

    void call() {
        Snapshot s = data();
        ui.g.fillGradient(2, 2, W - 2, H - 2, 0xFF1C2541, 0xFF050810);
        String name = ClientState.name(s.callPeer);
        Ui.rounded(ui.g, W / 2 - 25, 60, 50, 50, 25, GRAY);
        ui.center(name.substring(0, 1).toUpperCase(), W / 2, 81, 0xFFFFFFFF);
        ui.center(name, W / 2, 122, 0xFFFFFFFF);
        long seconds = Math.max(0, (System.currentTimeMillis() - s.callSince) / 1000);
        String status = s.callState == 1 ? "Вызов..." : s.callState == 2 ? "Входящий звонок"
                : String.format("%02d:%02d", seconds / 60, seconds % 60);
        ui.center(status, W / 2, 138, 0xFFAEAEB2);
        if (s.callState == 2) {
            ui.button(14, 250, 62, 24, "Отклонить", RED, () -> Net.send("hangup"));
            ui.button(84, 250, 62, 24, "Принять", GREEN, () -> Net.send("accept"));
        } else {
            ui.center("(без передачи голоса)", W / 2, 154, 0xFF636366);
            ui.button(48, 250, 64, 24, "Отбой", RED, () -> Net.send("hangup"));
        }
    }

    private void phone() {
        header("Телефон", () -> go("home", ""));
        if (tab.isEmpty()) tab = "contacts";
        tabs(40, "contacts", "Контакты", "all", "Все", "history", "История");
        int y = scrollFrom(58);
        if (tab.equals("history")) {
            String[] results = {"принят", "пропущен", "отклонён", "отменён"};
            if (data().me.calls.isEmpty()) ui.center("Вызовов пока нет", W / 2, y + 20, ui.sub);
            else {
                ui.button(40, y, 80, 14, "Очистить", ui.card, () -> Net.send("calls_clear"));
                y += 18;
            }
            for (Model.CallEntry c : data().me.calls) {
                Ui.rounded(ui.g, 6, y, W - 12, 26, 6, ui.card);
                boolean missed = c.incoming && c.result == Model.CallEntry.MISSED;
                ui.label(Ui.fit((c.incoming ? "\u2199 " : "\u2197 ") + ClientState.name(c.peer), 140), 12, y + 4, missed ? RED : ui.text);
                ui.label(results[c.result] + (c.seconds > 0 ? ", " + c.seconds + " с" : ""), 12, y + 15, ui.sub);
                ui.click(6, y, W - 12, 26, () -> Net.send("call", c.peer.toString()));
                y += 29;
            }
        } else {
            for (Snapshot.Person p : data().people) {
                boolean contact = data().me.contacts.contains(p.id);
                if (p.id.equals(data().me.id) || tab.equals("contacts") && !contact) continue;
                Ui.rounded(ui.g, 6, y, W - 12, 24, 6, ui.card);
                ui.label(Ui.fit((p.online ? "\u25CF " : "\u25CB ") + p.name, 72), 11, y + 8, p.online ? ui.text : ui.sub);
                ui.button(88, y + 4, 20, 16, "\u260E", GREEN, () -> Net.send("call", p.id.toString()));
                ui.button(111, y + 4, 20, 16, "\u2709", BLUE, () -> go("messages", p.id.toString()));
                ui.button(134, y + 4, 16, 16, contact ? "-" : "+", GRAY,
                        () -> Net.send(contact ? "contact_del" : "contact_add", p.id.toString()));
                y += 27;
            }
            if (tab.equals("contacts") && data().me.contacts.isEmpty()) ui.center("Добавьте на вкладке «Все»", W / 2, y + 20, ui.sub);
        }
        ui.endScroll(y);
    }

    private void chats() {
        header("Сообщения", () -> go("home", ""));
        LinkedHashMap<UUID, Model.Message> last = new LinkedHashMap<>();
        for (int i = data().messages.size() - 1; i >= 0; i--) {
            Model.Message m = data().messages.get(i);
            last.putIfAbsent(m.from.equals(data().me.id) ? m.to : m.from, m);
        }
        for (UUID contact : data().me.contacts) if (!last.containsKey(contact)) last.put(contact, null);
        int y = scrollFrom(40);
        for (var entry : last.entrySet()) {
            UUID peer = entry.getKey();
            Ui.rounded(ui.g, 6, y, W - 12, 28, 6, ui.card);
            ui.label(Ui.fit(ClientState.name(peer), 110), 12, y + 5, ui.text);
            ui.label(entry.getValue() == null ? "Нет сообщений" : Ui.fit(entry.getValue().text, 120), 12, y + 17, ui.sub);
            int unread = ClientState.unread(peer);
            if (unread > 0) ui.label("\u25CF" + unread, 130, y + 5, BLUE);
            ui.click(6, y, W - 12, 28, () -> go("messages", peer.toString()));
            y += 31;
        }
        if (last.isEmpty()) ui.center("Выберите контакт в «Телефоне»", W / 2, y + 30, ui.sub);
        ui.endScroll(y);
    }

    private void chat(UUID peer) {
        header(ClientState.name(peer), () -> go("messages", ""));
        if (ClientState.unread(peer) > 0 && System.currentTimeMillis() - playStart > 300) {
            playStart = System.currentTimeMillis();
            Net.send("read", peer.toString());
        }
        int y = ui.beginScroll(40, BOTTOM - 22, screen.originX, screen.originY, screen.scale);
        String[] status = {"отправлено", "доставлено", "прочитано"};
        for (Model.Message m : data().messages) {
            boolean mine = m.from.equals(data().me.id) && m.to.equals(peer);
            if (!mine && !m.from.equals(peer)) continue;
            int lines = Ui.font().split(net.minecraft.network.chat.Component.literal(m.text), 104).size();
            int h = lines * 10 + 6, x = mine ? 40 : 8;
            Ui.rounded(ui.g, x, y, 112, h, 7, mine ? BLUE : ui.card);
            ui.paragraph(m.text, x + 4, y + 4, 104, mine ? 0xFFFFFFFF : ui.text);
            String time = new java.text.SimpleDateFormat("HH:mm").format(new Date(m.time));
            ui.label(mine ? time + " " + status[m.status] : time, x + 2, y + h + 1, ui.sub);
            y += h + 13;
        }
        ui.endScroll(y);
        ui.field("msg", 6, BOTTOM - 18, 126, "Сообщение");
        ui.button(135, BOTTOM - 18, 19, 16, "\u2191", BLUE, () -> submit("msg"));
    }

    // ------------------------------------------------------------ Market и настройки

    private void market() {
        header("MainMarket", () -> go("home", ""));
        int y = scrollFrom(40);
        for (String id : Catalog.MARKET_APPS) {
            Info app = info(id);
            boolean installed = data().me.installed.contains(id);
            Ui.rounded(ui.g, 6, y, W - 12, 30, 7, ui.card);
            Gfx.icon(ui.g, id, 11, y + 4, 22);
            ui.label(app.title(), 38, y + 11, ui.text);
            ui.button(100, y + 7, 50, 16, installed ? "Удалить" : "Скачать", installed ? GRAY : BLUE,
                    () -> Net.send(installed ? "uninstall" : "install", id));
            y += 33;
        }
        ui.endScroll(y);
    }

    // ------------------------------------------------------------ видео

    private Model.Video find(String id) {
        Model.Video v = Catalog.VIDEOS.get(id);
        if (v != null) return v;
        for (Model.Video u : data().videos) if (u.id.equals(id)) return u;
        return null;
    }

    private int likes(String id) {
        Model.Stats s = data().stats.get(id);
        return s == null ? 0 : s.likes.size();
    }

    /** Анимированная сцена ролика: своя для каждой категории. */
    private void scene(int category, int x, int y, int w, int h, long time) {
        int t = (int) (time / 40);
        var g = ui.g;
        switch (category) {
            case 0 -> { // дорога
                g.fillGradient(x, y, x + w, y + h, 0xFF5AB0FF, 0xFFBFE3FF);
                g.fill(x, y + h * 2 / 3, x + w, y + h, 0xFF3A3A3C);
                for (int i = 0; i < w; i += 24) g.fill(x + Math.floorMod(i - t * 3, w), y + h * 5 / 6, x + Math.min(w, Math.floorMod(i - t * 3, w) + 12), y + h * 5 / 6 + 2, 0xFFFFFFFF);
                int cx = x + w / 3, cy = y + h * 2 / 3 - 4 + (t / 4 % 2);
                g.fill(cx, cy, cx + 36, cy + 10, 0xFFFF3B30);
                g.fill(cx + 8, cy - 8, cx + 26, cy, 0xFFCC2A22);
                g.fill(cx + 4, cy + 8, cx + 12, cy + 14, 0xFF000000);
                g.fill(cx + 25, cy + 8, cx + 33, cy + 14, 0xFF000000);
            }
            case 1 -> { // растущая постройка
                g.fillGradient(x, y, x + w, y + h, 0xFF87CEEB, 0xFFDFF3FF);
                g.fill(x, y + h - 10, x + w, y + h, 0xFF4C9A2A);
                int blocks = t / 4 % 33;
                for (int i = 0; i < Math.min(blocks, 30); i++) {
                    int bx = x + w / 2 - 30 + i % 6 * 10, by = y + h - 20 - i / 6 * 10;
                    g.fill(bx, by, bx + 9, by + 9, i / 6 == 4 ? 0xFFA0522D : 0xFFC9B18B);
                }
            }
            case 2 -> { // космос
                g.fill(x, y, x + w, y + h, 0xFF05051A);
                for (int i = 0; i < 40; i++) {
                    int sx = x + Math.floorMod(i * 37 - t * (1 + i % 3), w), sy = y + Math.floorMod(i * 53, h);
                    g.fill(sx, sy, sx + 1, sy + 1, 0xFFFFFFFF);
                }
                Ui.rounded(g, x + w * 2 / 3, y + h / 5, 24, 24, 12, 0xFFB48CFF);
                int ry = y + h - 20 - t % Math.max(1, h - 24);
                g.fill(x + w / 3, ry, x + w / 3 + 8, ry + 16, 0xFFE5E5EA);
                g.fill(x + w / 3 + 2, ry + 16, x + w / 3 + 6, ry + 20, 0xFFFF9F0A);
            }
            case 3 -> { // природа
                g.fillGradient(x, y, x + w, y + h, 0xFFFFB6C1, 0xFFFFF0D0);
                g.fill(x, y + h - 12, x + w, y + h, 0xFF4C9A2A);
                for (int i = 0; i < 3; i++) {
                    int tx = x + 16 + i * w / 3;
                    g.fill(tx, y + h - 34, tx + 5, y + h - 12, 0xFF6B4226);
                    Ui.rounded(g, tx - 12, y + h - 54, 30, 24, 10, 0xFFFF8FB1);
                }
                for (int i = 0; i < 14; i++) {
                    int px = x + Math.floorMod(i * 29 + t, w - 2), py = y + Math.floorMod(i * 17 + t, h - 2);
                    g.fill(px, py, px + 2, py + 2, 0xFFFF5C8A);
                }
            }
            case 4 -> { // кухня
                g.fill(x, y, x + w, y + h, 0xFFFFE8B0);
                g.fill(x, y + h - 14, x + w, y + h, 0xFF8B5A2B);
                Ui.rounded(g, x + w / 2 - 24, y + h - 38, 48, 26, 5, 0xFFF2C572);
                g.fill(x + w / 2 - 24, y + h - 38, x + w / 2 + 24, y + h - 32, 0xFFFFFFFF);
                for (int i = 0; i < 3; i++) {
                    int sy = y + h - 44 - Math.floorMod(t + i * 9, 24);
                    g.fill(x + w / 2 - 12 + i * 12, sy, x + w / 2 - 10 + i * 12, sy + 5, 0x99FFFFFF);
                }
            }
            default -> { // паркур
                g.fill(x, y, x + w, y + h, 0xFF2D2A4A);
                for (int i = 0; i < 6; i++) {
                    int px = x + Math.floorMod(i * 32 - t * 2, w - 16);
                    g.fill(px, y + h - 16 - i % 3 * 8, px + 16, y + h - 10 - i % 3 * 8, 0xFF5E5CE6);
                }
                int jump = (int) (Math.abs(Math.sin(t / 6.0)) * 24);
                g.fill(x + w / 3, y + h - 40 - jump, x + w / 3 + 10, y + h - 26 - jump, 0xFF30D158);
            }
        }
    }

    private void caption(Model.Video v, int cx, int y) {
        String[] frames = v.text.split("\\|");
        int frame = (int) ((System.currentTimeMillis() - playStart) / 2500 % Math.max(1, frames.length));
        String s = frames.length == 0 ? v.title : Ui.fit(frames[frame], 140);
        int w = Ui.font().width(s) + 8;
        ui.g.fill(cx - w / 2, y - 2, cx + w / 2, y + 10, 0xAA000000);
        ui.center(s, cx, y, 0xFFFFFFFF);
    }

    private int videoCard(int y, Model.Video v) {
        scene(v.category, 8, y, 144, 56, 0);
        ui.label(Ui.fit(v.title, 144), 8, y + 60, ui.text);
        ui.label(Ui.fit(v.channel + " \u00b7 \u2764 " + likes(v.id), 144), 8, y + 71, ui.sub);
        ui.click(8, y, 144, 80, () -> go("video", v.id));
        return y + 86;
    }

    private void tube() {
        header("MainTube", () -> go("home", ""));
        ui.button(134, 22, 20, 14, "+", RED, () -> go("upload", "0"));
        if (tab.isEmpty()) tab = "home";
        tabs(40, "home", "Лента", "subs", "Подп.", "history", "Истор.", "saved", "Сохр.", "me", "Мои");
        ui.field("search", 6, 57, 92, "Поиск");
        ui.button(101, 58, 53, 14, category < 0 ? "Все темы" : Catalog.CATEGORIES[category], ui.card,
                () -> category = category + 1 >= Catalog.CATEGORIES.length ? -1 : category + 1);
        List<Model.Video> list = new ArrayList<>();
        List<String> ids = switch (tab) {
            case "history" -> data().me.history;
            case "saved" -> List.copyOf(data().me.saved);
            default -> data().recommended;
        };
        String query = ui.value("search").toLowerCase(Locale.ROOT);
        for (String id : ids) {
            Model.Video v = find(id);
            if (v == null || category >= 0 && v.category != category) continue;
            if (v.shortForm && (tab.equals("home") || tab.equals("subs"))) continue;
            if (tab.equals("subs") && !data().me.subscriptions.contains(v.channelKey())) continue;
            if (tab.equals("me") && !v.author.equals(data().me.id)) continue;
            if (!query.isEmpty() && !(v.title + " " + v.channel).toLowerCase(Locale.ROOT).contains(query)) continue;
            list.add(v);
        }
        int y = scrollFrom(76);
        for (Model.Video v : list) y = videoCard(y, v);
        if (list.isEmpty()) ui.center("Здесь пока пусто", W / 2, y + 30, ui.sub);
        ui.endScroll(y);
    }

    private int comments(int y, String id) {
        Model.Stats s = data().stats.get(id);
        ui.label("Комментарии", 8, y, ui.text);
        ui.field("comment", 6, y + 12, 126, "Написать...");
        ui.button(135, y + 12, 19, 16, "\u2191", BLUE, () -> submit("comment"));
        y += 32;
        if (s != null) for (int i = s.comments.size() - 1; i >= 0; i--) {
            ui.label(Ui.fit(s.comments.get(i).author, 144), 8, y, ui.sub);
            y += 10 + ui.paragraph(s.comments.get(i).text, 8, y + 10, 144, ui.text) + 5;
        }
        return y;
    }

    private void video(String id) {
        Model.Video v = find(id);
        header("Видео", () -> go("tube", ""));
        if (v == null) return;
        scene(v.category, 4, 40, 152, 90, System.currentTimeMillis() - playStart);
        caption(v, W / 2, 116);
        int y = scrollFrom(134);
        y += ui.paragraph(v.title, 8, y, 144, ui.text) + 3;
        boolean liked = data().me.liked.contains(id), saved = data().me.saved.contains(id);
        ui.button(8, y, 70, 15, "\u2764 " + likes(id), liked ? RED : ui.card, () -> Net.send("like", id));
        ui.button(82, y, 70, 15, saved ? "Сохранено" : "Сохранить", saved ? BLUE : ui.card, () -> Net.send("save", id));
        y += 19;
        ui.label(Ui.fit(v.channel, 66), 8, y + 4, ui.text);
        ui.click(8, y, 68, 15, () -> go("channel", v.channelKey()));
        if (!v.author.equals(data().me.id)) subscribeButton(78, y, v.channelKey());
        y = comments(y + 22, id);
        ui.endScroll(y);
    }

    private void subscribeButton(int x, int y, String key) {
        boolean on = data().me.subscriptions.contains(key);
        ui.button(x, y, 74, 15, on ? "Вы подписаны" : "Подписаться", on ? GRAY : RED, () -> Net.send("sub", key));
    }

    private Snapshot.Person person(UUID id) {
        for (Snapshot.Person p : data().people) if (p.id.equals(id)) return p;
        return null;
    }

    /** Канал/профиль: ключ "u:uuid" для игрока или "c:название" для встроенного. */
    private void channel(String key) {
        Snapshot.Person p = key.startsWith("u:") ? person(UUID.fromString(key.substring(2))) : null;
        String name = p != null ? p.name : key.substring(2);
        header("Профиль", () -> go("home", ""));
        Ui.rounded(ui.g, 8, 42, 32, 32, 16, 0xFF000000 | name.hashCode() & 0xAAAAAA | 0x222222);
        ui.center(name.substring(0, 1).toUpperCase(), 24, 54, 0xFFFFFFFF);
        ui.label(Ui.fit(name, 100), 46, 46, ui.text);
        if (p != null) ui.label("Подписчиков: " + p.followers, 46, 60, ui.sub);
        if (p == null || !p.id.equals(data().me.id)) subscribeButton(43, 80, key);
        int y = scrollFrom(100);
        List<Model.Video> all = new ArrayList<>(data().videos);
        all.addAll(Catalog.VIDEOS.values());
        for (Model.Video v : all) if (v.channelKey().equals(key)) y = videoCard(y, v);
        if (p != null) for (Model.Post post : data().posts) if (post.author.equals(p.id) && !post.story) y = postCard(y, post);
        ui.endScroll(y);
    }

    private List<Model.Video> shorts() {
        List<Model.Video> list = new ArrayList<>();
        for (String id : data().recommended) {
            Model.Video v = find(id);
            if (v != null && v.shortForm) list.add(v);
        }
        return list;
    }

    private String shortId = "";

    private void watchShort() {
        if (data() == null) return;
        List<Model.Video> list = shorts();
        if (list.isEmpty()) return;
        shortIndex = Math.floorMod(shortIndex, list.size());
        shortId = list.get(shortIndex).id;
        Net.send("watch", shortId);
        playStart = System.currentTimeMillis();
    }

    void swipe(int direction) {
        if (data() == null) return;
        List<Model.Video> list = shorts(); // лента пересортировывается, поэтому ищем текущий ролик заново
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(shortId)) shortIndex = i;
        for (int i = 1; i <= list.size(); i++) { // пропускаем только что просмотренный
            shortIndex = Math.floorMod(shortIndex + direction, list.size());
            if (!list.get(shortIndex).id.equals(shortId)) break;
        }
        watchShort();
    }

    private void tiktok() {
        Model.Video v = find(shortId);
        if (v == null) {
            header("MainTikTok", () -> go("home", ""));
            watchShort();
            return;
        }
        scene(v.category, 2, 20, W - 4, H - 34, System.currentTimeMillis() - playStart);
        ui.button(6, 24, 18, 14, "<", 0x88000000, () -> go("home", ""));
        ui.button(136, 24, 18, 14, "+", 0x88000000, () -> go("upload", "1"));
        caption(v, W / 2, 60);
        boolean liked = data().me.liked.contains(v.id);
        ui.button(128, 150, 26, 22, "\u2764" + likes(v.id), liked ? RED : 0xAA000000, () -> Net.send("like", v.id));
        ui.button(128, 176, 26, 22, "\u2709", 0xAA000000, () -> go("video", v.id));
        ui.button(128, 202, 26, 22, data().me.subscriptions.contains(v.channelKey()) ? "\u2713" : "+", 0xAA000000,
                () -> Net.send("sub", v.channelKey()));
        ui.button(128, 232, 26, 20, "\u25B2", 0xAA000000, () -> swipe(-1));
        ui.button(128, 256, 26, 20, "\u25BC", 0xAA000000, () -> swipe(1));
        ui.g.fill(6, 270, 122, 298, 0x99000000);
        ui.label(Ui.fit("@" + v.channel, 112), 9, 274, 0xFFFFFFFF);
        ui.label(Ui.fit(v.title, 112), 9, 286, 0xFFDDDDDD);
        ui.click(6, 270, 116, 28, () -> go("channel", v.channelKey()));
    }

    private void upload() {
        boolean shortForm = screen.arg.equals("1");
        header(shortForm ? "Новый короткий" : "Новое видео", () -> go(shortForm ? "tiktok" : "tube", ""));
        ui.label("Название", 8, 46, ui.sub);
        ui.field("title", 6, 58, 148, "Мой ролик");
        ui.label("Подписи к кадрам через |", 8, 80, ui.sub);
        ui.field("body", 6, 92, 148, "Старт|Полёт|Финиш");
        ui.button(6, 114, 148, 16, "Тема: " + Catalog.CATEGORIES[formCategory], ui.card,
                () -> formCategory = (formCategory + 1) % Catalog.CATEGORIES.length);
        scene(formCategory, 8, 136, 144, 80, System.currentTimeMillis());
        ui.button(30, 228, 100, 20, "Опубликовать", RED, () -> {
            if (ui.value("title").isEmpty()) return;
            Net.send("publish", Integer.toString(formCategory), shortForm ? "1" : "0", ui.value("title"), ui.value("body"));
            ui.fields.remove("title");
            ui.fields.remove("body");
            go(shortForm ? "tiktok" : "tube", "");
        });
    }

    // ------------------------------------------------------------ MainSocial

    private int postCard(int y, Model.Post p) {
        ui.label(Ui.fit(ClientState.name(p.author), 144), 8, y, ui.text);
        ui.click(8, y, 100, 10, () -> go("channel", "u:" + p.author));
        scene(p.picture, 8, y + 11, 144, 80, p.time % 100_000);
        int h = 94;
        if (!p.text.isEmpty()) h += ui.paragraph(p.text, 8, y + h, 144, ui.text) + 2;
        Model.Stats s = data().stats.get(p.id);
        ui.button(8, y + h, 50, 14, "\u2764 " + likes(p.id), data().me.liked.contains(p.id) ? RED : ui.card, () -> Net.send("like", p.id));
        ui.button(62, y + h, 90, 14, "Комментарии " + (s == null ? 0 : s.comments.size()), ui.card, () -> go("post", p.id));
        return y + h + 22;
    }

    private void social() {
        header("MainSocial", () -> go("home", ""));
        ui.button(134, 22, 20, 14, "+", 0xFFC13584, () -> go("newpost", ""));
        ui.button(110, 22, 20, 14, "Я", ui.card, () -> go("channel", "u:" + data().me.id));
        int y = scrollFrom(40);
        int x = 8;
        for (Model.Post p : data().posts) {
            if (!p.story || x > 130) continue;
            Ui.rounded(ui.g, x, y, 24, 24, 12, 0xFFC13584);
            ui.center(ClientState.name(p.author).substring(0, 1).toUpperCase(), x + 12, y + 8, 0xFFFFFFFF);
            ui.click(x, y, 24, 24, () -> go("post", p.id));
            x += 30;
        }
        if (x > 8) y += 30;
        boolean any = false;
        for (Model.Post p : data().posts) if (!p.story) { y = postCard(y, p); any = true; }
        if (!any) ui.center("Опубликуйте первое фото", W / 2, y + 30, ui.sub);
        ui.endScroll(y);
    }

    private void postPage(String id) {
        header("Публикация", () -> go("social", ""));
        int y = scrollFrom(40);
        for (Model.Post p : data().posts) if (p.id.equals(id)) y = comments(postCard(y, p), id);
        ui.endScroll(y);
    }

    private void newPost() {
        header("Новая публикация", () -> go("social", ""));
        scene(formCategory, 8, 44, 144, 100, System.currentTimeMillis());
        ui.button(6, 150, 148, 16, "Фото: " + Catalog.CATEGORIES[formCategory], ui.card,
                () -> formCategory = (formCategory + 1) % Catalog.CATEGORIES.length);
        ui.field("post", 6, 172, 148, "Подпись");
        ui.button(6, 196, 72, 20, "В ленту", BLUE, () -> publishPost("0"));
        ui.button(82, 196, 72, 20, "В Stories", 0xFFC13584, () -> publishPost("1"));
    }

    private void publishPost(String story) {
        Net.send("post", Integer.toString(formCategory), story, ui.value("post"));
        ui.fields.remove("post");
        go("social", "");
    }

    // ------------------------------------------------------------ утилиты

    private void calc() {
        header("Калькулятор", () -> go("home", ""));
        ui.label(Ui.fit(calcShown, 140), 150 - Ui.font().width(Ui.fit(calcShown, 140)), 70, ui.text);
        String[] keys = {"C", "\u00b1", "%", "/", "7", "8", "9", "*", "4", "5", "6", "-", "1", "2", "3", "+", "0", "00", ".", "="};
        for (int i = 0; i < keys.length; i++) {
            String k = keys[i];
            ui.button(8 + i % 4 * 37, 96 + i / 4 * 34, 33, 30, k, i % 4 == 3 ? 0xFFFF9F0A : GRAY, () -> press(k));
        }
    }

    private void press(String k) {
        if (k.equals("C")) { calcShown = "0"; calcOp = ""; calcAcc = 0; calcFresh = true; return; }
        if (calcShown.equals("Ошибка")) return;
        if (k.matches("[0-9.]+")) {
            if (calcFresh) calcShown = "0";
            calcFresh = false;
            if (calcShown.length() >= 16 || k.equals(".") && calcShown.contains(".")) return;
            if (calcShown.equals("0") && !k.equals(".")) calcShown = k.equals("00") ? "0" : k;
            else calcShown += k;
            return;
        }
        double value = Double.parseDouble(calcShown);
        if (k.equals("\u00b1")) { calcShown = format(-value); return; }
        if (k.equals("%")) { calcShown = format(value / 100); return; }
        if (!calcOp.isEmpty() && !calcFresh) {
            value = switch (calcOp) {
                case "+" -> calcAcc + value;
                case "-" -> calcAcc - value;
                case "*" -> calcAcc * value;
                default -> calcAcc / value;
            };
            calcShown = format(value);
        }
        calcAcc = value;
        calcOp = k.equals("=") ? "" : k;
        calcFresh = true;
    }

    private static String format(double v) {
        if (!Double.isFinite(v)) return "Ошибка";
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : Double.toString(v);
    }

    private void notes() {
        header("Заметки", () -> go("home", ""));
        ui.button(134, 22, 20, 14, "+", 0xFFD4A017, () -> { ui.fields.remove("note"); go("notes", "-1"); });
        int y = scrollFrom(40);
        for (int i = 0; i < data().me.notes.size(); i++) {
            int index = i;
            String note = data().me.notes.get(i);
            Ui.rounded(ui.g, 6, y, W - 12, 22, 6, ui.card);
            ui.label(Ui.fit(note, 138), 12, y + 7, ui.text);
            ui.click(6, y, W - 12, 22, () -> { ui.fields.put("note", note); go("notes", Integer.toString(index)); });
            y += 25;
        }
        ui.endScroll(y);
    }

    private void noteEditor(int index) {
        header("Заметка", () -> go("notes", ""));
        ui.field("note", 6, 44, 148, "Текст");
        ui.paragraph(ui.value("note"), 8, 68, 144, ui.text);
        ui.button(6, 270, 72, 20, "Сохранить", BLUE, () -> {
            Net.send("note_save", Integer.toString(index), ui.value("note"));
            go("notes", "");
        });
        if (index >= 0) ui.button(82, 270, 72, 20, "Удалить", RED, () -> { Net.send("note_del", Integer.toString(index)); go("notes", ""); });
    }

    static String weatherName() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return "-";
        return level.isThundering() ? "Гроза" : level.isRaining() ? "Осадки" : "Ясно";
    }

    private void weather() {
        header("Погода", () -> go("home", ""));
        var mc = Minecraft.getInstance();
        var biome = mc.level.getBiome(mc.player.blockPosition());
        ui.center(weatherName(), W / 2, 80, ui.text);
        ui.center(Math.round(biome.value().getBaseTemperature() * 20) + " \u00b0C (условно)", W / 2, 96, ui.sub);
        ui.center(Ui.fit(biome.unwrapKey().map(k -> k.location().getPath()).orElse("?"), 144), W / 2, 112, ui.sub);
        ui.center("Время " + Ui.clock(), W / 2, 128, ui.sub);
    }

    // ------------------------------------------------------------ змейка

    private void resetSnake() {
        snake.clear();
        snake.add(new int[] {5, 8});
        dx = nextDx = 1;
        dy = nextDy = 0;
        score = 0;
        alive = true;
        placeFood();
    }

    private void placeFood() {
        Random random = new Random();
        do {
            foodX = random.nextInt(14);
            foodY = random.nextInt(18);
        } while (snake.stream().anyMatch(c -> c[0] == foodX && c[1] == foodY));
    }

    void tick() {
        if (!screen.app.equals("snake") || !alive || ++snakeTicks % 4 != 0) return;
        dx = nextDx;
        dy = nextDy;
        int x = snake.getFirst()[0] + dx, y = snake.getFirst()[1] + dy;
        if (x < 0 || y < 0 || x >= 14 || y >= 18 || snake.stream().anyMatch(c -> c[0] == x && c[1] == y)) {
            alive = false;
            if (score > ClientState.setting("snake_best", 0)) Net.send("setting", "snake_best", Integer.toString(score));
            return;
        }
        snake.addFirst(new int[] {x, y});
        if (x == foodX && y == foodY) { score++; placeFood(); } else snake.removeLast();
    }

    private void turn(int x, int y) {
        if (x != -dx || y != -dy) { nextDx = x; nextDy = y; }
    }

    boolean key(int key) {
        if (screen.app.equals("games")) return pcApps.key(key);
        if (!screen.app.equals("snake")) return false;
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> turn(0, -1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> turn(0, 1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> turn(-1, 0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> turn(1, 0);
            default -> { return false; }
        }
        return true;
    }

    private void snake() {
        header("Змейка", () -> go("home", ""));
        ui.label("Счёт " + score, 10, 40, ui.text);
        ui.label("Рекорд " + ClientState.setting("snake_best", 0), 90, 40, ui.sub);
        ui.g.fill(10, 52, 150, 232, 0xFF102A18);
        ui.g.fill(10 + foodX * 10, 52 + foodY * 10, 19 + foodX * 10, 61 + foodY * 10, RED);
        for (int[] c : snake) ui.g.fill(10 + c[0] * 10, 52 + c[1] * 10, 19 + c[0] * 10, 61 + c[1] * 10, GREEN);
        ui.button(68, 238, 24, 20, "\u25B2", GRAY, () -> turn(0, -1));
        ui.button(40, 260, 24, 20, "\u25C0", GRAY, () -> turn(-1, 0));
        ui.button(68, 260, 24, 20, "\u25BC", GRAY, () -> turn(0, 1));
        ui.button(96, 260, 24, 20, "\u25B6", GRAY, () -> turn(1, 0));
        if (!alive) ui.button(40, 130, 80, 20, "Ещё раз", BLUE, this::resetSnake);
    }
}
