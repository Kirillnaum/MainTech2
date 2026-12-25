import java.nio.file.*;
import java.util.*;
import maintech.core.*;

/** Тесты ядра без Minecraft. Запуск: ./run-core-tests.sh */
public class CoreTest {
    static int passed;
    static final List<String> notes = new ArrayList<>();
    static long now = 1_000_000;

    static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
        passed++;
    }

    static boolean op(Cloud c, UUID who, String op, String... args) {
        now += 100;
        return c.handle(who, op, List.of(args), now);
    }

    public static void main(String[] args) throws Exception {
        Cloud c = new Cloud();
        c.setSink(new Cloud.Sink() {
            public void notify(UUID to, String type, String title, String body) { notes.add(to + " " + type); }
            public void refresh(UUID player) {}
        });
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), x = UUID.randomUUID();
        c.join(a, "player60");
        c.join(b, "player61");
        c.join(x, "player62");

        check(op(c, a, "msg", b.toString(), "Привет"), "send");
        check(notes.contains(b + " message"), "notified");
        check(c.snapshot(b, now).messages.size() == 1, "recipient sees");
        check(c.snapshot(x, now).messages.isEmpty(), "third party sees nothing");
        check(op(c, b, "read", a.toString()), "read");
        check(c.snapshot(a, now).messages.get(0).status == Model.Message.READ, "read status");
        check(!op(c, a, "msg", "garbage", "x"), "bad uuid rejected");
        check(!op(c, a, "setting", "evil", "1"), "unknown setting rejected");
        check(!op(c, UUID.randomUUID(), "msg", a.toString(), "x"), "unknown actor rejected");

        // рекомендации у каждого свои
        for (int i = 0; i < 3; i++) op(c, a, "watch", "b1");
        op(c, b, "watch", "b13");
        String topA = c.snapshot(a, now).recommended.get(0), topB = c.snapshot(b, now).recommended.get(0);
        check(Catalog.VIDEOS.get(topA).category == 0, "cars for A");
        check(Catalog.VIDEOS.get(topB).category == 4, "cooking for B");

        // звонки
        check(op(c, a, "call", b.toString()), "call");
        check(c.snapshot(b, now).callState == 2, "incoming");
        check(!op(c, a, "accept"), "caller cannot accept");
        check(!op(c, x, "hangup"), "stranger cannot hang up");
        check(op(c, b, "accept"), "accept");
        now += 5000;
        check(op(c, a, "hangup"), "hangup");
        check(c.account(b).calls.get(0).seconds >= 5, "duration");
        op(c, a, "call", b.toString());
        now += 31_000;
        c.tick(now);
        check(c.account(b).calls.get(0).result == Model.CallEntry.MISSED, "missed after timeout");
        op(c, a, "call", b.toString());
        c.leave(b, now);
        check(c.snapshot(a, now).callState == 0, "disconnect ends call");

        // офлайн-доставка
        check(op(c, a, "msg", b.toString(), "ты где?"), "offline msg");
        c.join(b, "renamed61");
        check(c.account(b).calls.size() == 3, "history survives rename");

        check(op(c, a, "publish", "2", "0", "Моя ракета", "Старт|Полёт"), "publish");
        check(op(c, b, "like", c.snapshot(b, now).videos.get(0).id), "like");
        check(op(c, b, "sub", "u:" + a), "follow");
        check(op(c, a, "post", "1", "0", "Мой дом"), "post");
        check(op(c, a, "install", "snake") && !op(c, a, "install", "nope"), "market");
        check(!op(c, a, "uninstall", "settings"), "system app stays");
        check(op(c, a, "logout") && !op(c, a, "msg", b.toString(), "x"), "logged out blocked");
        check(c.snapshot(a, now).messages.isEmpty(), "logged out hides data");
        check(op(c, a, "login"), "login");

        int allowed = 0;
        for (int i = 0; i < 100; i++) if (c.handle(x, "sync", List.of(), now + 5000)) allowed++;
        check(allowed == 20, "rate limit");

        check(op(c, b, "setting", "airplane", "1") && !op(c, b, "msg", a.toString(), "x"), "airplane blocks sending");
        int before = c.snapshot(a, now).messages.size();
        check(op(c, a, "msg", b.toString(), "в самолёте?"), "send to airplane");
        check(c.snapshot(a, now).messages.get(before).status == Model.Message.SENT, "not delivered yet");
        check(op(c, b, "setting", "airplane", "0"), "airplane off");
        check(c.snapshot(a, now).messages.get(before).status == Model.Message.DELIVERED, "delivered after reconnect");
        check(op(c, b, "data", "bookmarks", "main://news") && op(c, b, "reset_settings"), "data");
        check(c.account(b).setting("bookmarks", "").equals("main://news"), "bookmarks survive reset");
        check(!op(c, b, "data", "evil", "x"), "unknown data key");

        now += 10_000; // окно ограничения частоты после теста выше
        check(op(c, x, "note_save", "-1", "список") && op(c, x, "note_del", "0"), "delete note");
        check(c.account(x).setting("trash", "").startsWith("список"), "goes to trash");
        check(op(c, x, "note_restore", "0") && c.account(x).notes.get(0).equals("список"), "restore");

        check(Chess.moves(Chess.START, true).size() == 20, "20 opening moves");
        String mate = Chess.START;
        for (int[] m : new int[][] {{53, 45}, {12, 28}, {54, 38}, {3, 39}}) mate = Chess.apply(mate, m[0] * 64 + m[1]);
        check(Chess.inCheck(mate, true) && Chess.moves(mate, true).isEmpty(), "fool's mate");
        check(Chess.moves(mate, false).contains(Chess.think(mate, new Random(1))), "ai move is legal");
        PcSpec.Game neon = PcSpec.GAMES[5];
        check(!PcSpec.runs(PcSpec.Tier.MID, neon) && PcSpec.runs(PcSpec.Tier.GAMING, neon), "requirements");
        check(PcSpec.fps(PcSpec.Tier.RETRO, PcSpec.GAMES[3]) < PcSpec.fps(PcSpec.Tier.GAMING, PcSpec.GAMES[3]), "fps by tier");

        // сеть и диск
        Snapshot copy = Snapshot.fromBytes(c.snapshot(b, now).toBytes());
        check(copy.messages.size() == 3 && copy.videos.size() == 1, "snapshot round trip");

        Path dir = Files.createTempDirectory("mt");
        CloudStorage storage = new CloudStorage(dir);
        storage.write(storage.encode(c));
        storage.write(storage.encode(c));
        Cloud loaded = storage.load();
        loaded.join(b, "renamed61");
        check(loaded.snapshot(b, now).messages.size() == 3, "persisted");
        check(loaded.account(a).installed.contains("snake"), "apps persisted");
        Files.write(dir.resolve("cloud.dat"), new byte[] {1, 2, 3});
        check(storage.load().account(a) != null, "backup restores corrupted save");
        Files.delete(dir.resolve("cloud.dat"));
        Files.delete(dir.resolve("cloud.dat.bak"));
        check(storage.load().account(a) == null, "missing files -> empty cloud");

        System.out.println("OK: " + passed + " проверок пройдено");
    }
}
