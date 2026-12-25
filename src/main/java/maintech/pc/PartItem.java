package maintech.pc;

import net.minecraft.world.item.Item;

import maintech.core.PcSpec;

/** Комплектующее конкретного поколения; устанавливается правой кнопкой на стол. */
public final class PartItem extends Item {
    public final PcSpec.Tier tier;
    public final int part;

    public PartItem(PcSpec.Tier tier, int part) {
        super(new Item.Properties().stacksTo(1));
        this.tier = tier;
        this.part = part;
    }
}
