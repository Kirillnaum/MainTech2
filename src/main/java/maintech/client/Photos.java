package maintech.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Снимки камеры. Хранятся на компьютере игрока в папке игры maintech_photos. */
final class Photos {
    private Photos() {}

    static final int W = 312, H = 468;

    private static final Map<Path, ResourceLocation> textures = new HashMap<>();
    /** Прямоугольник видоискателя в долях экрана; null - съёмка не запрошена. */
    private static float[] request;
    private static int counter;
    private static List<Path> cache;
    static long flashAt;

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("maintech_photos")
                .resolve(Minecraft.getInstance().player.getUUID().toString());
    }

    static void shoot(float x, float y, float w, float h) {
        request = new float[] {x, y, w, h};
    }

    /** Вызывается, когда мир уже отрисован, а интерфейс ещё нет. */
    static void capture() {
        if (request == null) return;
        float[] r = request;
        request = null;
        try (NativeImage full = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int x = Math.max(0, (int) (r[0] * full.getWidth())), y = Math.max(0, (int) (r[1] * full.getHeight()));
            int w = Math.min(full.getWidth() - x, (int) (r[2] * full.getWidth()));
            int h = Math.min(full.getHeight() - y, (int) (r[3] * full.getHeight()));
            if (w <= 0 || h <= 0) return;
            try (NativeImage small = new NativeImage(W, H, false)) {
                full.resizeSubRectTo(x, y, w, h, small);
                Files.createDirectories(folder());
                small.writeToFile(folder().resolve(System.currentTimeMillis() + ".png"));
                flashAt = System.currentTimeMillis();
                cache = null;
            }
        } catch (IOException e) {
            ClientState.notice("photo", "Камера", "Не удалось сохранить снимок");
        }
    }

    /** Новые снимки первыми. */
    static List<Path> list() {
        if (cache == null) {
            try (var files = Files.list(folder())) {
                cache = files.filter(p -> p.toString().endsWith(".png")).sorted(Comparator.reverseOrder()).toList();
            } catch (IOException e) {
                cache = List.of();
            }
        }
        return cache;
    }

    static ResourceLocation texture(Path file) {
        return textures.computeIfAbsent(file, f -> {
            try (InputStream in = Files.newInputStream(f)) {
                return Minecraft.getInstance().getTextureManager()
                        .register("maintech_photo_" + counter++, new DynamicTexture(NativeImage.read(in)));
            } catch (IOException e) {
                return new ResourceLocation("textures/misc/unknown_pack.png");
            }
        });
    }

    static void delete(Path file) {
        release(textures.remove(file));
        cache = null;
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            ClientState.notice("photo", "Фото", "Не удалось удалить снимок");
        }
    }

    private static void release(ResourceLocation id) {
        if (id != null) Minecraft.getInstance().getTextureManager().release(id);
    }

    static void clear() {
        textures.values().forEach(Photos::release);
        textures.clear();
        cache = null;
    }
}
