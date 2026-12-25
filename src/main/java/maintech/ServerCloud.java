package maintech;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import maintech.core.Catalog;
import maintech.core.Cloud;
import maintech.core.CloudStorage;
import maintech.net.Net;
import maintech.pc.PcServer;

/** Связывает независимое ядро MainCloud с сервером Minecraft. */
public final class ServerCloud {
    private static Cloud cloud;
    private static CloudStorage storage;
    private static MinecraftServer server;
    private static ExecutorService disk;
    private static final Set<UUID> pending = new HashSet<>();
    private int ticks;

    public static void action(ServerPlayer player, String op, List<String> args) {
        if (cloud == null) return;
        if (op.startsWith("pc_")) {
            PcServer.command(player, op);
            return;
        }
        if (!canUse(player)) return;
        if (op.startsWith("music")) {
            music(player, op, args);
            return;
        }
        cloud.handle(player.getUUID(), op, args, System.currentTimeMillis());
    }

    private record Music(int track, float volume, long serial) {}

    /** Что сейчас играет: по одному треку на игрока. Не сохраняется. */
    private static final Map<UUID, Music> playing = new HashMap<>();
    private static long serial;

    private static void music(ServerPlayer player, String op, List<String> args) {
        try {
            long now = System.currentTimeMillis();
            Music old = playing.get(player.getUUID());
            if (op.equals("music_volume")) {
                if (old == null || old.volume == volume(args.get(0))) return;
                Music next = new Music(old.track, volume(args.get(0)), old.serial);
                playing.put(player.getUUID(), next);
                Net.music(player, next.track, next.volume, next.serial);
                return;
            }
            int track = Integer.parseInt(args.get(0));
            if (track < 0 || track >= Catalog.TRACKS.length) {
                stopMusic(player);
                return;
            }
            if (old != null && now - old.serial < 500) return; // защита от спама
            serial = Math.max(now, serial + 1); // серийный номер заодно хранит время запуска
            Music next = new Music(track, volume(args.get(1)), serial);
            playing.put(player.getUUID(), next);
            Net.music(player, next.track, next.volume, next.serial);
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            // неверный запрос клиента
        }
    }

    private static float volume(String percent) {
        return Math.max(0, Math.min(100, Integer.parseInt(percent))) / 100f;
    }

    private static void stopMusic(ServerPlayer player) {
        Music old = playing.remove(player.getUUID());
        if (old != null) Net.music(player, -1, 0, old.serial);
    }

    @SubscribeEvent
    public void track(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer other) {
            Music m = playing.get(other.getUUID());
            if (m != null) Net.musicTo(viewer, other.getId(), m.track, m.volume, m.serial);
        }
    }

    /** Заряженный телефон в инвентаре или сеанс за исправным компьютером. */
    private static boolean canUse(ServerPlayer player) {
        return hasPhone(player) || PcServer.active(player);
    }

    private static boolean hasPhone(ServerPlayer player) {
        for (List<ItemStack> list : List.of(player.getInventory().items, player.getInventory().offhand))
            for (ItemStack stack : list)
                if (stack.getItem() instanceof PhoneItem && PhoneItem.battery(stack) > 0) return true;
        return false;
    }

    @SubscribeEvent
    public void starting(ServerStartingEvent event) {
        server = event.getServer();
        storage = new CloudStorage(server.getWorldPath(LevelResource.ROOT).resolve("maintech"));
        cloud = storage.load();
        disk = Executors.newSingleThreadExecutor();
        cloud.setSink(new Cloud.Sink() {
            public void notify(UUID to, String type, String title, String body) {
                ServerPlayer p = server.getPlayerList().getPlayer(to);
                if (p != null && canUse(p)) Net.notify(p, type, title, body);
            }
            public void refresh(UUID player) {
                pending.add(player);
            }
            @Override
            public boolean hasDevice(UUID player) {
                ServerPlayer p = server.getPlayerList().getPlayer(player);
                return p != null && canUse(p);
            }
        });
    }

    @SubscribeEvent
    public void stopping(ServerStoppingEvent event) {
        if (cloud == null) return;
        disk.shutdown();
        try {
            if (!disk.awaitTermination(10, TimeUnit.SECONDS)) System.err.println("[MainTech] Фоновая запись не завершилась");
            storage.write(storage.encode(cloud));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            System.err.println("[MainTech] Ошибка сохранения: " + e);
        }
        cloud = null;
        server = null;
        pending.clear();
        playing.clear();
        PcServer.clear();
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (cloud != null && event.getEntity() instanceof ServerPlayer p) {
            cloud.join(p.getUUID(), p.getGameProfile().getName());
            pending.add(p.getUUID());
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) stopMusic(p);
        PcServer.forget(event.getEntity().getUUID());
        if (cloud != null) cloud.leave(event.getEntity().getUUID(), System.currentTimeMillis());
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || cloud == null) return;
        long now = System.currentTimeMillis();
        ticks++;
        if (ticks % 20 == 0) {
            cloud.tick(now);
            for (UUID id : new ArrayList<>(playing.keySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null) playing.remove(id);
                else if (!canUse(p) || now - playing.get(id).serial > Catalog.TRACK_SECONDS * 1000L) stopMusic(p);
            }
        }
        for (UUID id : pending) { // не более одного снимка на игрока за тик
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && cloud.account(id) != null) Net.state(p, cloud.snapshot(id, now).toBytes());
        }
        pending.clear();
        if (ticks % 600 == 0 && cloud.isDirty()) save();
    }

    private static void save() {
        try {
            byte[] data = storage.encode(cloud);
            cloud.clearDirty();
            CloudStorage target = storage;
            disk.execute(() -> {
                try {
                    target.write(data);
                } catch (IOException e) {
                    System.err.println("[MainTech] Ошибка сохранения: " + e);
                }
            });
        } catch (IOException e) {
            System.err.println("[MainTech] Ошибка сохранения: " + e);
        }
    }
}
