package maintech.client;

import java.util.*;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

import maintech.MainTech;
import maintech.core.Model;
import maintech.core.Snapshot;

/** Клиентская копия данных своего аккаунта. Только для отображения. */
public final class ClientState {
    private ClientState() {}

    public record Banner(String type, String title, String body, long time) {}

    @Nullable public static Snapshot data;
    public static final List<Banner> banners = new ArrayList<>();

    public static void update(byte[] bytes) {
        data = Snapshot.fromBytes(bytes);
    }

    public static void notice(String type, String title, String body) {
        boolean ring = type.equals("ring");
        if (!ring && !type.equals("timer") && setting("notify", 1) == 0) return;
        banners.add(0, new Banner(type, title, body, System.currentTimeMillis()));
        if (banners.size() > 20) banners.remove(banners.size() - 1);
        if (!ring) play(MainTech.NOTIFY.get());
    }

    public static void clear() {
        data = null;
        banners.clear();
        MusicPlayer.clear();
        Photos.clear();
    }

    public static int setting(String key, int fallback) {
        if (data == null) return fallback;
        try {
            return Integer.parseInt(data.me.setting(key, Integer.toString(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static void play(SoundEvent sound) {
        float volume = setting("volume", 70) / 100f;
        if (volume > 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1f, volume));
    }

    public static String name(UUID id) {
        if (data != null) for (Snapshot.Person p : data.people) if (p.id.equals(id)) return p.name;
        return "?";
    }

    public static int unread(@Nullable UUID from) {
        if (data == null) return 0;
        int count = 0;
        for (Model.Message m : data.messages)
            if (m.to.equals(data.me.id) && m.status != Model.Message.READ && (from == null || m.from.equals(from))) count++;
        return count;
    }
}
