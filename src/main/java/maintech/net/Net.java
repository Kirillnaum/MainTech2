package maintech.net;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import maintech.MainTech;
import maintech.ServerCloud;
import maintech.client.ClientState;
import maintech.client.ComputerScreen;
import maintech.client.MusicPlayer;

/** MainNetwork: один пакет действий к серверу, два пакета к клиенту. */
public final class Net {
    private Net() {}

    private static final String VERSION = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MainTech.ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public record Action(String op, List<String> args) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(op, 32);
            buf.writeVarInt(args.size());
            for (String a : args) buf.writeUtf(a, 1024);
        }
        static Action decode(FriendlyByteBuf buf) {
            String op = buf.readUtf(32);
            int n = buf.readVarInt();
            if (n < 0 || n > 8) throw new IllegalArgumentException("too many args");
            List<String> args = new ArrayList<>();
            for (int i = 0; i < n; i++) args.add(buf.readUtf(1024));
            return new Action(op, args);
        }
        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer sender = context.get().getSender(); // личность берём из соединения
            if (sender != null) ServerCloud.action(sender, op, args);
        }
    }

    public record State(byte[] data) {
        void encode(FriendlyByteBuf buf) { buf.writeByteArray(data); }
        static State decode(FriendlyByteBuf buf) { return new State(buf.readByteArray()); }
        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.update(data));
        }
    }

    public record Notice(String type, String title, String body) {
        void encode(FriendlyByteBuf buf) { buf.writeUtf(type); buf.writeUtf(title); buf.writeUtf(body); }
        static Notice decode(FriendlyByteBuf buf) { return new Notice(buf.readUtf(), buf.readUtf(), buf.readUtf()); }
        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.notice(type, title, body));
        }
    }

    public record Music(int entity, int track, float volume, long serial) {
        void encode(FriendlyByteBuf buf) { buf.writeVarInt(entity); buf.writeVarInt(track); buf.writeFloat(volume); buf.writeLong(serial); }
        static Music decode(FriendlyByteBuf buf) { return new Music(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readLong()); }
        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> MusicPlayer.update(entity, track, volume, serial));
        }
    }

    /** Всем, кто видит игрока, и ему самому. */
    public static void music(ServerPlayer source, int track, float volume, long serial) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> source), new Music(source.getId(), track, volume, serial));
    }

    public static void musicTo(ServerPlayer viewer, int entity, int track, float volume, long serial) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Music(entity, track, volume, serial));
    }

    public record OpenPc(int tier, int parts, boolean cold) {
        void encode(FriendlyByteBuf buf) { buf.writeVarInt(tier); buf.writeVarInt(parts); buf.writeBoolean(cold); }
        static OpenPc decode(FriendlyByteBuf buf) { return new OpenPc(buf.readVarInt(), buf.readVarInt(), buf.readBoolean()); }
        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ComputerScreen.open(tier, parts, cold));
        }
    }

    public static void openPc(ServerPlayer to, int tier, int parts, boolean cold) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new OpenPc(tier, parts, cold));
    }

    public static void register() {
        CHANNEL.messageBuilder(Action.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Action::encode).decoder(Action::decode).consumerMainThread(Action::handle).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        CHANNEL.messageBuilder(Notice.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Notice::encode).decoder(Notice::decode).consumerMainThread(Notice::handle).add();
        CHANNEL.messageBuilder(Music.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Music::encode).decoder(Music::decode).consumerMainThread(Music::handle).add();
        CHANNEL.messageBuilder(OpenPc.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenPc::encode).decoder(OpenPc::decode).consumerMainThread(OpenPc::handle).add();
    }

    public static void send(String op, String... args) {
        CHANNEL.sendToServer(new Action(op, List.of(args)));
    }

    public static void state(ServerPlayer to, byte[] data) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new State(data));
    }

    public static void notify(ServerPlayer to, String type, String title, String body) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> to), new Notice(type, title, body));
    }
}
