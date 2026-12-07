package com.phantom.client;

import com.phantom.client.config.ConfigManager;
import com.phantom.client.event.events.*;
import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

import static com.phantom.client.PhantomClient.*;

@Mod(PhantomClient.MOD_ID)
public final class NeoForgeClient {
    public NeoForgeClient() {
        Minecraft mc = Minecraft.getInstance();
        initialize(new ConfigManager(mc != null && mc.gameDirectory != null ? mc.gameDirectory.toPath()
                : net.neoforged.fml.loading.FMLPaths.GAMEDIR.get()));
        NeoForge.EVENT_BUS.register(new EventBridge());
        // The render-event shapes vary per NeoForge line; NeoRenderEvents has one era per build.
        NeoForge.EVENT_BUS.register(new NeoRenderEvents());
    }

    public static final class EventBridge {
        private final ClientHooks hooks = new ClientHooks();

        @SubscribeEvent public void onFrame(RenderFrameEvent.Pre event) { hooks.onFrame(event.getPartialTick()); }
        @SubscribeEvent public void onTick(ClientTickEvent.Pre event) { hooks.onClientTick(); }
        @SubscribeEvent public void onTickPost(ClientTickEvent.Post event) { hooks.onClientTickPost(); }
        @SubscribeEvent public void onGui(RenderGuiEvent.Post event) { hooks.onRenderGui(event.getGuiGraphics(), event.getPartialTick()); }
        @SubscribeEvent public void onKey(InputEvent.Key event) { hooks.onKey(event.getKey(), event.getAction()); }
        // InputEvent.MouseButton is abstract in NeoForge; the bus refuses to register for it.
        @SubscribeEvent public void onMouse(InputEvent.MouseButton.Pre event) { hooks.onMouse(event.getButton(), event.getAction()); }
        @SubscribeEvent public void onScroll(InputEvent.MouseScrollingEvent event) {
            MouseScrollEvent scroll = new MouseScrollEvent(event.getScrollDeltaY());
            EVENTS.post(scroll);
            if (scroll.isCancelled()) event.setCanceled(true);
        }
        @SubscribeEvent public void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
            if (!event.isAttack() && !event.isUseItem()) return;
            InteractionInputEvent input = new InteractionInputEvent(event.isAttack());
            EVENTS.post(input);
            if (input.isCancelled()) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
        @SubscribeEvent public void onMovement(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
            if (event.getEntity() instanceof LocalPlayer player) {
                EVENTS.post(new MovementInputUpdateEvent(player, Mc.inputOf(player)));
            }
        }
        @SubscribeEvent public void onOverlay(RenderBlockScreenEffectEvent event) {
            ScreenOverlayEvent overlay = new ScreenOverlayEvent(switch (event.getOverlayType()) {
                case BLOCK -> ScreenOverlayEvent.OverlayType.BLOCK;
                case FIRE -> ScreenOverlayEvent.OverlayType.FIRE;
                case WATER -> ScreenOverlayEvent.OverlayType.WATER;
            });
            EVENTS.post(overlay);
            if (overlay.isCancelled()) event.setCanceled(true);
        }
        @SubscribeEvent public void onChat(ClientChatReceivedEvent event) {
            ChatDisplayEvent chat = new ChatDisplayEvent(event.getMessage());
            EVENTS.post(chat);
            event.setMessage(chat.getMessage());
        }
        @SubscribeEvent public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { hooks.onLogout(); }
    }
}
