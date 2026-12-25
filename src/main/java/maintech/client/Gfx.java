package maintech.client;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import maintech.MainTech;

/** Гладкие текстуры корпуса и значков. */
final class Gfx {
    private Gfx() {}

    private static final ResourceLocation FRAME = new ResourceLocation(MainTech.ID, "textures/gui/frame.png");

    static void image(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int texW, int texH) {
        RenderSystem.enableBlend();
        g.blit(texture, x, y, w, h, 0, 0, texW, texH, texW, texH);
        RenderSystem.disableBlend();
    }

    /** Корпус поверх содержимого экрана 160x320: его скруглённое окно обрезает углы. */
    static void frame(GuiGraphics g) {
        image(g, FRAME, -10, -8, 180, 336, 720, 1344);
    }

    static void icon(GuiGraphics g, String id, int x, int y, int size) {
        image(g, new ResourceLocation(MainTech.ID, "textures/gui/apps/" + id + ".png"), x, y, size, size, 96, 96);
    }
}
