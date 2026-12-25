package maintech.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import maintech.PhoneItem;

/** Мини-телефон в правом нижнем углу и баннеры уведомлений при закрытом телефоне. */
final class PhoneHud implements IGuiOverlay {
    private long shownAt;

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || mc.screen instanceof PhoneScreen) return;
        boolean holding = p.getMainHandItem().getItem() instanceof PhoneItem || p.getOffhandItem().getItem() instanceof PhoneItem;
        long now = System.currentTimeMillis();
        if (!holding) shownAt = 0;
        else {
            if (shownAt == 0) shownAt = now;
            float t = Math.min(1f, (now - shownAt) / 250f);
            int x = width - 58, y = height - 96 + (int) ((1 - t) * (1 - t) * 100);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.3f, 0.3f, 1);
            Ui.wallpaper(g, 2, 2, 156, 316, ClientState.setting("wallpaper", 0));
            Ui.rounded(g, 58, 7, 44, 13, 6, 0xFF000000);
            Gfx.frame(g);
            g.pose().popPose();
            g.drawCenteredString(mc.font, Ui.clock(), x + 25, y + 20, 0xFFFFFFFF);
            int unread = ClientState.unread(null);
            if (unread > 0) g.drawCenteredString(mc.font, "\u2709 " + unread, x + 25, y + 40, 0xFFFFD60A);
            g.drawCenteredString(mc.font, "[" + ClientEvents.OPEN.getTranslatedKeyMessage().getString() + "]", x + 25, y + 74, 0xFFFFFFFF);
        }
        if (!ClientState.banners.isEmpty() && !ClientEvents.phone().isEmpty()) {
            ClientState.Banner b = ClientState.banners.get(0);
            long age = now - b.time();
            if (age < 4500) {
                int slide = age < 200 ? (int) ((200 - age) * 0.8) : 0;
                int x = width - 166 + slide;
                Ui.rounded(g, x, 8, 160, 30, 8, 0xEE2C2C2E);
                g.drawString(mc.font, Ui.fit(b.title(), 146), x + 7, 13, 0xFFFFFFFF, false);
                g.drawString(mc.font, Ui.fit(b.body(), 146), x + 7, 25, 0xFFAEAEB2, false);
            }
        }
    }
}
