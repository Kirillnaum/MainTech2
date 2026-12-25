package maintech.client;

import java.util.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import maintech.MainTech;
import maintech.core.PcSpec;
import maintech.net.Net;

/** Монитор компьютера: загрузка, рабочий стол, панель задач, меню «Пуск» и окна трёх систем. */
public final class ComputerScreen extends Screen {
    private record Program(String id, String title, String icon, int minTier) {}

    private static final Program[] PROGRAMS = {
            new Program("files", "Проводник", "photos", 1), new Program("trash", "Корзина", "reminders", 1),
            new Program("browser", "Браузер", "browser", 1), new Program("notes", "Блокнот", "notes", 1),
            new Program("calc", "Калькулятор", "calc", 1), new Program("games", "Игры", "snake", 1),
            new Program("messages", "Сообщения", "messages", 1), new Program("taskmgr", "Диспетчер", "health", 1),
            new Program("pcsettings", "Параметры", "settings", 1), new Program("phone", "Звонки", "phone", 2),
            new Program("tube", "MainTube", "tube", 2), new Program("social", "Social", "social", 2),
            new Program("music", "Музыка", "music", 2), new Program("photos", "Галерея", "camera", 2),
            new Program("tiktok", "MainTikTok", "tiktok", 3), new Program("market", "Market", "market", 3),
    };

    private static final class Window {
        final Program program;
        final PhoneScreen view;
        int x, y;
        boolean minimized, maximized;
        Window(Program program, PhoneScreen view, int x, int y) { this.program = program; this.view = view; this.x = x; this.y = y; }
    }

    private static final int DH = 340, BAR = 22, TITLE = 14;

    private final PcContext pc;
    private final int desktopWidth;
    private final List<Window> windows = new ArrayList<>(); // последнее - верхнее
    private final long openedAt = System.currentTimeMillis(); // пакет о посадке может прийти чуть позже
    private long bootStart, shutdownAt;
    private boolean startMenu, chimed, restart;
    private Window dragged;
    private int dragX, dragY, originX, originY;
    private float scale = 1;

    private ComputerScreen(PcSpec.Tier tier, int parts, boolean cold) {
        super(Component.literal("MainPC"));
        pc = new PcContext(tier, parts);
        desktopWidth = new int[] {453, 544, 680}[tier.ordinal()]; // 4:3, 16:10, широкий
        bootStart = cold ? System.currentTimeMillis() : 0;
        chimed = !cold;
    }

    public static void open(int tier, int parts, boolean cold) {
        if (tier < 0 || tier >= PcSpec.Tier.values().length) return;
        Net.send("sync");
        Minecraft.getInstance().setScreen(new ComputerScreen(PcSpec.Tier.values()[tier], parts, cold));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isPassenger() && System.currentTimeMillis() - openedAt > 1500) {
            onClose();
            return;
        }
        for (Window w : windows) w.view.apps.tick();
        if (windows.isEmpty() && !booting() && ClientState.data != null && ClientState.data.callState == 2)
            launch(programs().stream().filter(x -> x.id().equals("messages")).findFirst().orElseThrow()); // входящий звонок
    }

    private boolean booting() { return bootStart != 0 && System.currentTimeMillis() - bootStart < pc.tier.bootMillis; }

    // ------------------------------------------------------------ отрисовка

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        scale = Math.min((width - 24f) / desktopWidth, (height - 30f) / DH);
        originX = (int) ((width - desktopWidth * scale) / 2);
        originY = (int) ((height - DH * scale) / 2) - 4;
        monitor(g);
        pc.windows = windows.size();
        if (windows.stream().noneMatch(w -> w.program.id().equals("games") && !w.minimized)) pc.load = 0;

        if (shutdownAt != 0) {
            screen(g, 0xFF0A2A55);
            text(g, restart ? "Перезагрузка..." : "Завершение работы...", desktopWidth / 2, DH / 2, 0xFFFFFFFF);
            if (System.currentTimeMillis() - shutdownAt > pc.tier.bootMillis / 5) {
                shutdownAt = 0;
                if (restart) {
                    windows.clear();
                    bootStart = System.currentTimeMillis();
                    chimed = false;
                } else {
                    Net.send("pc_off");
                    onClose();
                }
            }
            return;
        }
        if (booting()) {
            boot(g);
            return;
        }
        if (!chimed) {
            chimed = true;
            if (pc.audible()) ClientState.play(MainTech.BOOT.get(pc.tier.ordinal()).get());
        }
        desktop(g);
        for (Window w : new ArrayList<>(windows)) {
            if (w.view.closed) windows.remove(w);
            else if (!w.minimized) window(g, w, mouseX, mouseY, w == windows.get(windows.size() - 1));
        }
        taskbar(g);
        if (startMenu) startMenu(g);
        if (!ClientState.banners.isEmpty()) {
            ClientState.Banner b = ClientState.banners.get(0);
            if (System.currentTimeMillis() - b.time() < 4500) {
                push(g);
                g.fill(desktopWidth - 170, DH - BAR - 40, desktopWidth - 6, DH - BAR - 6, 0xF0202024);
                g.drawString(font, Ui.fit(b.title(), 154), desktopWidth - 164, DH - BAR - 35, 0xFFFFFFFF, false);
                g.drawString(font, Ui.fit(b.body(), 154), desktopWidth - 164, DH - BAR - 20, 0xFFBBBBBB, false);
                g.pose().popPose();
            }
        }
    }

    private void push(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(originX, originY, 0);
        g.pose().scale(scale, scale, 1);
    }

    private void text(GuiGraphics g, String s, int cx, int y, int color) {
        push(g);
        g.drawString(font, s, cx - font.width(s) / 2, y, color, false);
        g.pose().popPose();
    }

    private void screen(GuiGraphics g, int color) {
        push(g);
        g.fill(0, 0, desktopWidth, DH, color);
        g.pose().popPose();
    }

    /** Корпус монитора: белый старый, чёрный обычный, тонкий с RGB у игрового. */
    private void monitor(GuiGraphics g) {
        push(g);
        int border = pc.tier == PcSpec.Tier.RETRO ? 9 : pc.tier == PcSpec.Tier.MID ? 6 : 3;
        int color = pc.tier == PcSpec.Tier.RETRO ? 0xFFDAD6C8 : 0xFF17171A;
        g.fill(-border, -border, desktopWidth + border, DH + border + 4, color);
        g.fill(desktopWidth / 2 - 30, DH + border + 4, desktopWidth / 2 + 30, DH + border + 10, color);
        if (pc.tier == PcSpec.Tier.GAMING) {
            long t = System.currentTimeMillis() / 15;
            for (int x = 0; x < desktopWidth; x += 8)
                g.fill(x, DH + 4, Math.min(desktopWidth, x + 8), DH + 7, 0xFF000000 | java.awt.Color.HSBtoRGB((x + t) % 360 / 360f, 0.9f, 1f));
        }
        g.pose().popPose();
    }

    private void boot(GuiGraphics g) {
        long t = System.currentTimeMillis() - bootStart;
        double share = t / (double) pc.tier.bootMillis;
        screen(g, 0xFF000000);
        push(g);
        if (share < 0.25) {
            g.drawString(font, "MainTech BIOS " + pc.tier.year, 14, 14, 0xFFCCCCCC, false);
            String[] specs = pc.tier.specs();
            for (int i = 0; i < specs.length && i < share / 0.05; i++)
                g.drawString(font, specs[i] + " ... OK", 14, 34 + i * 12, 0xFF88FF88, false);
        } else if (share < 0.45) {
            g.pose().translate(desktopWidth / 2f, DH / 2f - 20, 0);
            g.pose().scale(3, 3, 1);
            g.drawString(font, "MainTech", -font.width("MainTech") / 2, 0, 0xFFFFFFFF, false);
        } else if (share < 0.85) {
            int cx = desktopWidth / 2, cy = DH / 2 - 30;
            int[] flag = {0xFFF25022, 0xFF7FBA00, 0xFF00A4EF, 0xFFFFB900};
            if (pc.tier == PcSpec.Tier.RETRO) { // сходящиеся огоньки
                for (int i = 0; i < 4; i++) {
                    double r = 30 * Math.max(0.3, 1 - (share - 0.45) * 3), a = t / 250.0 + i * Math.PI / 2;
                    int x = cx + (int) (Math.cos(a) * r), y = cy + (int) (Math.sin(a) * r);
                    g.fill(x - 4, y - 4, x + 4, y + 4, flag[i]);
                }
            } else {
                int tile = pc.tier == PcSpec.Tier.MID ? 0xFF00A4EF : 0xFF4CC2FF;
                for (int i = 0; i < 4; i++)
                    g.fill(cx - 17 + i % 2 * 18, cy - 17 + i / 2 * 18, cx - 1 + i % 2 * 18, cy - 1 + i / 2 * 18, tile);
                for (int i = 0; i < 6; i++) { // кольцо загрузки
                    double a = t / 220.0 - i * 0.45;
                    int x = cx + (int) (Math.cos(a) * 14), y = cy + 60 + (int) (Math.sin(a) * 14);
                    g.fill(x - 2, y - 2, x + 2, y + 2, 0xFFFFFFFF);
                }
            }
            String label = "Запуск " + pc.tier.os;
            g.drawString(font, label, cx - font.width(label) / 2, cy + 100, 0xFFFFFFFF, false);
        } else {
            g.fill(0, 0, desktopWidth, DH, pc.tier == PcSpec.Tier.RETRO ? 0xFF1D5A99 : pc.tier == PcSpec.Tier.MID ? 0xFF0063B1 : 0xFF1B1F3A);
            String hello = "Добро пожаловать" + (ClientState.data == null ? "" : ", " + ClientState.data.me.name);
            g.drawString(font, hello, (desktopWidth - font.width(hello)) / 2, DH / 2, 0xFFFFFFFF, false);
        }
        g.pose().popPose();
    }

    private List<Program> programs() {
        return Arrays.stream(PROGRAMS).filter(p -> p.minTier() <= pc.tier.ordinal() + 1).toList();
    }

    private void desktop(GuiGraphics g) {
        int choice = ClientState.setting("pc_wall", 0);
        int[][] walls = switch (pc.tier) {
            case RETRO -> new int[][] {{0xFF2A6FBF, 0xFF6FBF73}, {0xFF1E4D8C, 0xFF5AA9D6}, {0xFF5A3F8C, 0xFFD68A5A}, {0xFF206040, 0xFFB0D060}};
            case MID -> new int[][] {{0xFF003A70, 0xFF0078D7}, {0xFF101820, 0xFF2D5A7B}, {0xFF2B0A3D, 0xFF7B2D8E}, {0xFF0B3D2E, 0xFF1ABC9C}};
            case GAMING -> new int[][] {{0xFF0B0F2B, 0xFF3A1C71}, {0xFF05050A, 0xFF8E0E4F}, {0xFF02111F, 0xFF007C91}, {0xFF1A0500, 0xFFB33A00}};
        };
        push(g);
        g.fillGradient(0, 0, desktopWidth, DH, walls[Math.floorMod(choice, 4)][0], walls[Math.floorMod(choice, 4)][1]);
        List<Program> list = programs();
        for (int i = 0; i < list.size(); i++) {
            Program p = list.get(i);
            int x = 8 + i / 6 * 52, y = 8 + i % 6 * 46;
            Gfx.icon(g, p.icon(), x + 10, y, 26);
            g.pose().pushPose();
            g.pose().translate(x + 23, y + 30, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(font, p.title(), -font.width(p.title()) / 2, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    private float windowScale(Window w) { return w.maximized ? (DH - BAR - TITLE) / 292f : 0.82f; }

    private int windowWidth(Window w) { return (int) (PhoneScreen.W * windowScale(w)); }

    private int windowHeight(Window w) { return TITLE + (int) ((PhoneScreen.H - 10 - PhoneScreen.TOP_CUT) * windowScale(w)); }

    private int windowX(Window w) { return w.maximized ? (desktopWidth - windowWidth(w)) / 2 : w.x; }

    private int windowY(Window w) { return w.maximized ? 0 : w.y; }

    private void window(GuiGraphics g, Window w, int mouseX, int mouseY, boolean active) {
        int x = windowX(w), y = windowY(w), width = windowWidth(w), height = windowHeight(w);
        push(g);
        if (pc.tier == PcSpec.Tier.RETRO) {
            g.fill(x - 3, y - 1, x + width + 3, y + height + 3, active ? 0xD080B4E8 : 0xD0A8BCD0);
            g.fillGradient(x - 3, y - 1, x + width + 3, y + TITLE, 0xFFDCEBFA, active ? 0xFF8DBBE8 : 0xFFB4C4D4);
        } else if (pc.tier == PcSpec.Tier.MID) {
            g.fill(x - 1, y - 1, x + width + 1, y + height + 1, active ? 0xFF0078D7 : 0xFF777777);
            g.fill(x, y, x + width, y + TITLE, 0xFFFFFFFF);
        } else {
            Ui.rounded(g, x - 2, y - 2, width + 4, height + 4, 6, active ? 0xFF4A4A55 : 0xFF2C2C34);
        }
        int ink = pc.tier == PcSpec.Tier.GAMING ? 0xFFFFFFFF : 0xFF111111;
        g.drawString(font, Ui.fit(w.program.title(), width - 46), x + 4, y + 3, ink, false);
        g.drawString(font, "_", x + width - 36, y + 1, ink, false);
        g.drawString(font, "\u25A1", x + width - 24, y + 3, ink, false);
        g.fill(x + width - 13, y + 1, x + width, y + TITLE - 1, pc.tier == PcSpec.Tier.GAMING ? 0x00000000 : 0xFFD9443C);
        g.drawString(font, "x", x + width - 9, y + 2, 0xFFFFFFFF, false);
        g.pose().popPose();
        float s = scale * windowScale(w);
        w.view.renderWindow(g, originX + (int) (x * scale), originY + (int) ((y + TITLE) * scale), s,
                active ? mouseX : -10_000, active ? mouseY : -10_000, pc.tier == PcSpec.Tier.GAMING);
    }

    private int barStart() {
        // у Windows 11 значки по центру
        return pc.tier == PcSpec.Tier.GAMING ? (desktopWidth - 30 - windows.size() * 24) / 2 : 2;
    }

    private void taskbar(GuiGraphics g) {
        push(g);
        int y = DH - BAR, x = barStart();
        if (pc.tier == PcSpec.Tier.RETRO) {
            g.fillGradient(0, y, desktopWidth, DH, 0xD85E86B8, 0xF01C3A66);
            Ui.rounded(g, x + 1, y + 1, 20, 20, 10, 0xFF2E8BD8);
        } else {
            g.fill(0, y, desktopWidth, DH, pc.tier == PcSpec.Tier.MID ? 0xF0101010 : 0xE6202028);
            g.fill(x + 2, y + 3, x + 20, y + 19, pc.tier == PcSpec.Tier.MID ? 0x00000000 : 0x33FFFFFF);
        }
        g.drawString(font, "M", x + 8, y + 7, 0xFFFFFFFF, false);
        x += 30;
        for (Window w : windows) {
            g.fill(x, y + 2, x + 22, y + 20, w.minimized ? 0x22FFFFFF : 0x55FFFFFF);
            Gfx.icon(g, w.program.icon(), x + 3, y + 3, 16);
            x += 24;
        }
        String time = Ui.clock();
        g.drawString(font, time, desktopWidth - font.width(time) - 6, y + 7, 0xFFFFFFFF, false);
        String stats = "CPU " + pc.cpu() + "%  GPU " + pc.gpu() + "%" + (pc.load > 0 ? "  " + pc.fps + " FPS" : "");
        g.drawString(font, stats, desktopWidth - font.width(time) - font.width(stats) - 18, y + 7, 0xFFB8E0FF, false);
        g.pose().popPose();
    }

    private int menuWidth() { return 200; }

    private int menuX() { return pc.tier == PcSpec.Tier.GAMING ? (desktopWidth - menuWidth()) / 2 : 2; }

    private int menuHeight() { return 40 + (programs().size() + 1) / 2 * 18; }

    private void startMenu(GuiGraphics g) {
        push(g);
        int x = menuX(), y = DH - BAR - menuHeight() - 2, width = menuWidth();
        if (pc.tier == PcSpec.Tier.GAMING) Ui.rounded(g, x, y, width, menuHeight(), 10, 0xF4262630);
        else g.fill(x, y, x + width, y + menuHeight(), pc.tier == PcSpec.Tier.RETRO ? 0xF2E8F1FA : 0xF41F1F1F);
        int ink = pc.tier == PcSpec.Tier.RETRO ? 0xFF102040 : 0xFFFFFFFF;
        List<Program> list = programs();
        for (int i = 0; i < list.size(); i++) {
            int px = x + 6 + i % 2 * 96, py = y + 6 + i / 2 * 18;
            if (pc.tier == PcSpec.Tier.MID) g.fill(px, py, px + 92, py + 16, 0xFF0063B1);
            Gfx.icon(g, list.get(i).icon(), px + 1, py + 1, 14);
            g.drawString(font, Ui.fit(list.get(i).title(), 72), px + 19, py + 4, ink, false);
        }
        String[] power = {"Выключить", "Перезагрузка", "Встать"};
        for (int i = 0; i < 3; i++) g.drawString(font, power[i], x + 8 + i * 66, y + menuHeight() - 16, i == 0 ? 0xFFE8554E : ink, false);
        g.pose().popPose();
    }

    // ------------------------------------------------------------ ввод

    private void launch(Program p) {
        startMenu = false;
        for (Window w : windows) if (w.program == p) {
            w.minimized = false;
            focus(w);
            return;
        }
        if (windows.size() >= 6) windows.remove(0);
        int n = windows.size();
        windows.add(new Window(p, new PhoneScreen(pc, p.id()), 120 + n * 46, 6 + n * 6));
    }

    private void focus(Window w) {
        windows.remove(w);
        windows.add(w);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || booting() || shutdownAt != 0) return true;
        int x = (int) ((mouseX - originX) / scale), y = (int) ((mouseY - originY) / scale);
        if (startMenu) {
            int mx = menuX(), my = DH - BAR - menuHeight() - 2;
            if (x >= mx && x < mx + menuWidth() && y >= my && y < DH - BAR) {
                List<Program> list = programs();
                if (y >= my + menuHeight() - 20) {
                    int choice = (x - mx - 8) / 66;
                    if (choice == 2) { Net.send("pc_leave"); onClose(); }
                    else { restart = choice == 1; shutdownAt = System.currentTimeMillis(); startMenu = false; }
                } else {
                    int index = (y - my - 6) / 18 * 2 + (x - mx - 6) / 96;
                    if (index >= 0 && index < list.size()) launch(list.get(index));
                }
                return true;
            }
            startMenu = false;
        }
        if (y >= DH - BAR) {
            int start = barStart();
            if (x >= start && x < start + 24) startMenu = true;
            else {
                int index = (x - start - 30) / 24;
                if (x >= start + 30 && index < windows.size()) {
                    Window w = windows.get(index);
                    if (!w.minimized && w == windows.get(windows.size() - 1)) w.minimized = true;
                    else { w.minimized = false; focus(w); }
                }
            }
            return true;
        }
        for (int i = windows.size() - 1; i >= 0; i--) {
            Window w = windows.get(i);
            int wx = windowX(w), wy = windowY(w);
            if (w.minimized || x < wx || x >= wx + windowWidth(w) || y < wy || y >= wy + windowHeight(w)) continue;
            focus(w);
            if (y < wy + TITLE) {
                int right = wx + windowWidth(w);
                if (x >= right - 13) windows.remove(w);
                else if (x >= right - 26) w.maximized = !w.maximized;
                else if (x >= right - 39) w.minimized = true;
                else if (!w.maximized) { dragged = w; dragX = x - w.x; dragY = y - w.y; }
            } else {
                w.view.mouseClicked(mouseX, mouseY, button);
            }
            return true;
        }
        List<Program> list = programs();
        int column = (x - 8) / 52, row = (y - 8) / 46, index = column * 6 + row;
        if (x >= 8 && y >= 8 && row < 6 && index < list.size()) launch(list.get(index));
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragged != null) {
            dragged.x = Math.max(0, Math.min(desktopWidth - 40, (int) ((mouseX - originX) / scale) - dragX));
            dragged.y = Math.max(0, Math.min(DH - BAR - TITLE, (int) ((mouseY - originY) / scale) - dragY));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragged = null;
        return true;
    }

    private Window top() {
        return windows.isEmpty() || windows.get(windows.size() - 1).minimized ? null : windows.get(windows.size() - 1);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        Window w = top();
        if (w != null) w.view.mouseScrolled(mouseX, mouseY, delta);
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        Window w = top();
        return w != null && w.view.charTyped(c, modifiers);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        Window w = top();
        return w != null && w.view.keyPressed(key, scan, modifiers);
    }
}
