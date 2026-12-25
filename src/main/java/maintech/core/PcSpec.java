package maintech.core;

/** Три поколения компьютеров: состав, скорость и производительность. */
public final class PcSpec {
    private PcSpec() {}

    public static final String[] PARTS = {"case", "motherboard", "cpu", "gpu", "ram", "storage", "psu", "cooler",
            "monitor", "keyboard", "mouse", "speakers", "headphones"};
    public static final int SPEAKERS = 11, HEADPHONES = 12;

    public enum Tier {
        RETRO("retro", 2009, "Windows 7", 1, 14_000, 8_000, 40, 60, 2),
        MID("mid", 2015, "Windows 10", 2, 7_000, 3_000, 150, 90, 8),
        GAMING("gaming", 2026, "Windows 11", 3, 2_500, 900, 720, 240, 64);

        public final String id, os;
        public final int year, width, bootMillis, installMillis, power, fpsCap, ramGb;

        Tier(String id, int year, String os, int width, int bootMillis, int installMillis, int power, int fpsCap, int ramGb) {
            this.id = id; this.year = year; this.os = os; this.width = width; this.bootMillis = bootMillis;
            this.installMillis = installMillis; this.power = power; this.fpsCap = fpsCap; this.ramGb = ramGb;
        }

        /** Наушники есть только в игровом комплекте. */
        public boolean has(int part) { return part != HEADPHONES || this == GAMING; }

        /** Без каких деталей компьютер не включится (колонки и наушники необязательны). */
        public int requiredMask() { return (1 << SPEAKERS) - 1; }

        public String[] specs() {
            return switch (this) {
                case RETRO -> new String[] {"Core 2 Duo E7500", "GeForce 9500 GT", "2 ГБ DDR2", "HDD 250 ГБ"};
                case MID -> new String[] {"Core i5-6500", "GeForce GTX 960", "8 ГБ DDR4", "SSD 240 ГБ"};
                case GAMING -> new String[] {"Core Ultra 9 285K", "NVIDIA RTX 5090", "64 ГБ DDR5", "SSD NVMe 4 ТБ"};
            };
        }
    }

    public record Game(String id, String title, String about, int minTier, int load) {}

    public static final Game[] GAMES = {
            new Game("chess", "Шахматы", "Партия против компьютера", 1, 1),
            new Game("puzzle", "Пятнашки", "Соберите числа по порядку", 1, 1),
            new Game("reaction", "Реакция", "Кликните, когда станет зелёным", 1, 1),
            new Game("arcade", "Арканоид", "Отбивайте мяч и ломайте блоки", 1, 2),
            new Game("racing", "Гонки", "Объезжайте встречные машины", 2, 3),
            new Game("neon", "Neon City", "Полёт по неоновому городу", 3, 5),
    };

    public static boolean runs(Tier tier, Game game) { return tier.ordinal() + 1 >= game.minTier(); }

    public static int fps(Tier tier, Game game) { return Math.min(tier.fpsCap, tier.power / game.load()); }
}
