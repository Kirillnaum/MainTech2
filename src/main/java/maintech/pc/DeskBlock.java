package maintech.pc;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import maintech.core.PcSpec;

/**
 * Компьютерный стол шириной 1-3 блока. Всё видимое рисует главный блок (середина),
 * остальные части служат только опорой и зоной клика.
 */
public final class DeskBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    public static final BooleanProperty CASE = BooleanProperty.create("tower"), MONITOR = BooleanProperty.create("monitor"),
            KEYBOARD = BooleanProperty.create("keyboard"), MOUSE = BooleanProperty.create("mouse"),
            SPEAKERS = BooleanProperty.create("speakers"), HEADPHONES = BooleanProperty.create("headphones"),
            POWERED = BooleanProperty.create("powered");

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 12, 16);

    public final PcSpec.Tier tier;

    public DeskBlock(PcSpec.Tier tier) {
        super(BlockBehaviour.Properties.of().strength(2f).noOcclusion().noLootTable()
                .lightLevel(s -> s.getValue(POWERED) ? (tier == PcSpec.Tier.GAMING ? 10 : 6) : 0));
        this.tier = tier;
        BlockState state = stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0);
        for (BooleanProperty p : new BooleanProperty[] {CASE, MONITOR, KEYBOARD, MOUSE, SPEAKERS, HEADPHONES, POWERED})
            state = state.setValue(p, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, CASE, MONITOR, KEYBOARD, MOUSE, SPEAKERS, HEADPHONES, POWERED);
    }

    private int main() { return tier.width / 2; }

    private BlockPos partPos(BlockPos main, Direction facing, int part) {
        return main.relative(facing.getClockWise(), part - main());
    }

    public BlockPos mainPos(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING).getClockWise(), main() - state.getValue(PART));
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        for (int i = 0; i < tier.width; i++)
            if (!context.getLevel().getBlockState(partPos(context.getClickedPos(), facing, i)).canBeReplaced(context))
                return null;
        return defaultBlockState().setValue(FACING, facing).setValue(PART, main());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        for (int i = 0; i < tier.width; i++)
            if (i != main()) level.setBlock(partPos(pos, state.getValue(FACING), i), state.setValue(PART, i), 3);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            BlockPos main = mainPos(pos, state);
            if (state.getValue(PART) == main() && !level.isClientSide) {
                popResource(level, pos, new ItemStack(this));
                if (level.getBlockEntity(pos) instanceof DeskEntity desk)
                    for (int part = 0; part < PcSpec.PARTS.length; part++)
                        if ((desk.mask() & 1 << part) != 0) popResource(level, pos, PcRegistry.part(tier, part));
            }
            super.onRemove(state, level, pos, newState, moving);
            for (int i = 0; i < tier.width; i++) {
                BlockPos other = partPos(main, state.getValue(FACING), i);
                if (!other.equals(pos) && level.getBlockState(other).is(this)) level.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == main() ? new DeskEntity(pos, state) : null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockPos main = mainPos(pos, state);
        if (!(level.getBlockEntity(main) instanceof DeskEntity desk) || !(player instanceof ServerPlayer user))
            return InteractionResult.CONSUME;
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof PartItem item) {
            if (item.tier != tier) say(player, "Эта деталь для компьютера " + item.tier.year + " года");
            else if ((desk.mask() & 1 << item.part) != 0) say(player, "Такая деталь уже установлена");
            else if (item.part > 0 && item.part < 8 && (desk.mask() & 1) == 0) say(player, "Сначала поставьте корпус");
            else {
                setParts(level, main, desk, desk.mask() | 1 << item.part);
                if (!player.getAbilities().instabuild) held.shrink(1);
                say(player, "Установлено: " + held.getHoverName().getString());
            }
        } else if (player.isShiftKeyDown() && held.isEmpty()) {
            if (level.getBlockState(main).getValue(POWERED)) say(player, "Сначала выключите компьютер");
            else for (int part = PcSpec.PARTS.length - 1; part >= 0; part--) {
                if ((desk.mask() & 1 << part) == 0) continue;
                if (part == 0 && (desk.mask() & 0b11111110) != 0) continue; // корпус снимается последним из внутренних
                setParts(level, main, desk, desk.mask() & ~(1 << part));
                if (!player.getInventory().add(PcRegistry.part(tier, part))) popResource(level, pos, PcRegistry.part(tier, part));
                break;
            }
        } else {
            PcServer.use(user, main);
        }
        return InteractionResult.CONSUME;
    }

    private void setParts(Level level, BlockPos main, DeskEntity desk, int mask) {
        desk.setMask(mask);
        BlockState s = level.getBlockState(main);
        level.setBlock(main, s.setValue(CASE, (mask & 1) != 0).setValue(MONITOR, (mask & 1 << 8) != 0)
                .setValue(KEYBOARD, (mask & 1 << 9) != 0).setValue(MOUSE, (mask & 1 << 10) != 0)
                .setValue(SPEAKERS, (mask & 1 << PcSpec.SPEAKERS) != 0)
                .setValue(HEADPHONES, (mask & 1 << PcSpec.HEADPHONES) != 0), 3);
    }

    static void say(Player player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
