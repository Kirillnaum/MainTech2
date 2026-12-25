package maintech.core;

import java.util.*;

/** Встроенные приложения и видеотека. Новые ролики добавляются строкой video(...). */
public final class Catalog {
    private Catalog() {}

    public static final String[] CATEGORIES = {"Машины", "Стройка", "Космос", "Природа", "Кулинария", "Игры"};

    /** Приложения, которые нельзя удалить. */
    public static final List<String> SYSTEM_APPS = List.of("phone", "browser", "messages", "music",
            "calendar", "photos", "camera", "weather", "maps", "notes", "reminders", "clock",
            "news", "health", "wallet", "calc", "market", "settings");
    /** Приложения из MainMarket. */
    public static final List<String> MARKET_APPS = List.of("tube", "tiktok", "social", "snake");
    public static final List<String> DEFAULT_APPS = List.of("tube", "tiktok", "social");

    /** Мелодии плеера: название и длительность в секундах. */
    public static final String[] TRACKS = {"Рассвет над биомом", "Вагонетка", "Ночь в Крае", "Вишнёвый сад", "Редстоун-ритм"};
    public static final int TRACK_SECONDS = 32;

    public static final Map<String, Model.Video> VIDEOS = new LinkedHashMap<>();

    static {
        video("MotorTV", "Ночной дрифт по Незеру", "Разгон|Первый поворот|Боком по мосту|Финиш!", 0, false);
        video("MotorTV", "Тест: вагонетка против свиньи", "Старт|Свинья впереди|Рельсы решают|Победа вагонетки", 0, false);
        video("Гараж Стива", "Собираем болид из железа", "Чертёж|Кузов|Колёса|Первый заезд", 0, false);
        video("MotorTV", "Дрифт за 10 секунд", "Газ!|Занос!|Чисто!", 0, true);
        video("BlockHouse", "Уютный дом за 5 минут", "Фундамент|Стены|Крыша|Свет и декор", 1, false);
        video("BlockHouse", "Небоскрёб из кварца", "Каркас|Этажи|Стекло|Шпиль", 1, false);
        video("BlockHouse", "Лайфхак с лестницей", "Ставим плиты|Добавляем люки|Готово", 1, true);
        video("AstroEnd", "Путешествие в Край", "Ищем крепость|Портал|Дракон|Города Края", 2, false);
        video("AstroEnd", "Почему светят звёзды", "Газ и пыль|Сжатие|Синтез|Свет", 2, false);
        video("AstroEnd", "Запуск фейерверка на орбиту", "3... 2... 1|Пуск!|Вот это высота", 2, true);
        video("Лесник", "Тайны вишнёвой рощи", "Рассвет|Пчёлы|Лепестки|Закат", 3, false);
        video("Лесник", "Лиса украла мой ужин", "Где еда?|Вот она|Убежала", 3, true);
        video("Шеф Алекс", "Торт без духовки?", "Молоко|Сахар и яйцо|Пшеница|Торт!", 4, false);
        video("Шеф Алекс", "Идеальная золотая морковь", "Морковь|Золото|Ням", 4, true);
        video("ProPlayer", "Паркур: уровень невозможный", "Прыжок 1|Прыжок 20|Почти...|Прошёл!", 5, false);
        video("ProPlayer", "Клатч с ведром воды", "Высоко|Ведро|Спасён", 5, true);
    }

    private static void video(String channel, String title, String frames, int category, boolean shortForm) {
        String id = "b" + (VIDEOS.size() + 1);
        VIDEOS.put(id, new Model.Video(id, Model.NOBODY, channel, title, frames, category, shortForm, 0));
    }
}
