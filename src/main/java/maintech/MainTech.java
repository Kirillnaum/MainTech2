package maintech;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import maintech.core.PcSpec;
import maintech.net.Net;
import maintech.pc.PcRegistry;

@Mod(MainTech.ID)
public final class MainTech {
    public static final String ID = "maintech";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final List<RegistryObject<Item>> PHONES = new ArrayList<>();
    static {
        for (String color : new String[] {"titanium", "black", "blue", "orange"})
            PHONES.add(ITEMS.register("phone_" + color, PhoneItem::new));
    }

    public static final RegistryObject<SoundEvent> NOTIFY = sound("notify");
    public static final RegistryObject<SoundEvent> RING = sound("ring");
    public static final RegistryObject<SoundEvent> CLICK = sound("click");
    public static final RegistryObject<SoundEvent> LOCK = sound("lock");
    public static final RegistryObject<SoundEvent> UNLOCK = sound("unlock");

    public static final RegistryObject<SoundEvent> SHUTTER = sound("shutter");
    public static final List<RegistryObject<SoundEvent>> TRACKS = new ArrayList<>();
    public static final List<RegistryObject<SoundEvent>> BOOT = new ArrayList<>();
    static {
        for (int i = 0; i < maintech.core.Catalog.TRACKS.length; i++) TRACKS.add(sound("track" + i));
    }

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.maintech"))
                .icon(() -> new ItemStack(PHONES.get(0).get()))
                .displayItems((params, output) -> {
                    PHONES.forEach(p -> output.accept(p.get()));
                    PcRegistry.ALL.forEach(p -> output.accept(p.get()));
                })
                .build());
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    public MainTech() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        PcRegistry.register(bus);
        for (PcSpec.Tier tier : PcSpec.Tier.values()) BOOT.add(sound("boot_" + tier.id));
        SOUNDS.register(bus);
        Net.register();
        MinecraftForge.EVENT_BUS.register(new ServerCloud());
    }
}
