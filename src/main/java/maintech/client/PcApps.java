package maintech.client;

import java.util.*;

import org.lwjgl.glfw.GLFW;

import maintech.core.Chess;
import maintech.core.PcSpec;
import maintech.net.Net;

import static maintech.client.PhoneScreen.*;

/** Программы только для компьютера: проводник, корзина, диспетчер задач, настройки и игры. */
final class PcApps {
    private final PhoneScreen screen;
    private final Ui ui;

    PcApps(PhoneScreen screen) {
        this.screen = screen;
        this.ui = screen.ui;
    }

    boolean render(String app) {
        switch (app) {
            case "files" -> files();
            case "trash" -> trash();
            case "taskmgr" -> taskManager();
            case "pcsettings" -> settings();
            case "games" -> games();
            default -> { return false; }
        }
        return true;
    }

    private String data(String key) { return ClientState.data.me.setting(key, ""); }

    private void save(String key, String value) {
        ClientState.data.me.settings.put(key, value); // сразу на экране, сервер подтвердит
        Net.send("data", key, value);
    }

    private void title(String text) { ui.center(text, W / 2, 25, ui.text); }

    private int item(int y, String name, String detail, Runnable action) {
        Ui.rounded(ui.g, 6, y, W - 12, 28, 4, ui.card);
        ui.label(Ui.fit(name, 138), 12, y + 5, ui.text);
        ui.label(Ui.fit(detail, 138), 12, y + 17, ui.sub);
        if (action != null) ui.click(6, y, W - 12, 28, action);
        return y + 31;
    }

    private void files() {
        title("Этот компьютер");
        int y = 40;
        y = item(y, "Заметки", ClientState.data.me.notes.size() + " файлов, MainCloud", () -> screen.open("notes", ""));
        y = item(y, "Фото", Photos.list().size() + " снимков на этом ПК", () -> screen.open("photos", ""));
        y = item(y, "Напоминания", "MainCloud", () -> screen.open("reminders", ""));
        y = item(y, "Корзина", "Удалённые заметки", () -> screen.open("trash", ""));
        item(y, "Системный диск", screen.pc.tier.specs()[3], null);
    }

    private void trash() {
        title("Корзина");
        String[] lines = data("trash").split("\n");
        ui.button(40, 40, 80, 16, "Очистить", ui.card, () -> Net.send("trash_clear"));
        int y = ui.beginScroll(60, BOTTOM, screen.originX, screen.originY, screen.scale);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].isEmpty()) continue;
            int index = i;
            y = item(y, lines[i], "Нажмите, чтобы восстановить", () -> Net.send("note_restore", Integer.toString(index)));
        }
        if (lines.length == 1 && lines[0].isEmpty()) ui.center("Корзина пуста", W / 2, y + 30, ui.sub);
        ui.endScroll(y);
    }

    private void taskManager() {
        title("Диспетчер задач");
        PcContext pc = screen.pc;
        String[] specs = pc.tier.specs();
        int y = 40;
        y = bar(y, "ЦП", specs[0], pc.cpu() / 100.0, pc.cpu() + "%");
        y = bar(y, "Видеокарта", specs[1], pc.gpu() / 100.0, pc.gpu() + "%");
        y = bar(y, "Память", specs[2], pc.ramUsed() / pc.tier.ramGb,
                String.format(Locale.ROOT, "%.1f/%d ГБ", pc.ramUsed(), pc.tier.ramGb));
        item(y, pc.load == 0 ? "Игры не запущены" : "FPS: " + pc.fps, "Накопитель: " + specs[3], null);
    }

    private int bar(int y, String name, String model, double share, String value) {
        Ui.rounded(ui.g, 6, y, W - 12, 42, 4, ui.card);
        ui.label(name, 12, y + 5, ui.text);
        ui.label(value, 148 - Ui.font().width(value), y + 5, ui.text);
        ui.label(Ui.fit(model, 136), 12, y + 17, ui.sub);
        ui.g.fill(12, y + 31, 148, y + 36, 0x44888888);
        ui.g.fill(12, y + 31, 12 + (int) (136 * share), y + 36, 0xFF0A84FF);
        return y + 46;
    }

    private void settings() {
        title("Параметры");
        PcContext pc = screen.pc;
        int y = 40;
        int wall = parse(data("pc_wall"));
        y = item(y, "Обои: №" + (wall + 1), "Нажмите, чтобы сменить", () -> save("pc_wall", Integer.toString((wall + 1) % 4)));
        int volume = ClientState.setting("volume", 70);
        y = item(y, "Громкость: " + volume + "%", pc.audible() ? "Нажмите: +10%" : "Нет колонок и наушников",
                () -> Net.send("setting", "volume", Integer.toString(volume >= 100 ? 0 : volume + 10)));
        y = item(y, "Система: " + pc.tier.os, "Компьютер " + pc.tier.year + " года", null);
        for (String spec : pc.tier.specs()) y = item(y, spec, "", null);
    }

    private static int parse(String s) {
        try {
            return s.isEmpty() ? 0 : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------ библиотека игр

    private PcSpec.Game game; // запущенная игра
    private String installing;
    private long installStart, started, frameAt, seen;
    private final Random random = new Random();

    private boolean installed(PcSpec.Game g) {
        return Arrays.asList(data("pc_games").split(",")).contains(g.id());
    }

    private int best(String id) {
        for (String entry : data("pc_scores").split(",")) if (entry.startsWith(id + "=")) return parse(entry.substring(id.length() + 1));
        return 0;
    }

    private void record(String id, int score) {
        Map<String, String> all = new TreeMap<>();
        for (String entry : data("pc_scores").split(",")) {
            int eq = entry.indexOf('=');
            if (eq > 0) all.put(entry.substring(0, eq), entry.substring(eq + 1));
        }
        all.put(id, Integer.toString(score));
        StringJoiner out = new StringJoiner(",");
        all.forEach((k, v) -> out.add(k + "=" + v));
        save("pc_scores", out.toString());
    }

    private void games() {
        PcContext pc = screen.pc;
        if (game != null) {
            play();
            return;
        }
        pc.load = 0;
        title("Библиотека игр");
        int y = ui.beginScroll(40, BOTTOM, screen.originX, screen.originY, screen.scale);
        for (PcSpec.Game g : PcSpec.GAMES) {
            boolean runs = PcSpec.runs(pc.tier, g), has = installed(g);
            Ui.rounded(ui.g, 6, y, W - 12, 66, 5, ui.card);
            ui.g.fillGradient(11, y + 5, 43, y + 45, 0xFF000000 | g.id().hashCode() & 0x7F7F7F | 0x404060, 0xFF15151F);
            ui.center(g.title().substring(0, 1), 27, y + 21, 0xFFFFFFFF);
            ui.label(g.title(), 48, y + 6, ui.text);
            ui.label("Нужен ПК " + PcSpec.Tier.values()[g.minTier() - 1].year + "+", 48, y + 18, runs ? ui.sub : 0xFFFF453A);
            if (runs) ui.label("~" + PcSpec.fps(pc.tier, g) + " FPS", 48, y + 30, ui.sub);
            ui.label(Ui.fit(g.about(), 140), 11, y + 53, ui.sub);
            if (g.id().equals(installing)) {
                double share = (System.currentTimeMillis() - installStart) / (double) pc.tier.installMillis;
                ui.g.fill(100, y + 30, 148, y + 36, 0x66888888);
                ui.g.fill(100, y + 30, 100 + (int) (48 * Math.min(1, share)), y + 36, 0xFF30D158);
                if (share >= 1) {
                    installing = null;
                    save("pc_games", data("pc_games").isEmpty() ? g.id() : data("pc_games") + "," + g.id());
                }
            } else if (runs && has) {
                ui.button(106, y + 28, 42, 15, "Играть", 0xFF30D158, () -> start(g));
            } else if (runs) {
                ui.button(98, y + 28, 50, 15, "Скачать", 0xFF0A84FF, () -> {
                    if (installing == null) {
                        installing = g.id();
                        installStart = System.currentTimeMillis();
                    }
                });
            }
            y += 70;
        }
        ui.endScroll(y);
    }

    private void start(PcSpec.Game g) {
        game = g;
        screen.ui.scroll = 0;
        started = seen = frameAt = System.currentTimeMillis();
        resetGame();
    }

    private void play() {
        PcContext pc = screen.pc;
        pc.load = game.load();
        pc.fps = PcSpec.fps(pc.tier, game);
        ui.button(6, 22, 40, 14, "Выход", ui.card, () -> game = null);
        ui.label(pc.fps + " FPS", 160 - 8 - Ui.font().width(pc.fps + " FPS"), 25, 0xFF30D158);
        if (game == null) return;
        ui.center(game.title(), W / 2, 40, ui.text);
        // кадр обновляется с частотой, доступной компьютеру
        long now = System.currentTimeMillis();
        if (now - frameAt >= 1000 / Math.max(1, pc.fps)) {
            double dt = Math.min(0.1, (now - seen) / 1000.0);
            seen = now;
            frameAt = now;
            step(dt);
        }
        switch (game.id()) {
            case "chess" -> chess();
            case "puzzle" -> puzzle();
            case "reaction" -> reaction();
            case "arcade" -> arcade();
            case "racing" -> racing();
            default -> neon();
        }
    }

    // состояние игр
    private int selected = -1;
    private String chessNote = "";
    private int[] tiles = new int[16];
    private long greenAt, reactionMs;
    private int reactionState;
    private double paddle, ballX, ballY, speedX, speedY, road, carTime;
    private boolean[] bricks = new boolean[32];
    private int score, lane;
    private boolean over;
    private final List<double[]> cars = new ArrayList<>();
    private double flight;

    private void resetGame() {
        selected = -1;
        chessNote = "";
        score = 0;
        over = false;
        reactionState = 0;
        paddle = 80;
        ballX = 80;
        ballY = 200;
        speedX = 45;
        speedY = -75;
        Arrays.fill(bricks, true);
        lane = 1;
        cars.clear();
        road = carTime = flight = 0;
        if (game.id().equals("puzzle")) loadPuzzle();
    }

    private void step(double dt) {
        switch (game.id()) {
            case "arcade" -> {
                if (over) return;
                paddle = Math.max(26, Math.min(134, ui.mouseX));
                ballX += speedX * dt;
                ballY += speedY * dt;
                if (ballX < 12 || ballX > 148) { speedX = -speedX; ballX = Math.max(12, Math.min(148, ballX)); }
                if (ballY < 56) { speedY = Math.abs(speedY); }
                if (speedY > 0 && ballY > 270 && ballY < 278 && Math.abs(ballX - paddle) < 20) {
                    speedY = -Math.abs(speedY);
                    speedX = (ballX - paddle) * 5;
                }
                int col = (int) ((ballX - 12) / 17), row = (int) ((ballY - 60) / 10);
                if (ballY >= 60 && col >= 0 && col < 8 && row >= 0 && row < 4 && bricks[row * 8 + col]) {
                    bricks[row * 8 + col] = false;
                    speedY = -speedY;
                    score++;
                    if (score % 32 == 0) Arrays.fill(bricks, true);
                }
                if (ballY > 290) finish();
            }
            case "racing" -> {
                if (over) return;
                road += 140 * dt;
                carTime += dt;
                if (carTime > Math.max(0.55, 1.3 - score * 0.02)) {
                    carTime = 0;
                    cars.add(new double[] {random.nextInt(3), 40});
                }
                for (Iterator<double[]> it = cars.iterator(); it.hasNext(); ) {
                    double[] car = it.next();
                    car[1] += (110 + score * 3) * dt;
                    if ((int) car[0] == lane && car[1] > 236 && car[1] < 284) finish();
                    if (car[1] > 290) { it.remove(); score++; }
                }
            }
            case "neon" -> flight += dt;
            default -> {}
        }
    }

    private void finish() {
        over = true;
        if (score > best(game.id())) record(game.id(), score);
    }

    boolean key(int key) {
        if (game == null || !game.id().equals("racing")) return false;
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A) lane = Math.max(0, lane - 1);
        else if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) lane = Math.min(2, lane + 1);
        else return false;
        return true;
    }

    private void result() {
        ui.center("Счёт " + score + "   Рекорд " + best(game.id()), W / 2, 296, ui.sub);
        if (over) ui.button(40, 150, 80, 20, "Ещё раз", 0xFF0A84FF, this::resetGame);
    }

    private void arcade() {
        ui.g.fill(8, 52, 152, 292, 0xFF0B0B1E);
        int[] colors = {0xFFFF453A, 0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158};
        for (int i = 0; i < 32; i++)
            if (bricks[i]) ui.g.fill(12 + i % 8 * 17, 60 + i / 8 * 10, 27 + i % 8 * 17, 68 + i / 8 * 10, colors[i / 8]);
        ui.g.fill((int) paddle - 18, 274, (int) paddle + 18, 279, 0xFFFFFFFF);
        ui.g.fill((int) ballX - 3, (int) ballY - 3, (int) ballX + 3, (int) ballY + 3, 0xFF64D2FF);
        result();
    }

    private void racing() {
        ui.g.fill(8, 52, 152, 292, 0xFF2F6B2F);
        ui.g.fill(26, 52, 134, 292, 0xFF3A3A3C);
        for (int i = 0; i < 6; i++) {
            int y = 52 + (int) ((road + i * 40) % 240);
            for (int x : new int[] {61, 97}) ui.g.fill(x, y, x + 2, Math.min(292, y + 18), 0xFFFFFFFF);
        }
        for (double[] car : cars) car((int) car[0], (int) car[1], 0xFF0A84FF);
        car(lane, 262, 0xFFFF453A);
        ui.button(8, 270, 18, 18, "<", 0xAA000000, () -> lane = Math.max(0, lane - 1));
        ui.button(134, 270, 18, 18, ">", 0xAA000000, () -> lane = Math.min(2, lane + 1));
        result();
    }

    private void car(int carLane, int y, int color) {
        int x = 34 + carLane * 36;
        ui.g.fill(x, y - 12, x + 20, y + 14, color);
        ui.g.fill(x + 3, y - 5, x + 17, y + 5, 0xFF1C1C1E);
    }

    /** Демонстрация мощности: перспективный полёт по неоновому городу. */
    private void neon() {
        ui.g.fillGradient(8, 52, 152, 170, 0xFF12002E, 0xFF7A1F6E);
        Ui.rounded(ui.g, 62, 100, 36, 36, 18, 0xFFFF7AB0);
        ui.g.fill(8, 170, 152, 292, 0xFF07040F);
        for (int i = 0; i < 12; i++) {
            double z = ((i - flight * 1.5) % 12 + 12) % 12 + 1;
            int y = 170 + (int) (122 / z);
            ui.g.fill(8, Math.min(291, y), 152, Math.min(292, y + 1), 0xFF22D3EE);
        }
        for (int i = 15; i >= 0; i--) {
            double z = ((i / 2 - flight * 1.2) % 8 + 8) % 8 + 0.8;
            int side = i % 2 == 0 ? -1 : 1, w = (int) (26 / z) + 2, h = (int) ((60 + i * 17 % 50) / z);
            int x = 80 + side * (int) (50 / z) - (side < 0 ? w : 0), ground = 170 + (int) (60 / z);
            if (x < 8 || x + w > 152) continue;
            ui.g.fill(x, Math.max(52, ground - h), x + w, Math.min(292, ground), 0xFF1B1140);
            for (int wy = ground - h + 3; wy < ground - 3; wy += 6)
                if (wy > 52 && wy < 290) ui.g.fill(x + 1, wy, x + w - 1, wy + 2, i % 3 == 0 ? 0xFFFF2D95 : 0xFF22D3EE);
        }
        ui.center("RTX-демо: " + (int) flight + " с", W / 2, 296, ui.sub);
    }

    private void reaction() {
        long now = System.currentTimeMillis();
        if (reactionState == 1 && now >= greenAt) reactionState = 2;
        int color = reactionState == 1 ? 0xFFC0392B : reactionState == 2 ? 0xFF27AE60 : 0xFF2C3E50;
        ui.g.fill(8, 52, 152, 292, color);
        String text = switch (reactionState) {
            case 0 -> "Нажмите, чтобы начать";
            case 1 -> "Ждите зелёный...";
            case 2 -> "ЖМИТЕ!";
            case 4 -> "Слишком рано!";
            default -> reactionMs + " мс";
        };
        ui.center(text, W / 2, 160, 0xFFFFFFFF);
        ui.center(best("reaction") == 0 ? "" : "Лучшее: " + best("reaction") + " мс", W / 2, 180, 0xFFDDDDDD);
        ui.click(8, 52, 144, 240, () -> {
            if (reactionState == 1) reactionState = System.currentTimeMillis() >= greenAt ? 2 : 4;
            else if (reactionState == 2) {
                reactionMs = System.currentTimeMillis() - greenAt;
                reactionState = 3;
                if (best("reaction") == 0 || reactionMs < best("reaction")) record("reaction", (int) reactionMs);
            } else {
                reactionState = 1;
                greenAt = System.currentTimeMillis() + 1500 + random.nextInt(3000);
            }
        });
    }

    private void loadPuzzle() {
        String[] saved = data("pc_puzzle").split(",");
        Set<Integer> seenTiles = new HashSet<>();
        if (saved.length == 16) for (int i = 0; i < 16; i++) {
            tiles[i] = parse(saved[i]);
            if (tiles[i] >= 0 && tiles[i] < 16) seenTiles.add(tiles[i]);
        }
        if (seenTiles.size() != 16 || solved()) shuffle();
    }

    private void shuffle() {
        for (int i = 0; i < 16; i++) tiles[i] = (i + 1) % 16;
        for (int i = 0; i < 300; i++) slide(random.nextInt(16)); // только допустимые ходы - всегда решаемо
        savePuzzle();
    }

    private void savePuzzle() {
        StringJoiner out = new StringJoiner(",");
        for (int t : tiles) out.add(Integer.toString(t));
        save("pc_puzzle", out.toString());
    }

    private boolean slide(int cell) {
        for (int other : new int[] {cell - 4, cell + 4, cell % 4 > 0 ? cell - 1 : -1, cell % 4 < 3 ? cell + 1 : -1}) {
            if (other >= 0 && other < 16 && tiles[other] == 0) {
                tiles[other] = tiles[cell];
                tiles[cell] = 0;
                return true;
            }
        }
        return false;
    }

    private boolean solved() {
        for (int i = 0; i < 15; i++) if (tiles[i] != i + 1) return false;
        return true;
    }

    private void puzzle() {
        for (int i = 0; i < 16; i++) {
            if (tiles[i] == 0) continue;
            int cell = i, x = 12 + i % 4 * 35, y = 70 + i / 4 * 35;
            ui.button(x, y, 32, 32, Integer.toString(tiles[i]), 0xFF5E5CE6, () -> {
                if (!solved() && slide(cell)) savePuzzle();
            });
        }
        if (solved()) ui.center("Собрано!", W / 2, 222, 0xFF30D158);
        ui.button(40, 240, 80, 18, "Перемешать", ui.card, this::shuffle);
    }

    private String board() {
        String saved = data("pc_chess");
        return saved.length() == 64 && saved.indexOf('K') >= 0 && saved.indexOf('k') >= 0 ? saved : Chess.START;
    }

    private void chess() {
        String board = board();
        List<Integer> moves = Chess.moves(board, true);
        for (int i = 0; i < 64; i++) {
            int square = i, x = 8 + i % 8 * 18, y = 56 + i / 8 * 18;
            boolean target = selected >= 0 && moves.contains(selected * 64 + i);
            ui.g.fill(x, y, x + 18, y + 18, i == selected ? 0xFFF6E05E : (i % 8 + i / 8) % 2 == 0 ? 0xFFEEDDBB : 0xFFA57A55);
            if (target) Ui.rounded(ui.g, x + 6, y + 6, 6, 6, 3, 0xCC30D158);
            char piece = board.charAt(i);
            if (piece != '.') {
                boolean white = Character.isUpperCase(piece);
                Ui.rounded(ui.g, x + 2, y + 2, 14, 14, 7, white ? 0xFFFFFFFF : 0xFF222222);
                String letter = switch (Character.toLowerCase(piece)) {
                    case 'p' -> "п"; case 'n' -> "К"; case 'b' -> "С"; case 'r' -> "Л"; case 'q' -> "Ф"; default -> "Кр";
                };
                ui.center(letter, x + 9, y + 5, white ? 0xFF000000 : 0xFFFFFFFF);
            }
            ui.click(x, y, 18, 18, () -> {
                if (selected >= 0 && moves.contains(selected * 64 + square)) move(Chess.apply(board, selected * 64 + square));
                else selected = Character.isUpperCase(board.charAt(square)) ? square : -1;
            });
        }
        String status = moves.isEmpty() ? Chess.inCheck(board, true) ? "Мат. Вы проиграли" : "Пат" : chessNote;
        ui.center(status.isEmpty() ? "Ваш ход (белые)" : status, W / 2, 206, ui.text);
        ui.button(40, 224, 80, 18, "Новая партия", ui.card, () -> { selected = -1; chessNote = ""; save("pc_chess", Chess.START); });
    }

    private void move(String next) {
        selected = -1;
        int reply = Chess.think(next, random);
        if (reply < 0) {
            chessNote = Chess.inCheck(next, false) ? "Мат! Вы победили" : "Пат";
        } else {
            next = Chess.apply(next, reply);
            chessNote = Chess.inCheck(next, true) ? "Вам шах" : "";
        }
        save("pc_chess", next);
    }
}
