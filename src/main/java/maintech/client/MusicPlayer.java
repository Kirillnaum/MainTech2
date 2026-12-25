package maintech.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import maintech.MainTech;
import maintech.core.Catalog;

/** Музыка из телефонов: звук идёт от игрока и затихает с расстоянием. */
public final class MusicPlayer {
    private MusicPlayer() {}

    private static final class Source extends AbstractTickableSoundInstance {
        private final int entityId;
        final long serial;
        final int track;
        final long startedAt = System.currentTimeMillis();

        Source(int entityId, int track, float level, long serial) {
            super(MainTech.TRACKS.get(track).get(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.entityId = entityId;
            this.track = track;
            this.serial = serial;
            this.volume = level;
            follow();
        }

        void level(float value) { volume = value; }

        void end() { stop(); }

        public boolean canStartSilent() { return true; }

        private void follow() {
            Entity e = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(entityId);
            if (e != null) {
                x = e.getX();
                y = e.getY() + 1;
                z = e.getZ();
            }
        }

        @Override
        public void tick() { follow(); }
    }

    private static final Map<Integer, Source> playing = new HashMap<>();

    public static void update(int entityId, int track, float volume, long serial) {
        Source old = playing.get(entityId);
        if (old != null && old.serial == serial && track >= 0) {
            old.level(volume);
            return;
        }
        if (old != null) {
            old.end();
            Minecraft.getInstance().getSoundManager().stop(old);
            playing.remove(entityId);
        }
        if (track >= 0 && track < Catalog.TRACKS.length) {
            Source source = new Source(entityId, track, volume, serial);
            playing.put(entityId, source);
            Minecraft.getInstance().getSoundManager().play(source);
        }
    }

    /** @return номер мелодии своего телефона или -1. */
    static int mine() {
        var player = Minecraft.getInstance().player;
        Source s = player == null ? null : playing.get(player.getId());
        if (s == null || System.currentTimeMillis() - s.startedAt > Catalog.TRACK_SECONDS * 1000L) return -1;
        return s.track;
    }

    static void clear() {
        playing.values().forEach(Source::end);
        playing.clear();
    }
}
