package maintech.pc;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import maintech.core.PcSpec;
import maintech.net.Net;

/** Сеансы за компьютерами. Все проверки - на сервере. */
public final class PcServer {
    private PcServer() {}

    private static final Map<UUID, BlockPos> sessions = new HashMap<>();

    /** Клик по столу: при необходимости сажает в ближайшее кресло своего поколения и открывает экран. */
    static void use(ServerPlayer player, BlockPos main) {
        Level level = player.level();
        BlockState state = level.getBlockState(main);
        if (!(state.getBlock() instanceof DeskBlock desk) || !(level.getBlockEntity(main) instanceof DeskEntity entity)) return;
        String missing = missing(desk.tier, entity.mask());
        if (!missing.isEmpty()) {
            DeskBlock.say(player, "Не хватает: " + missing);
            return;
        }
        if (!(player.getVehicle() instanceof SeatEntity) && !findChair(player, main, state, desk)) {
            DeskBlock.say(player, "Поставьте перед столом свободное кресло " + desk.tier.year + " года");
            return;
        }
        if (player.blockPosition().distSqr(main) > 16) {
            DeskBlock.say(player, "Вы сидите слишком далеко");
            return;
        }
        sessions.put(player.getUUID(), main);
        boolean cold = !state.getValue(DeskBlock.POWERED);
        if (cold) level.setBlock(main, state.setValue(DeskBlock.POWERED, true), 3);
        Net.openPc(player, desk.tier.ordinal(), entity.mask(), cold);
    }

    private static boolean findChair(ServerPlayer player, BlockPos main, BlockState state, DeskBlock desk) {
        Direction front = state.getValue(DeskBlock.FACING);
        for (int distance = 1; distance <= 2; distance++)
            for (int side : new int[] {0, -1, 1}) {
                BlockPos pos = main.relative(front, distance).relative(front.getClockWise(), side);
                BlockState chair = player.level().getBlockState(pos);
                if (chair.getBlock() instanceof ChairBlock c && c.tier == desk.tier && ChairBlock.sit(player, pos, chair)) return true;
            }
        return false;
    }

    /** Повторный клик по креслу сидя: открыть стол впереди. */
    static void useFromChair(ServerPlayer player, BlockPos chair, BlockState state) {
        Direction look = state.getValue(ChairBlock.FACING);
        for (int distance = 1; distance <= 2; distance++) {
            BlockPos pos = chair.relative(look, distance);
            BlockState s = player.level().getBlockState(pos);
            if (s.getBlock() instanceof DeskBlock desk) {
                use(player, desk.mainPos(pos, s));
                return;
            }
        }
    }

    private static String missing(PcSpec.Tier tier, int mask) {
        String[] names = {"корпус", "материнская плата", "процессор", "видеокарта", "память", "накопитель",
                "блок питания", "охлаждение", "монитор", "клавиатура", "мышь"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < names.length; i++)
            if ((tier.requiredMask() & ~mask & 1 << i) != 0) out.append(out.length() == 0 ? "" : ", ").append(names[i]);
        return out.toString();
    }

    /** Сидит ли игрок за исправным компьютером (тогда ему доступно MainCloud без телефона). */
    public static boolean active(ServerPlayer player) {
        BlockPos pos = sessions.get(player.getUUID());
        return pos != null && player.getVehicle() instanceof SeatEntity && player.blockPosition().distSqr(pos) <= 16
                && player.level().getBlockEntity(pos) instanceof DeskEntity desk
                && desk.getBlockState().getBlock() instanceof DeskBlock block && missing(block.tier, desk.mask()).isEmpty();
    }

    /** Команды из интерфейса компьютера: выключение и выход из-за стола. */
    public static void command(ServerPlayer player, String op) {
        BlockPos pos = sessions.get(player.getUUID());
        if (pos == null || !active(player)) return;
        BlockState state = player.level().getBlockState(pos);
        if (op.equals("pc_off")) player.level().setBlock(pos, state.setValue(DeskBlock.POWERED, false), 3);
        if (op.equals("pc_off") || op.equals("pc_leave")) {
            sessions.remove(player.getUUID());
            if (op.equals("pc_leave")) player.stopRiding();
        }
    }

    public static void forget(UUID player) { sessions.remove(player); }

    public static void clear() { sessions.clear(); }
}
