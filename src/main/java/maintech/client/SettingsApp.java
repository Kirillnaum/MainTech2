package maintech.client;

import maintech.PhoneItem;
import maintech.net.Net;

import static maintech.client.PhoneScreen.*;

/** Настройки: крупный заголовок, карточка MainID, сгруппированные строки, переключатели. */
final class SettingsApp {
    private final PhoneScreen screen;
    private final Ui ui;

    SettingsApp(PhoneScreen screen) {
        this.screen = screen;
        this.ui = screen.ui;
    }

    static void toggle(Ui ui, String key, int fallback) {
        Net.send("setting", key, ClientState.setting(key, fallback) == 1 ? "0" : "1");
    }

    private void group(int y, int rows) {
        Ui.rounded(ui.g, 6, y, W - 12, rows * 22, 9, ui.card);
    }

    /** Строка группы. icon - цвет квадрата, value - текст справа, on - переключатель (или null). */
    private int row(int y, int color, String glyph, String name, String value, Boolean on, Runnable action) {
        int x = 12;
        if (color != 0) {
            Ui.rounded(ui.g, 11, y + 4, 14, 14, 4, color);
            ui.center(glyph, 18, y + 7, 0xFFFFFFFF);
            x = 30;
        }
        ui.label(name, x, y + 7, ui.text);
        if (on != null) {
            Ui.rounded(ui.g, 126, y + 4, 24, 14, 7, on ? 0xFF30D158 : 0x66888888);
            Ui.rounded(ui.g, on ? 137 : 127, y + 5, 12, 12, 6, 0xFFFFFFFF);
        } else if (action != null) {
            ui.label(">", 145, y + 7, ui.sub);
        }
        if (!value.isEmpty()) {
            String shown = Ui.fit(value, 62);
            ui.label(shown, (action != null ? 140 : 149) - Ui.font().width(shown), y + 7, ui.sub);
        }
        if (action != null) ui.click(6, y, W - 12, 22, action);
        return y + 22;
    }

    void render(String page) {
        String title = switch (page) {
            case "id" -> "MainID";
            case "wifi" -> "Wi-Fi";
            case "cell" -> "Сотовая связь";
            case "battery" -> "Аккумулятор";
            case "general" -> "Основные";
            case "sound" -> "Звуки";
            case "display" -> "Экран";
            case "wallpaper" -> "Обои";
            case "notify" -> "Уведомления";
            default -> "Настройки";
        };
        boolean root = page.isEmpty();
        if (!root) {
            ui.button(6, 22, 18, 14, "<", ui.card, () -> screen.open("settings", ""));
            ui.center(title, W / 2, 25, ui.text);
        }
        int y = ui.beginScroll(root ? 24 : 40, BOTTOM, screen.originX, screen.originY, screen.scale);
        boolean airplane = ClientState.setting("airplane", 0) == 1, wifi = ClientState.setting("wifi", 1) == 1;
        boolean cell = ClientState.setting("cell", 1) == 1, notify = ClientState.setting("notify", 1) == 1;
        int battery = PhoneItem.battery(ClientEvents.phone()), volume = ClientState.setting("volume", 70);
        String name = ClientState.data.me.name;
        switch (page) {
            case "" -> {
                ui.g.pose().pushPose();
                ui.g.pose().translate(10, y + 4, 0);
                ui.g.pose().scale(1.8f, 1.8f, 1);
                ui.label("Настройки", 0, 0, ui.text);
                ui.g.pose().popPose();
                y += 26;
                Ui.rounded(ui.g, 6, y, W - 12, 34, 10, ui.card);
                Ui.rounded(ui.g, 11, y + 4, 26, 26, 13, 0xFF6E7A99);
                ui.center(name.substring(0, 1).toUpperCase(), 24, y + 13, 0xFFFFFFFF);
                ui.label(Ui.fit(name, 98), 42, y + 8, ui.text);
                ui.label("MainID, MainCloud", 42, y + 20, ui.sub);
                ui.click(6, y, W - 12, 34, () -> screen.open("settings", "id"));
                y += 42;
                group(y, 4);
                y = row(y, 0xFFFF9500, "\u2708", "Авиарежим", "", airplane, () -> toggle(ui, "airplane", 0));
                y = row(y, 0xFF0A84FF, "\u25BD", "Wi-Fi", wifi && !airplane ? "MainNet" : "Выкл.", null, () -> screen.open("settings", "wifi"));
                y = row(y, 0xFF30D158, "\u2191", "Сотовая связь", "", null, () -> screen.open("settings", "cell"));
                y = row(y, 0xFF30D158, "\u25AE", "Аккумулятор", battery + "%", null, () -> screen.open("settings", "battery"));
                y += 8;
                group(y, 5);
                y = row(y, 0xFF8E8E93, "\u2699", "Основные", "", null, () -> screen.open("settings", "general"));
                y = row(y, 0xFFFF2D55, "\u266A", "Звуки", "", null, () -> screen.open("settings", "sound"));
                y = row(y, 0xFF0A84FF, "\u2600", "Экран", "", null, () -> screen.open("settings", "display"));
                y = row(y, 0xFF32ADE6, "\u25A3", "Обои", "", null, () -> screen.open("settings", "wallpaper"));
                y = row(y, 0xFFFF453A, "!", "Уведомления", "", null, () -> screen.open("settings", "notify"));
            }
            case "id" -> {
                group(y, 3);
                y = row(y, 0, "", "Имя", name, null, null);
                y = row(y, 0, "", "Контакты", Integer.toString(ClientState.data.me.contacts.size()), null, null);
                y = row(y, 0, "", "Подписки", Integer.toString(ClientState.data.me.subscriptions.size()), null, null);
                y += 8;
                group(y, 2);
                y = row(y, 0, "", "Мой профиль", "", null, () -> screen.open("channel", "u:" + ClientState.data.me.id));
                y = row(y, 0, "", "Выйти из MainID", "", null, () -> Net.send("logout"));
            }
            case "wifi" -> {
                group(y, wifi && !airplane ? 2 : 1);
                y = row(y, 0, "", "Wi-Fi", "", wifi, () -> toggle(ui, "wifi", 1));
                if (wifi && !airplane) y = row(y, 0, "", "\u2713 MainNet", "Подключено", null, null);
            }
            case "cell" -> {
                group(y, 1);
                y = row(y, 0, "", "Сотовые данные", "", cell, () -> toggle(ui, "cell", 1));
                y += 4;
                y += ui.paragraph("Без Wi-Fi и сотовой связи сообщения, звонки и публикации не работают.", 10, y, 140, ui.sub);
            }
            case "battery" -> {
                ui.center(battery + "%", W / 2, y + 6, ui.text);
                Ui.rounded(ui.g, 20, y + 20, 120, 16, 5, ui.card);
                Ui.rounded(ui.g, 20, y + 20, Math.max(6, 120 * battery / 100), 16, 5, battery <= 20 ? 0xFFFF453A : 0xFF30D158);
                y += 44;
                y += ui.paragraph("Зарядка: возьмите редстоун в другую руку и нажмите правую кнопку мыши (+25%). Разряд: 1% в минуту.", 10, y, 140, ui.sub);
            }
            case "general" -> {
                group(y, 4);
                y = row(y, 0, "", "Модель", "MainPhone", null, null);
                y = row(y, 0, "", "Версия ПО", "0.3.0", null, null);
                y = row(y, 0, "", "Снимки", Integer.toString(Photos.list().size()), null, null);
                y = row(y, 0, "", "Заметки", Integer.toString(ClientState.data.me.notes.size()), null, null);
                y += 8;
                group(y, 1);
                y = row(y, 0, "", "Сбросить настройки", "", null, () -> Net.send("reset_settings"));
            }
            case "sound" -> {
                group(y, 1);
                y = row(y, 0, "", "Громкость", volume + "%", null, null);
                ui.button(12, y + 6, 66, 18, "Тише", ui.card, () -> screen.volume(-10));
                ui.button(82, y + 6, 66, 18, "Громче", ui.card, () -> screen.volume(10));
                y += 30;
                y += ui.paragraph("Громкость меняют и боковые кнопки слева на корпусе.", 10, y, 140, ui.sub);
            }
            case "display" -> {
                boolean dark = ClientState.setting("dark", 0) == 1;
                group(y, 1);
                y = row(y, 0, "", "Тёмная тема", "", dark, () -> toggle(ui, "dark", 0));
                y += 10;
                ui.label("Яркость " + ClientState.setting("brightness", 100) + "%", 10, y, ui.sub);
                screen.slider(10, y + 14, 140, "brightness", 100, 20);
                y += 34;
            }
            case "wallpaper" -> {
                int current = ClientState.setting("wallpaper", 0);
                for (int i = 0; i < 4; i++) {
                    int index = i, x = 16 + i % 2 * 68, top = y + 4 + i / 2 * 106;
                    if (i == current) Ui.rounded(ui.g, x - 2, top - 2, 64, 102, 6, 0xFF0A84FF);
                    Ui.wallpaper(ui.g, x, top, 60, 98, i);
                    ui.click(x, top, 60, 98, () -> Net.send("setting", "wallpaper", Integer.toString(index)));
                }
                y += 216;
            }
            case "notify" -> {
                group(y, 1);
                y = row(y, 0, "", "Уведомления", "", notify, () -> toggle(ui, "notify", 1));
            }
            default -> {}
        }
        ui.endScroll(y + 6);
    }
}
