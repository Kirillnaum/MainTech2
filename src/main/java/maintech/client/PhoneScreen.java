package maintech.client;

import java.util.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import maintech.MainTech;
import maintech.PhoneItem;
import maintech.net.Net;

/** Корпус телефона, экран блокировки, домашний экран и навигация. Приложения - в {@link Apps}. */
public final class PhoneScreen extends Screen {
    static final int W = 160, H = 320, TOP = 34, BOTTOM = 306, TOP_CUT = 18;
    private static long lastUsed; // разблокировка действует минуту после закрытия

    final Ui ui = new Ui();
    final Apps apps = new Apps(this);
    String app = "home", arg = "";
    private boolean locked = System.currentTimeMillis() - lastUsed > 60_000;
    private final long openedAt = System.currentTimeMillis();
    private long movedAt, unlockAt;
    int originX, originY;
    private int page, pressX = -1, pressY;
    private boolean control;
    private long volumeShownAt;
    private String sliding;
    private int slideX, slideW, slideMin;
    float scale = 1;

    public PhoneScreen() {
        super(Component.literal("MainPhone"));
    }

    /** Окно программы на компьютере: то же приложение и те же данные MainCloud, без корпуса телефона. */
    PcContext pc;
    boolean closed;

    PhoneScreen(PcContext context, String app) {
        this();
        pc = context;
        locked = false;
        minecraft = net.minecraft.client.Minecraft.getInstance();
        open(app, "");
    }

    void renderWindow(GuiGraphics g, int x, int y, float windowScale, int mouseX, int mouseY, boolean dark) {
        originX = x;
        originY = y - (int) (TOP_CUT * windowScale);
        scale = windowScale;
        ui.mouseX = (int) ((mouseX - originX) / scale);
        ui.mouseY = (int) ((mouseY - originY) / scale);
        ui.begin(g, dark);
        g.pose().pushPose();
        g.pose().translate(originX, originY, 0);
        g.pose().scale(scale, scale, 1);
        g.enableScissor(originX, originY + (int) (TOP_CUT * scale), originX + (int) (W * scale), originY + (int) ((H - 10) * scale));
        g.fill(0, TOP_CUT, W, H - 10, ui.bg);
        if (ClientState.data == null) ui.center("Подключение к MainCloud...", W / 2, H / 2, ui.text);
        else if (ClientState.data.me.loggedOut) signedOut();
        else if (ClientState.data.callState != 0) apps.call();
        else apps.render(app, arg);
        g.disableScissor();
        g.pose().popPose();
    }

    void open(String nextApp, String nextArg) {
        control = false;
        if (pc != null && nextApp.equals("home")) { closed = true; return; }
        app = nextApp;
        arg = nextArg;
        ui.scroll = 0;
        ui.focus = null;
        movedAt = System.currentTimeMillis();
        apps.opened();
        Net.send("sync");
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        if (!locked) lastUsed = System.currentTimeMillis();
    }

    @Override
    public void tick() {
        ItemStack stack = ClientEvents.phone();
        if (stack.isEmpty() || PhoneItem.battery(stack) <= 0) onClose();
        apps.tick();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!app.equals("camera") || locked) renderBackground(g);
        long now = System.currentTimeMillis();
        scale = Math.min((height - 10f) / (H + 10), (width - 24f) / W);
        float slide = Math.max(0, 1 - (now - openedAt) / 220f);
        originX = (int) ((width - W * scale) / 2);
        originY = (int) ((height - H * scale) / 2 + slide * slide * height);
        ui.mouseX = (int) ((mouseX - originX) / scale);
        ui.mouseY = (int) ((mouseY - originY) / scale);
        ui.begin(g, ClientState.setting("dark", 0) == 1);

        g.pose().pushPose();
        g.pose().translate(originX, originY, 0);
        g.pose().scale(scale, scale, 1);
        boolean plain = locked || app.equals("home");
        if (plain) Ui.wallpaper(g, 2, 2, W - 4, H - 4, ClientState.setting("wallpaper", 0));
        else if (!app.equals("camera") || ClientState.data == null || ClientState.data.callState != 0)
            g.fill(2, 2, W - 2, H - 2, ui.bg);

        if (ClientState.data == null) ui.center("Подключение к MainCloud...", W / 2, H / 2, 0xFFFFFFFF);
        else if (ClientState.data.me.loggedOut) signedOut();
        else if (ClientState.data.callState != 0) apps.call();
        else if (locked) lockScreen(now);
        else if (app.equals("home")) home();
        else {
            float t = Math.max(0, 1 - (now - movedAt) / 160f);
            g.pose().pushPose();
            g.pose().translate(t * t * 30, 0, 0);
            apps.render(app, arg);
            g.pose().popPose();
        }
        statusBar(plain || app.equals("camera"));
        banner(now);
        if (!locked) ui.click(W / 2 - 30, H - 14, 60, 12, () -> open("home", ""));
        Ui.rounded(g, W / 2 - 22, H - 7, 44, 3, 1, plain || app.equals("camera") ? 0xFFFFFFFF : ui.text);
        if (!locked) ui.click(104, 2, 54, 19, () -> control = true); // нажатие на батарею тоже открывает
        if (control && !locked && ClientState.data != null && !ClientState.data.me.loggedOut) controlCenter();
        if (now - volumeShownAt < 1500) volumeBar();
        int dim = (100 - ClientState.setting("brightness", 100)) * 2; // яркость - затемнение экрана
        if (dim > 0) g.fill(2, 2, W - 2, H - 2, dim << 24);
        Gfx.frame(g);
        ui.click(-10, 46, 12, 17, () -> open("camera", ""));
        ui.click(-10, 70, 12, 27, () -> volume(10));
        ui.click(-10, 102, 12, 27, () -> volume(-10));
        ui.click(158, 84, 12, 45, this::lock);
        g.pose().popPose();
    }

    private void statusBar(boolean onWallpaper) {
        int color = onWallpaper || ClientState.data != null && ClientState.data.callState != 0 ? 0xFFFFFFFF : ui.text;
        ui.label(Ui.clock(), 10, 8, color);
        boolean calling = ClientState.data != null && ClientState.data.callState != 0;
        Ui.rounded(ui.g, W / 2 - (calling ? 34 : 22), 6, calling ? 68 : 44, 13, 6, 0xFF000000); // Dynamic Island
        if (calling) ui.center("\u25CF вызов", W / 2, 9, 0xFF30D158);
        // сеть (по пингу), Wi-Fi, батарея
        boolean airplane = ClientState.setting("airplane", 0) == 1;
        PlayerInfo info = minecraft.getConnection() == null || minecraft.player == null ? null
                : minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
        int ping = info == null ? 0 : info.getLatency();
        int bars = ping < 80 ? 4 : ping < 180 ? 3 : ping < 350 ? 2 : 1;
        if (airplane) ui.label("\u2708", 114, 8, color);
        else if (ClientState.setting("cell", 1) == 1) for (int i = 0; i < 4; i++) ui.g.fill(112 + i * 3, 15 - i * 2, 114 + i * 3, 16, i < bars ? color : 0x55888888);
        if (!airplane && ClientState.setting("wifi", 1) == 1) {
            ui.g.fill(126, 10, 135, 11, color);
            ui.g.fill(128, 12, 133, 13, color);
            ui.g.fill(130, 14, 131, 16, color);
        }
        int battery = PhoneItem.battery(ClientEvents.phone());
        ui.g.fill(138, 9, 152, 16, 0x66888888);
        ui.g.fill(139, 10, 139 + 12 * battery / 100, 15, battery <= 20 ? 0xFFFF453A : color);
        ui.g.fill(152, 11, 153, 14, color);
    }

    private void banner(long now) {
        if (ClientState.banners.isEmpty()) return;
        ClientState.Banner b = ClientState.banners.get(0);
        long age = now - b.time();
        if (age >= 4000 || b.type().equals("ring")) return;
        int y = 22 - (age < 180 ? (int) ((180 - age) / 6) : 0);
        Ui.rounded(ui.g, 6, y, W - 12, 30, 9, 0xF02C2C2E);
        ui.label(Ui.fit(b.title(), W - 26), 13, y + 5, 0xFFFFFFFF);
        ui.label(Ui.fit(b.body(), W - 26), 13, y + 17, 0xFFAEAEB2);
    }

    private void lockScreen(long now) {
        int lift = unlockAt == 0 ? 0 : (int) Math.min(H, (now - unlockAt) * 2);
        if (lift >= H) { locked = false; unlockAt = 0; return; }
        ui.g.pose().pushPose();
        ui.g.pose().translate(0, -lift, 0);
        ui.g.pose().pushPose();
        ui.g.pose().translate(W / 2f, 44, 0);
        ui.g.pose().scale(3, 3, 1);
        ui.center(Ui.clock(), 0, 0, 0xFFFFFFFF);
        ui.g.pose().popPose();
        ui.center("День " + minecraft.level.getDayTime() / 24000, W / 2, 74, 0xFFDDDDDD);
        int y = 100;
        for (int i = 0; i < Math.min(3, ClientState.banners.size()); i++, y += 34) {
            ClientState.Banner b = ClientState.banners.get(i);
            Ui.rounded(ui.g, 8, y, W - 16, 30, 9, 0xAA1C1C1E);
            ui.label(Ui.fit(b.title(), W - 30), 15, y + 5, 0xFFFFFFFF);
            ui.label(Ui.fit(b.body(), W - 30), 15, y + 17, 0xFFCCCCCC);
        }
        ui.center("Нажмите, чтобы открыть", W / 2, H - 30, 0xFFFFFFFF);
        ui.g.pose().popPose();
        ui.click(2, 24, W - 4, H - 26, () -> {
            unlockAt = System.currentTimeMillis();
            ClientState.play(MainTech.UNLOCK.get());
        });
    }

    void lock() {
        if (locked) { onClose(); return; }
        locked = true;
        lastUsed = 0;
        app = "home";
        ClientState.play(MainTech.LOCK.get());
    }

    private void signedOut() {
        Ui.rounded(ui.g, 10, 100, W - 20, 90, 10, ui.card);
        ui.center("MainID", W / 2, 112, ui.text);
        ui.center("Вы вышли из аккаунта", W / 2, 130, ui.sub);
        ui.button(24, 156, W - 48, 20, "Войти", 0xFF0A84FF, () -> Net.send("login"));
    }

    private static final List<String> DOCK = List.of("phone", "browser", "messages", "music");

    private void home() {
        LinkedHashSet<String> all = new LinkedHashSet<>(maintech.core.Catalog.SYSTEM_APPS);
        all.addAll(ClientState.data.me.installed);
        all.removeAll(DOCK);
        List<String> ids = new ArrayList<>(all);
        int firstPage = 12, pages = 1 + Math.max(0, (ids.size() - firstPage + 15) / 16);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page == 0 ? 0 : firstPage + (page - 1) * 16, to = Math.min(ids.size(), from + (page == 0 ? firstPage : 16));
        int top = 26;
        if (page == 0) { // виджеты: погода и место
            ui.g.fillGradient(10, 28, 78, 88, 0xFF3A6FD8, 0xFF6FA8F0);
            ui.label(Ui.fit(biomeName(), 60), 14, 33, 0xFFFFFFFF);
            ui.label(Math.round(minecraft.level.getBiome(minecraft.player.blockPosition()).value().getBaseTemperature() * 20) + "\u00b0", 14, 48, 0xFFFFFFFF);
            ui.label(Apps.weatherName(), 14, 72, 0xFFFFFFFF);
            ui.click(10, 28, 68, 60, () -> open("weather", ""));
            ui.g.fillGradient(82, 28, 150, 88, 0xFFBFE3B0, 0xFF8FCB9A);
            ui.g.fill(82, 50, 150, 55, 0xFFFFFFFF);
            ui.g.fill(104, 28, 108, 88, 0xFFFFD65A);
            Ui.rounded(ui.g, 111, 40, 10, 10, 5, 0xFF0A84FF);
            ui.g.fill(84, 68, 148, 86, 0xEEFFFFFF);
            ui.label("X " + minecraft.player.getBlockX(), 87, 69, 0xFF000000);
            ui.label("Z " + minecraft.player.getBlockZ(), 87, 78, 0xFF555555);
            ui.click(82, 28, 68, 60, () -> open("maps", ""));
            top = 96;
        }
        for (int i = from; i < to; i++) icon(ids.get(i), 11 + (i - from) % 4 * 36, top + (i - from) / 4 * 43, true);
        if (pages > 1) {
            for (int i = 0; i < pages; i++) {
                int index = i;
                Ui.rounded(ui.g, W / 2 - pages * 5 + i * 10, H - 66, 5, 5, 2, i == page ? 0xFFFFFFFF : 0x66FFFFFF);
                ui.click(W / 2 - pages * 5 + i * 10 - 3, H - 70, 11, 12, () -> page = index);
            }
        }
        Ui.rounded(ui.g, 8, H - 56, W - 16, 42, 16, 0x55FFFFFF);
        int x = 13;
        for (String id : DOCK) {
            icon(id, x, H - 49, false);
            x += 36;
        }
    }

    private String biomeName() {
        return minecraft.level.getBiome(minecraft.player.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("?");
    }

    private void icon(String id, int x, int y, boolean caption) {
        Gfx.icon(ui.g, id, x + 1, y, 28);
        if (caption) {
            String title = Apps.info(id).title();
            ui.g.pose().pushPose();
            ui.g.pose().translate(x + 15, y + 31, 0);
            ui.g.pose().scale(0.7f, 0.7f, 1);
            ui.center(title, 0, 0, 0xFFFFFFFF);
            ui.g.pose().popPose();
        }
        int badge = id.equals("messages") ? ClientState.unread(null) : 0;
        if (badge > 0) {
            Ui.rounded(ui.g, x + 22, y - 4, 12, 10, 5, 0xFFFF453A);
            ui.center(Integer.toString(badge), x + 28, y - 3, 0xFFFFFFFF);
        }
        ui.click(x, y, 30, 37, () -> open(id, ""));
    }

    // ------------------------------------------------------------ громкость, музыка, пункт управления

    void volume(int delta) {
        int value = Math.max(0, Math.min(100, ClientState.setting("volume", 70) + delta));
        if (ClientState.data == null) return;
        ClientState.data.me.settings.put("volume", Integer.toString(value)); // сразу на экране
        Net.send("setting", "volume", Integer.toString(value));
        if (MusicPlayer.mine() >= 0) Net.send("music_volume", Integer.toString(value));
        volumeShownAt = System.currentTimeMillis();
    }

    void play(int track) {
        if (pc != null && !pc.audible()) {
            ClientState.notice("timer", "Нет звука", "Подключите колонки или наушники");
            return;
        }
        Net.send("music", Integer.toString(track), Integer.toString(ClientState.setting("volume", 70)));
    }

    private void volumeBar() {
        int value = ClientState.setting("volume", 70);
        Ui.rounded(ui.g, 6, 60, 12, 70, 6, 0xCC2C2C2E);
        if (value > 3) Ui.rounded(ui.g, 6, 130 - 70 * value / 100, 12, 70 * value / 100, 6, 0xFFFFFFFF);
    }

    void slider(int x, int y, int w, String key, int fallback, int min) {
        int value = ClientState.setting(key, fallback);
        Ui.rounded(ui.g, x, y, w, 10, 5, 0x66888888);
        Ui.rounded(ui.g, x, y, Math.max(10, w * value / 100), 10, 5, 0xFFFFFFFF);
        ui.click(x, y - 3, w, 16, () -> {
            sliding = key;
            slideX = x;
            slideW = w;
            slideMin = min;
            slide(ui.mouseX);
        });
    }

    private void slide(int x) {
        int value = Math.max(slideMin, Math.min(100, (x - slideX) * 100 / slideW));
        if (ClientState.data != null) ClientState.data.me.settings.put(sliding, Integer.toString(value));
    }

    private void tile(int x, int y, String glyph, String label, boolean on, int color, Runnable action) {
        Ui.rounded(ui.g, x, y, 44, 40, 12, on ? color : 0xAA3A3A3C);
        ui.center(glyph, x + 22, y + 9, 0xFFFFFFFF);
        ui.g.pose().pushPose();
        ui.g.pose().translate(x + 22, y + 26, 0);
        ui.g.pose().scale(0.7f, 0.7f, 1);
        ui.center(label, 0, 0, 0xFFFFFFFF);
        ui.g.pose().popPose();
        ui.click(x, y, 44, 40, action);
    }

    private void controlCenter() {
        ui.g.pose().pushPose();
        ui.g.fill(2, 2, W - 2, H - 2, 0xE6101018);
        ui.click(-2, 0, W + 4, H, () -> control = false); // нажатие мимо плиток закрывает
        boolean airplane = ClientState.setting("airplane", 0) == 1;
        tile(10, 34, "\u2708", "Авиарежим", airplane, 0xFFFF9500, () -> SettingsApp.toggle(ui, "airplane", 0));
        tile(58, 34, "\u25BD", "Wi-Fi", !airplane && ClientState.setting("wifi", 1) == 1, 0xFF0A84FF, () -> SettingsApp.toggle(ui, "wifi", 1));
        tile(106, 34, "\u2191", "Сеть", !airplane && ClientState.setting("cell", 1) == 1, 0xFF30D158, () -> SettingsApp.toggle(ui, "cell", 1));
        tile(10, 80, "\u263E", "Не беспокоить", ClientState.setting("notify", 1) == 0, 0xFF5E5CE6, () -> SettingsApp.toggle(ui, "notify", 1));
        tile(58, 80, "\u25D0", "Тёмная тема", ClientState.setting("dark", 0) == 1, 0xFF636366, () -> SettingsApp.toggle(ui, "dark", 0));
        tile(106, 80, "\u25C9", "Камера", false, 0, () -> { control = false; open("camera", ""); });
        int playing = MusicPlayer.mine();
        Ui.rounded(ui.g, 10, 128, 140, 34, 12, 0xAA3A3A3C);
        ui.label(Ui.fit(playing < 0 ? "Музыка" : maintech.core.Catalog.TRACKS[playing], 100), 18, 141, 0xFFFFFFFF);
        ui.button(122, 135, 22, 20, playing < 0 ? "\u25B6" : "\u25A0", 0xFFFF2D55, () -> play(playing < 0 ? 0 : -1));
        ui.label("Яркость", 12, 176, 0xFFCCCCCC);
        slider(10, 188, 140, "brightness", 100, 20);
        ui.label("Громкость", 12, 208, 0xFFCCCCCC);
        slider(10, 220, 140, "volume", 70, 0);
        tile(34, 244, "\u2699", "Настройки", false, 0, () -> { control = false; open("settings", ""); });
        tile(82, 244, "\u25B2", "Закрыть", false, 0, () -> control = false);
        ui.g.pose().popPose();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        int x = (int) ((mouseX - originX) / scale), y = (int) ((mouseY - originY) / scale);
        if (sliding != null) slide(x);
        else if (pressX >= 0) {
            if (!locked && !control && app.equals("home") && Math.abs(x - pressX) > 40) { // листание страниц
                page += x < pressX ? 1 : -1;
                pressX = -1;
                return true;
            }
            if (!locked && pressX > 90 && pressY < 30 && y - pressY > 25) control = true;
            if (control && y - pressY < -40) control = false;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (sliding != null) {
            int value = ClientState.setting(sliding, 100);
            Net.send("setting", sliding, Integer.toString(value));
            if (sliding.equals("volume") && MusicPlayer.mine() >= 0) Net.send("music_volume", Integer.toString(value));
            sliding = null;
        }
        pressX = -1;
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return true;
        pressX = (int) ((mouseX - originX) / scale);
        pressY = (int) ((mouseY - originY) / scale);
        ui.mouseX = pressX;
        if (ui.press(pressX, pressY) && (pc == null || pc.audible())) ClientState.play(MainTech.CLICK.get());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (app.equals("home")) page += delta < 0 ? 1 : -1;
        else if (app.equals("tiktok")) apps.swipe(delta < 0 ? 1 : -1);
        else ui.scroll = Math.max(0, Math.min(ui.maxScroll, ui.scroll - (int) (delta * 18)));
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (ui.focus == null || c == '\u00a7') return false;
        String value = ui.fields.getOrDefault(ui.focus, "");
        if (value.length() < 200) ui.fields.put(ui.focus, value + c);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && pc == null) { onClose(); return true; }
        if (ui.focus != null) {
            String value = ui.fields.getOrDefault(ui.focus, "");
            if (key == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty())
                ui.fields.put(ui.focus, value.substring(0, value.length() - 1));
            else if (isPaste(key)) {
                String pasted = value + minecraft.keyboardHandler.getClipboard().replaceAll("[\\r\\n\u00a7]", " ");
                ui.fields.put(ui.focus, pasted.substring(0, Math.min(200, pasted.length())));
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) apps.submit(ui.focus);
            return true;
        }
        if (apps.key(key)) return true;
        if (pc != null) return false;
        if (ClientEvents.OPEN.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
}
