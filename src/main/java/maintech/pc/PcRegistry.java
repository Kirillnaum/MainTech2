package maintech.pc;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import maintech.MainTech;
import maintech.core.PcSpec;

public final class PcRegistry {
    private PcRegistry() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MainTech.ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MainTech.ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MainTech.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MainTech.ID);

    /** Все предметы компьютеров по порядку поколений - для вкладки творчества. */
    public static final List<RegistryObject<Item>> ALL = new ArrayList<>();
    private static final List<RegistryObject<Item>> PARTS = new ArrayList<>();
    private static final List<RegistryObject<Block>> DESKS = new ArrayList<>();

    static {
        for (PcSpec.Tier tier : PcSpec.Tier.values()) {
            RegistryObject<Block> desk = BLOCKS.register("desk_" + tier.id, () -> new DeskBlock(tier));
            RegistryObject<Block> chair = BLOCKS.register("chair_" + tier.id, () -> new ChairBlock(tier));
            DESKS.add(desk);
            ALL.add(ITEMS.register("desk_" + tier.id, () -> new BlockItem(desk.get(), new Item.Properties())));
            ALL.add(ITEMS.register("chair_" + tier.id, () -> new BlockItem(chair.get(), new Item.Properties())));
            for (int part = 0; part < PcSpec.PARTS.length; part++) {
                if (!tier.has(part)) {
                    PARTS.add(null);
                    continue;
                }
                int index = part;
                RegistryObject<Item> item = ITEMS.register("pc_" + tier.id + "_" + PcSpec.PARTS[part], () -> new PartItem(tier, index));
                PARTS.add(item);
                ALL.add(item);
            }
        }
    }

    public static final RegistryObject<EntityType<SeatEntity>> SEAT = ENTITIES.register("seat",
            () -> EntityType.Builder.<SeatEntity>of(SeatEntity::new, MobCategory.MISC)
                    .sized(0.01f, 0.01f).noSave().build("seat"));

    public static final RegistryObject<BlockEntityType<DeskEntity>> DESK_ENTITY = BLOCK_ENTITIES.register("desk",
            () -> BlockEntityType.Builder.of(DeskEntity::new, DESKS.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));

    public static ItemStack part(PcSpec.Tier tier, int part) {
        return new ItemStack(PARTS.get(tier.ordinal() * PcSpec.PARTS.length + part).get());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        BLOCK_ENTITIES.register(bus);
    }
}
