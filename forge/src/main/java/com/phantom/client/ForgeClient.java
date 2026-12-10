package com.phantom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.phantom.client.config.ConfigManager;
import com.phantom.client.event.events.*;
import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.util.Mc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

import static com.phantom.client.PhantomClient.*;

@Mod(PhantomClient.MOD_ID)
public final class ForgeClient {
    public ForgeClient(FMLJavaModLoadingContext context) {
        Minecraft mc = Minecraft.getInstance();
        initialize(new ConfigManager(mc != null && mc.gameDirectory != null ? mc.gameDirectory.toPath()
                : FMLPaths.GAMEDIR.get(), "phantom-forge"));
        EventBridge bridge = new EventBridge();
        MinecraftForge.EVENT_BUS.register(bridge);
        // AddGuiOverlayLayersEvent is a mod-bus event, so the bridge listens there too.
        context.getModEventBus().addListener(bridge::onAddGuiLayers);
    }

    public static final class EventBridge {
        private final ClientHooks hooks = new ClientHooks();

        @SubscribeEvent public void onFrame(RenderTickEvent.Pre event) { hooks.onFrame(event.getTimer()); }
        @SubscribeEvent public void onTick(ClientTickEvent.Pre event) { hooks.onClientTick(); }
        @SubscribeEvent public void onTickPost(ClientTickEvent.Post event) { hooks.onClientTickPost(); }

        /**
         * Forge removed RenderGuiEvent in 1.20.5 and only replaced it in 52.1.2, when the HUD became a
         * named {@link ForgeLayeredDraw}. Phantom's 2D hook is appended to the root layer stack, so it
         * is drawn once per frame on top of every vanilla layer, like NeoForge's RenderGuiEvent.Post.
         */
        public void onAddGuiLayers(AddGuiOverlayLayersEvent event) {
            event.getLayeredDraw().add(ResourceLocation.fromNamespaceAndPath(MOD_ID, "hud"),
                    (graphics, tracker) -> hooks.onRenderGui(graphics, tracker));
        }

        // Forge 52 marks getPoseStack() for removal but offers no other accessor for the model-view
        // matrix that Render3DEvent needs, so the deprecation is suppressed here on purpose.
        @SuppressWarnings("removal")
        @SubscribeEvent public void onLevel(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                // Forge supplies the model-view matrix instead of a PoseStack.
                PoseStack poses = new PoseStack();
                poses.last().pose().set(event.getPoseStack());
                hooks.onRenderLevel(new Render3DEvent(event.getLevelRenderer(), poses,
                        event.getPoseStack(), event.getProjectionMatrix(), Minecraft.getInstance().getTimer(),
                        event.getCamera(), event.getStage().toString()));
            }
        }
        @SubscribeEvent public void onKey(InputEvent.Key event) { hooks.onKey(event.getKey(), event.getAction()); }
        @SubscribeEvent public void onMouse(InputEvent.MouseButton.Post event) { hooks.onMouse(event.getButton(), event.getAction()); }
        @SubscribeEvent public void onScroll(InputEvent.MouseScrollingEvent event) {
            MouseScrollEvent scroll = new MouseScrollEvent(event.getDeltaY());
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
        @SubscribeEvent public void onMovement(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
            if (event.getEntity() instanceof LocalPlayer player) {
                EVENTS.post(new MovementInputUpdateEvent(player, Mc.inputOf(player)));
            }
        }
        @SubscribeEvent public void onLiving(RenderLivingEvent.Pre<?, ?> event) {
            LivingRenderEvent render = new LivingRenderEvent(event.getEntity());
            EVENTS.post(render);
            if (render.isCancelled()) event.setCanceled(true);
        }
        @SubscribeEvent public void onNameTag(RenderNameTagEvent event) {
            NameTagEvent name = new NameTagEvent(event.getEntity(), event.getOriginalContent());
            name.setContent(event.getContent());
            name.setVisibility(switch (event.getResult()) {
                case ALLOW -> NameTagEvent.Visibility.SHOW;
                case DENY -> NameTagEvent.Visibility.HIDE;
                case DEFAULT -> NameTagEvent.Visibility.DEFAULT;
            });
            EVENTS.post(name);
            event.setContent(name.getContent());
            event.setResult(switch (name.visibility()) {
                case SHOW -> Event.Result.ALLOW;
                case HIDE -> Event.Result.DENY;
                case DEFAULT -> Event.Result.DEFAULT;
            });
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
            event.setMessage(phantomChat(event.getMessage()));
        }
        @SubscribeEvent public void onSystemMessage(SystemMessageReceivedEvent event) {
            event.setMessage(phantomChat(event.getMessage()));
        }
        private static Component phantomChat(Component message) {
            ChatDisplayEvent chat = new ChatDisplayEvent(message);
            EVENTS.post(chat);
            return chat.getMessage();
        }
        @SubscribeEvent public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { hooks.onLogout(); }
    }
}
