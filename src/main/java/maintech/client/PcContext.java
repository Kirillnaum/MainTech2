package maintech.client;

import maintech.core.PcSpec;

/** Сведения о компьютере, за которым сидит игрок. */
final class PcContext {
    final PcSpec.Tier tier;
    final int parts;
    /** Нагрузка запущенной игры (0 - игра не запущена), её FPS и число открытых окон. */
    int load, fps, windows;

    PcContext(PcSpec.Tier tier, int parts) {
        this.tier = tier;
        this.parts = parts;
    }

    boolean audible() {
        return (parts & (1 << PcSpec.SPEAKERS | 1 << PcSpec.HEADPHONES)) != 0;
    }

    private int jitter(int seed) {
        return (int) (Math.sin(System.currentTimeMillis() / 700.0 + seed) * 4);
    }

    int cpu() { return Math.max(1, Math.min(99, (8 + windows * 5 + load * 22) / (tier.ordinal() + 1) * 2 + jitter(1))); }

    int gpu() { return Math.max(1, Math.min(99, (load == 0 ? 6 : 30 + load * 20) / (tier.ordinal() + 1) * 2 + jitter(3))); }

    double ramUsed() {
        double base = new double[] {0.9, 2.4, 5.5}[tier.ordinal()];
        return Math.min(tier.ramGb, base + windows * 0.2 + load * 0.35);
    }
}
