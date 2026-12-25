package maintech.client;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

import maintech.MainTech;
import maintech.core.Catalog;
import maintech.core.Model;
import maintech.core.Snapshot;
import maintech.net.Net;

import static maintech.client.PhoneScreen.*;

/** Камера, фото, музыка, карты, календарь, часы, напоминания, новости, здоровье, кошелёк и браузер. */
final class SystemApps {
    private final PhoneScreen screen;
    private final Ui ui;
    private final Apps apps;

    // карта
    private final int[] map = new int[48 * 72];
    private int mapStep = 1;
    private long mapAt;
    // часы (живут между открытиями телефона)
    private static long stopwatchStart, stopwatchSaved, timerEnd;
    private static int timerMinutes = 1;
    private int monthShift;
    // браузер
    private static final class Tab {
        final List<String> pages = new ArrayList<>(List.of("main://home"));
        int position;
        String url() { return pages.get(position); }
    }
    private static final List<Tab> tabs = new ArrayList<>(List.of(new Tab()));
    private static int current;

    SystemApps(PhoneScreen screen, Apps apps) {
        this.screen = screen;
        this.ui = screen.ui;
        this.apps = apps;
    }

    private Snapshot data() { return ClientState.data; }

    private void header(String title, Runnable back) {
        ui.button(6, 22, 18, 14, "<", ui.card, back);
        ui.center(Ui.fit(title, 100), W / 2, 25, ui.text);
    }

    private void home(String title) { header(title, () -> screen.open("home", "")); }

    private int scrollFrom(int top, int bottom) {
        return ui.beginScroll(top, bottom, screen.originX, screen.originY, screen.scale);
    }

    private int card(int y, String title, String subtitle, Runnable action) {
        Ui.rounded(ui.g, 6, y, W - 12, 28, 7, ui.card);
        ui.label(Ui.fit(title, 138), 12, y + 5, ui.text);
        ui.label(Ui.fit(subtitle, 138), 12, y + 17, ui.sub);
        if (action != null) ui.click(6, y, W - 12, 28, action);
        return y + 31;
    }

    boolean render(String app, String arg) {
        switch (app) {
            case "camera" -> camera();
            case "photos" -> photos(arg);
            case "music" -> music();
            case "maps" -> maps();
            case "calendar" -> calendar();
            case "clock" -> clock();
            case "reminders" -> reminders();
            case "news" -> { home("MainNews"); int y = scrollFrom(40, BOTTOM); ui.endScroll(news(y)); }
            case "health" -> health();
            case "wallet" -> wallet();
            case "browser" -> browser();
            default -> { return false; }
        }
        return true;
    }

    // ------------------------------------------------------------ камера и фото

    private void camera() {
        // середина остаётся прозрачной: это видоискатель, за ним настоящий мир
        ui.g.fill(2, 2, W - 2, 40, 0xFF000000);
        ui.g.fill(2, 271, W - 2, H - 2, 0xFF000000);
        ui.button(6, 22, 18, 14, "<", 0xFF2C2C2E, () -> screen.open("home", ""));
        ui.center("ФОТО", W / 2, 275, 0xFFFFD60A);
        List<Path> shots = Photos.list();
        if (!shots.isEmpty()) {
            Gfx.image(ui.g, Photos.texture(shots.get(0)), 14, 282, 20, 24, Photos.W, Photos.H);
            ui.click(14, 282, 20, 24, () -> screen.open("photos", ""));
        }
        Ui.rounded(ui.g, W / 2 - 15, 283, 30, 30, 15, 0xFFFFFFFF);
        Ui.rounded(ui.g, W / 2 - 13, 285, 26, 26, 13, 0xFF000000);
        Ui.rounded(ui.g, W / 2 - 11, 287, 22, 22, 11, 0xFFFFFFFF);
        ui.click(W / 2 - 15, 283, 30, 30, () -> {
            var window = Minecraft.getInstance().getWindow();
            float sw = window.getGuiScaledWidth(), sh = window.getGuiScaledHeight(), s = screen.scale;
            Photos.shoot((screen.originX + 2 * s) / sw, (screen.originY + 40 * s) / sh, 156 * s / sw, 231 * s / sh);
            ClientState.play(MainTech.SHUTTER.get());
        });
        if (System.currentTimeMillis() - Photos.flashAt < 120) ui.g.fill(2, 40, W - 2, 271, 0xCCFFFFFF);
    }

    private void photos(String arg) {
        List<Path> shots = Photos.list();
        if (!arg.isEmpty()) {
            int index = Math.max(0, Math.min(shots.size() - 1, Integer.parseInt(arg)));
            header("Снимок", () -> screen.open("photos", ""));
            if (shots.isEmpty()) return;
            Path file = shots.get(index);
            Gfx.image(ui.g, Photos.texture(file), 4, 42, 152, 228, Photos.W, Photos.H);
            ui.button(8, 280, 30, 18, "<", ui.card, () -> screen.open("photos", Integer.toString(Math.max(0, index - 1))));
            ui.button(50, 280, 60, 18, "Удалить", 0xFFFF453A, () -> { Photos.delete(file); screen.open("photos", ""); });
            ui.button(122, 280, 30, 18, ">", ui.card, () -> screen.open("photos", Integer.toString(index + 1)));
            return;
        }
        home("Фото");
        int y = scrollFrom(40, BOTTOM);
        for (int i = 0; i < shots.size(); i++) {
            int index = i, x = 5 + i % 3 * 51, top = y + i / 3 * 75;
            if (top > -80 && top < H) Gfx.image(ui.g, Photos.texture(shots.get(i)), x, top, 49, 73, Photos.W, Photos.H);
            ui.click(x, top, 49, 73, () -> screen.open("photos", Integer.toString(index)));
        }
        if (shots.isEmpty()) ui.center("Сделайте первый снимок", W / 2, y + 40, ui.sub);
        ui.endScroll(y + (shots.size() + 2) / 3 * 75);
    }

    // ------------------------------------------------------------ музыка

    private void music() {
        home("Музыка");
        int playing = MusicPlayer.mine();
        Ui.rounded(ui.g, 40, 46, 80, 80, 12, 0xFF5A2A9E);
        Gfx.icon(ui.g, "music", 52, 58, 56);
        ui.center(playing < 0 ? "Ничего не играет" : Ui.fit(Catalog.TRACKS[playing], 140), W / 2, 134, ui.text);
        ui.center("Слышно игрокам рядом", W / 2, 146, ui.sub);
        ui.button(20, 160, 34, 20, "<<", ui.card, () -> screen.play(Math.floorMod(Math.max(0, playing) - 1, Catalog.TRACKS.length)));
        ui.button(58, 160, 44, 20, playing < 0 ? "\u25B6" : "Стоп", 0xFFFF2D55, () -> screen.play(playing < 0 ? 0 : -1));
        ui.button(106, 160, 34, 20, ">>", ui.card, () -> screen.play((playing + 1) % Catalog.TRACKS.length));
        int y = 188;
        for (int i = 0; i < Catalog.TRACKS.length; i++) {
            int track = i;
            Ui.rounded(ui.g, 6, y, W - 12, 20, 6, ui.card);
            ui.label((i == playing ? "\u266A " : "") + Ui.fit(Catalog.TRACKS[i], 126), 12, y + 6, i == playing ? 0xFFFF2D55 : ui.text);
            ui.click(6, y, W - 12, 20, () -> screen.play(track));
            y += 23;
        }
    }

    // ------------------------------------------------------------ карты

    private void maps() {
        home("Карты");
        var mc = Minecraft.getInstance();
        if (System.currentTimeMillis() - mapAt > 1000) { // пересчёт раз в секунду
            mapAt = System.currentTimeMillis();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int j = 0; j < 72; j++) for (int i = 0; i < 48; i++) {
                int x = mc.player.getBlockX() + (i - 24) * mapStep, z = mc.player.getBlockZ() + (j - 36) * mapStep;
                int color = 0x333333;
                if (mc.level.hasChunk(x >> 4, z >> 4)) {
                    pos.set(x, mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
                    color = mc.level.getBlockState(pos).getMapColor(mc.level, pos).col;
                }
                map[j * 48 + i] = 0xFF000000 | color;
            }
        }
        for (int j = 0; j < 72; j++) for (int i = 0; i < 48; i++)
            ui.g.fill(8 + i * 3, 40 + j * 3, 11 + i * 3, 43 + j * 3, map[j * 48 + i]);
        ui.g.pose().pushPose();
        ui.g.pose().translate(80, 148, 0);
        ui.g.pose().scale(1.3f, 1.3f, 1);
        int direction = Math.floorMod(Math.round(mc.player.getYRot() / 90f), 4);
        ui.center(new String[] {"\u25BC", "\u25C0", "\u25B2", "\u25B6"}[direction], 0, -4, 0xFFFF453A);
        ui.g.pose().popPose();
        ui.center("X " + mc.player.getBlockX() + "  Y " + mc.player.getBlockY() + "  Z " + mc.player.getBlockZ(), W / 2, 262, ui.text);
        ui.button(40, 276, 36, 18, "+", ui.card, () -> { mapStep = Math.max(1, mapStep / 2); mapAt = 0; });
        ui.button(84, 276, 36, 18, "-", ui.card, () -> { mapStep = Math.min(4, mapStep * 2); mapAt = 0; });
    }

    // ------------------------------------------------------------ календарь и часы

    private void calendar() {
        home("Календарь");
        ui.button(6, 46, 18, 14, "<", ui.card, () -> monthShift--);
        ui.button(136, 46, 18, 14, ">", ui.card, () -> monthShift++);
        LocalDate today = LocalDate.now();
        YearMonth month = YearMonth.from(today).plusMonths(monthShift);
        String[] names = {"Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"};
        ui.center(names[month.getMonthValue() - 1] + " " + month.getYear(), W / 2, 49, ui.text);
        String[] week = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};
        for (int i = 0; i < 7; i++) ui.center(week[i], 17 + i * 21, 68, ui.sub);
        int offset = month.atDay(1).getDayOfWeek().getValue() - 1;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            int cell = offset + day - 1, x = 17 + cell % 7 * 21, y = 84 + cell / 7 * 20;
            boolean now = month.atDay(day).equals(today);
            if (now) Ui.rounded(ui.g, x - 9, y - 5, 18, 18, 9, 0xFFFF453A);
            ui.center(Integer.toString(day), x, y, now ? 0xFFFFFFFF : ui.text);
        }
        ui.center("В игре идёт день " + Minecraft.getInstance().level.getDayTime() / 24000, W / 2, 214, ui.sub);
    }

    private static String stamp(long millis) {
        return String.format("%02d:%02d", millis / 60000, millis / 1000 % 60);
    }

    private void clock() {
        home("Часы");
        ui.center("Время в мире: " + Ui.clock(), W / 2, 48, ui.text);
        ui.center("Ваше время: " + String.format("%tR", new Date()), W / 2, 62, ui.sub);
        long elapsed = stopwatchSaved + (stopwatchStart == 0 ? 0 : System.currentTimeMillis() - stopwatchStart);
        ui.center("Секундомер", W / 2, 92, ui.sub);
        ui.center(stamp(elapsed) + "." + elapsed / 100 % 10, W / 2, 106, ui.text);
        ui.button(14, 122, 62, 18, stopwatchStart == 0 ? "Старт" : "Стоп", 0xFF30D158, () -> {
            if (stopwatchStart == 0) stopwatchStart = System.currentTimeMillis();
            else { stopwatchSaved += System.currentTimeMillis() - stopwatchStart; stopwatchStart = 0; }
        });
        ui.button(84, 122, 62, 18, "Сброс", 0xFF636366, () -> { stopwatchStart = 0; stopwatchSaved = 0; });
        ui.center("Таймер", W / 2, 164, ui.sub);
        ui.center(timerEnd == 0 ? timerMinutes + " мин" : stamp(Math.max(0, timerEnd - System.currentTimeMillis())), W / 2, 178, ui.text);
        ui.button(14, 194, 30, 18, "-", ui.card, () -> timerMinutes = Math.max(1, timerMinutes - 1));
        ui.button(116, 194, 30, 18, "+", ui.card, () -> timerMinutes = Math.min(60, timerMinutes + 1));
        ui.button(50, 194, 60, 18, timerEnd == 0 ? "Запуск" : "Отмена", 0xFFFF9F0A,
                () -> timerEnd = timerEnd == 0 ? System.currentTimeMillis() + timerMinutes * 60_000L : 0);
    }

    /** Проверяется каждый тик клиента, даже при закрытом телефоне. */
    static void tickTimer() {
        if (timerEnd != 0 && System.currentTimeMillis() >= timerEnd) {
            timerEnd = 0;
            ClientState.notice("timer", "Часы", "Таймер завершён");
        }
    }

    // ------------------------------------------------------------ напоминания

    private void reminders() {
        home("Напоминания");
        List<String> items = new ArrayList<>();
        for (String line : ClientState.data.me.setting("reminders", "").split("\n")) if (line.length() > 1) items.add(line);
        ui.field("reminder", 6, 42, 126, "Новое напоминание");
        ui.button(135, 42, 19, 16, "+", 0xFF0A84FF, () -> submit("reminder"));
        int y = scrollFrom(64, BOTTOM);
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            boolean done = items.get(i).startsWith("1");
            Ui.rounded(ui.g, 6, y, W - 12, 22, 7, ui.card);
            Ui.rounded(ui.g, 11, y + 5, 12, 12, 6, done ? 0xFFFF9F0A : 0x66888888);
            ui.label(Ui.fit(items.get(i).substring(1), 98), 28, y + 7, done ? ui.sub : ui.text);
            ui.click(6, y, 126, 22, () -> {
                items.set(index, (done ? "0" : "1") + items.get(index).substring(1));
                Net.send("data", "reminders", String.join("\n", items));
            });
            ui.button(134, y + 3, 16, 16, "x", 0xFF636366, () -> {
                items.remove(index);
                Net.send("data", "reminders", String.join("\n", items));
            });
            y += 25;
        }
        ui.endScroll(y);
    }

    boolean submit(String field) {
        if (field.equals("reminder")) {
            String all = ClientState.data.me.setting("reminders", "");
            String next = "0" + ui.value("reminder") + (all.isEmpty() ? "" : "\n" + all);
            if (ui.value("reminder").isEmpty() || next.length() > 1000) return true;
            Net.send("data", "reminders", next);
            ui.fields.remove("reminder");
            return true;
        }
        if (field.equals("url")) {
            String text = ui.value("url");
            if (!text.isEmpty()) visit(text.startsWith("main://") ? text : "main://search/" + text);
            ui.focus = null;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ новости, здоровье, кошелёк

    private int news(int y) {
        long online = data().people.stream().filter(p -> p.online).count();
        y = card(y, "Сейчас в сети: " + online, "Погода: " + Apps.weatherName(), null);
        for (int i = 0; i < Math.min(5, data().videos.size()); i++) {
            Model.Video v = data().videos.get(i);
            y = card(y, "Новое видео: " + v.title, "от " + v.channel, () -> screen.open("video", v.id));
        }
        int shown = 0;
        for (Model.Post p : data().posts) {
            if (p.story || shown++ >= 5) continue;
            y = card(y, ClientState.name(p.author) + " публикует", p.text.isEmpty() ? "новое фото" : p.text,
                    () -> screen.open("post", p.id));
        }
        return y;
    }

    private void health() {
        home("Здоровье");
        var p = Minecraft.getInstance().player;
        int y = 44;
        y = meter(y, "Сердца", Math.round(p.getHealth()), Math.round(p.getMaxHealth()), 0xFFFF375F);
        y = meter(y, "Сытость", p.getFoodData().getFoodLevel(), 20, 0xFFFF9F0A);
        y = meter(y, "Броня", p.getArmorValue(), 20, 0xFF64D2FF);
        y = card(y, "Уровень опыта", Integer.toString(p.experienceLevel), null);
        card(y, "Пройдено за сессию", Math.round(ClientEvents.distance) + " блоков", null);
    }

    private int meter(int y, String name, int value, int max, int color) {
        Ui.rounded(ui.g, 6, y, W - 12, 30, 7, ui.card);
        ui.label(name, 12, y + 6, ui.text);
        ui.label(value + "/" + max, 148 - Ui.font().width(value + "/" + max), y + 6, ui.sub);
        Ui.rounded(ui.g, 12, y + 19, 136, 5, 2, 0x44888888);
        if (value > 0) Ui.rounded(ui.g, 12, y + 19, Math.min(136, 136 * value / Math.max(1, max)), 5, 2, color);
        return y + 34;
    }

    private void wallet() {
        home("Кошелёк");
        var inventory = Minecraft.getInstance().player.getInventory();
        String[] names = {"Изумруды", "Алмазы", "Золотые слитки", "Железные слитки", "Незерит"};
        net.minecraft.world.item.Item[] items = {Items.EMERALD, Items.DIAMOND, Items.GOLD_INGOT, Items.IRON_INGOT, Items.NETHERITE_INGOT};
        int[] colors = {0xFF1F8A4C, 0xFF1F7E8C, 0xFF9C7A14, 0xFF6B6B70, 0xFF3D2F33};
        int y = 44;
        for (int i = 0; i < items.length; i++) {
            Ui.rounded(ui.g, 8, y, W - 16, 40, 10, colors[i]);
            ui.label(names[i], 16, y + 8, 0xFFFFFFFF);
            ui.label("в инвентаре: " + inventory.countItem(items[i]), 16, y + 24, 0xFFFFFFFF);
            y += 46;
        }
    }

    // ------------------------------------------------------------ браузер

    private void visit(String url) {
        Tab tab = tabs.get(current);
        while (tab.pages.size() > tab.position + 1) tab.pages.remove(tab.pages.size() - 1);
        tab.pages.add(url);
        tab.position++;
        ui.scroll = 0;
        ui.focus = null;
        ui.fields.remove("url");
        if (!url.equals("main://history")) {
            String history = url + "\n" + ClientState.data.me.setting("web_history", "");
            Net.send("data", "web_history", history.substring(0, Math.min(1000, history.length())));
        }
    }

    private List<String> stored(String key) {
        List<String> list = new ArrayList<>();
        for (String s : ClientState.data.me.setting(key, "").split("\n")) if (!s.isBlank()) list.add(s);
        return list;
    }

    private void browser() {
        current = Math.max(0, Math.min(current, tabs.size() - 1));
        Tab tab = tabs.get(current);
        String url = tab.url();
        ui.button(6, 22, 18, 14, "x", ui.card, () -> screen.open("home", ""));
        ui.button(27, 22, 70, 14, "Вкладка " + (current + 1) + "/" + tabs.size(), ui.card, () -> { current = (current + 1) % tabs.size(); ui.scroll = 0; });
        ui.button(100, 22, 25, 14, "+", ui.card, () -> {
            if (tabs.size() < 6) { tabs.add(new Tab()); current = tabs.size() - 1; ui.scroll = 0; }
        });
        ui.button(129, 22, 25, 14, "-", ui.card, () -> {
            if (tabs.size() > 1) tabs.remove(current);
            else tabs.set(0, new Tab());
            current = 0;
            ui.scroll = 0;
        });
        if (!"url".equals(ui.focus)) ui.fields.put("url", url.equals("main://home") ? ""
                : url.startsWith("main://search/") ? url.substring(14) : url);
        ui.field("url", 6, 40, 148, "Поиск или адрес");

        int y = scrollFrom(60, BOTTOM - 22);
        List<String> bookmarks = stored("bookmarks");
        if (url.equals("main://home")) {
            ui.center("MainSearch", W / 2, y + 6, 0xFF0A84FF);
            String[][] sites = {{"tube", "MainTube"}, {"market", "Market"}, {"social", "Social"}, {"news", "News"}};
            for (int i = 0; i < sites.length; i++) {
                int x = 9 + i * 37;
                String id = sites[i][0];
                Gfx.icon(ui.g, id, x + 3, y + 22, 26);
                ui.center(Ui.fit(sites[i][1], 36), x + 16, y + 52, ui.sub);
                ui.click(x, y + 22, 34, 40, () -> visit("main://" + id));
            }
            y += 70;
            for (String b : bookmarks) y = card(y, "\u2605 " + title(b), b, () -> visit(b));
        } else if (url.equals("main://news")) {
            y = news(y);
        } else if (url.equals("main://tube")) {
            for (String id : data().recommended) {
                Model.Video v = video(id);
                if (v != null) y = card(y, v.title, v.channel, () -> screen.open("video", v.id));
            }
        } else if (url.equals("main://market")) {
            for (String id : Catalog.MARKET_APPS) {
                boolean has = data().me.installed.contains(id);
                y = card(y, Apps.info(id).title(), has ? "Установлено, нажмите для удаления" : "Нажмите, чтобы скачать",
                        () -> Net.send(has ? "uninstall" : "install", id));
            }
        } else if (url.equals("main://social")) {
            for (Model.Post p : data().posts)
                y = card(y, ClientState.name(p.author), p.text.isEmpty() ? "фото" : p.text, () -> screen.open("post", p.id));
            if (data().posts.isEmpty()) y = card(y, "Пока пусто", "Откройте MainSocial", () -> screen.open("social", ""));
        } else if (url.equals("main://history")) {
            y = card(y, "Очистить историю", "", () -> Net.send("data", "web_history", ""));
            for (String h : stored("web_history")) y = card(y, title(h), h, () -> visit(h));
        } else if (url.startsWith("main://search/")) {
            y = search(y, url.substring(14).toLowerCase(Locale.ROOT));
        } else {
            y = card(y, "Страница не найдена", url, () -> visit("main://home"));
        }
        ui.endScroll(y);

        int bar = BOTTOM - 18;
        ui.button(6, bar, 24, 16, "<", ui.card, () -> { if (tab.position > 0) { tab.position--; ui.scroll = 0; } });
        ui.button(32, bar, 24, 16, ">", ui.card, () -> { if (tab.position < tab.pages.size() - 1) { tab.position++; ui.scroll = 0; } });
        ui.button(58, bar, 34, 16, "Дом", ui.card, () -> visit("main://home"));
        boolean saved = bookmarks.contains(url);
        ui.button(94, bar, 24, 16, saved ? "\u2605" : "\u2606", ui.card, () -> {
            if (!bookmarks.remove(url)) bookmarks.add(0, url);
            String joined = String.join("\n", bookmarks);
            Net.send("data", "bookmarks", joined.substring(0, Math.min(1000, joined.length())));
        });
        ui.button(120, bar, 34, 16, "Ист.", ui.card, () -> visit("main://history"));
    }

    private static String title(String url) {
        if (url.startsWith("main://search/")) return "Поиск: " + url.substring(14);
        return switch (url) {
            case "main://home" -> "Домашняя";
            case "main://tube" -> "MainTube";
            case "main://market" -> "MainMarket";
            case "main://social" -> "MainSocial";
            case "main://news" -> "MainNews";
            case "main://history" -> "История";
            default -> url;
        };
    }

    private Model.Video video(String id) {
        Model.Video v = Catalog.VIDEOS.get(id);
        if (v != null) return v;
        for (Model.Video u : data().videos) if (u.id.equals(id)) return u;
        return null;
    }

    private int search(int y, String query) {
        int start = y;
        for (String site : new String[] {"tube", "market", "social", "news"})
            if (("main" + site).contains(query)) y = card(y, title("main://" + site), "Сайт", () -> visit("main://" + site));
        for (String id : data().recommended) {
            Model.Video v = video(id);
            if (v != null && (v.title + " " + v.channel).toLowerCase(Locale.ROOT).contains(query))
                y = card(y, v.title, "Видео, " + v.channel, () -> screen.open("video", v.id));
        }
        for (Snapshot.Person p : data().people)
            if (p.name.toLowerCase(Locale.ROOT).contains(query))
                y = card(y, p.name, "Профиль", () -> screen.open("channel", "u:" + p.id));
        for (Model.Post p : data().posts)
            if (p.text.toLowerCase(Locale.ROOT).contains(query))
                y = card(y, p.text, "Публикация, " + ClientState.name(p.author), () -> screen.open("post", p.id));
        if (y == start) y = card(y, "Ничего не найдено", query, null);
        return y;
    }
}
