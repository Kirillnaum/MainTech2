package maintech.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import maintech.MainTech;
import maintech.PhoneItem;
import maintech.net.Net;
import maintech.pc.PcRegistry;

@Mod.EventBusSubscriber(modid = MainTech.ID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    public static final KeyMapping OPEN = new KeyMapping("key.maintech.phone", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "key.categories.maintech");

    private static int ticks;
    static double distance;
    private static double lastX, lastZ;

    /** Первый заряженный телефон: в руках, затем в инвентаре. */
    static ItemStack phone() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return ItemStack.EMPTY;
        if (p.getMainHandItem().getItem() instanceof PhoneItem) return p.getMainHandItem();
        if (p.getOffhandItem().getItem() instanceof PhoneItem) return p.getOffhandItem();
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof PhoneItem) return s;
        return ItemStack.EMPTY;
    }

    public static void openPhone() {
        ItemStack stack = phone();
        if (stack.isEmpty() || PhoneItem.battery(stack) <= 0) return;
        Net.send("sync");
        Minecraft.getInstance().setScreen(new PhoneScreen());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
        while (OPEN.consumeClick()) openPhone();
        ticks++;
        SystemApps.tickTimer();
        LocalPlayer p = Minecraft.getInstance().player;
        double step = Math.hypot(p.getX() - lastX, p.getZ() - lastZ);
        if (step < 3) distance += step; // телепорты не считаем
        lastX = p.getX();
        lastZ = p.getZ();
        if (ClientState.data != null && ClientState.data.callState == 2 && ticks % 40 == 0 && (!phone().isEmpty() || Minecraft.getInstance().screen instanceof ComputerScreen))
            ClientState.play(MainTech.RING.get());
    }

    @SubscribeEvent
    public static void world(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) Photos.capture();
    }

    @SubscribeEvent
    public static void quit(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clear();
    }

    @Mod.EventBusSubscriber(modid = MainTech.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(PcRegistry.SEAT.get(), NoopRenderer::new);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("phone_hud", new PhoneHud());
        }
    }
}
