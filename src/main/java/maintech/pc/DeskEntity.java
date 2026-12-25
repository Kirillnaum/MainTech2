package maintech.pc;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Хранит установленные детали; сохраняется вместе с миром. */
public final class DeskEntity extends BlockEntity {
    private int mask;

    public DeskEntity(BlockPos pos, BlockState state) {
        super(PcRegistry.DESK_ENTITY.get(), pos, state);
    }

    public int mask() { return mask; }

    public void setMask(int value) {
        mask = value;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("parts", mask);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        mask = tag.getInt("parts");
    }
}
