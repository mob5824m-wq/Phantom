package com.phantom.client;

import com.mojang.logging.LogUtils;
import com.phantom.client.config.ConfigManager;
import com.phantom.client.event.EventBus;
import com.phantom.client.event.events.*;
import com.phantom.client.gui.clickgui.ClickGuiScreen;
import com.phantom.client.gui.hud.HudManager;
import com.phantom.client.gui.notification.NotificationManager;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.ModuleManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** Phantom Client entry point. */
@Mod(PhantomClient.MOD_ID)
public final class PhantomClient {
    public static final String MOD_ID = "phantom";
    public static final String NAME = "Phantom Client";
    public static final String VERSION = "1.0.0";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final EventBus EVENTS = new EventBus();
    public static final ModuleManager MODULES = new ModuleManager();

    private static ConfigManager config;
    private static HudManager hud;
    private static ClickGuiScreen clickGui;
    private static NotificationManager notifications;

    /** GLFW codes; stored in client.json by ConfigManager. */
    public static int clickGuiKey = GLFW.GLFW_KEY_RIGHT_CONTROL;
    public static int hudEditorKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
    public static int panicKey = GLFW.GLFW_KEY_INSERT;

    public PhantomClient(IEventBus modBus) {
        // Mod construction can happen before Minecraft (and its window) exists.
        java.nio.file.Path gameDirectory = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gameDirectory != null) gameDirectory = mc.gameDirectory.toPath();
        config = new ConfigManager(gameDirectory);
        hud = new HudManager();
        notifications = new NotificationManager();
        clickGui = new ClickGuiScreen();

        MODULES.registerModules();
        config.load();
        clickGuiKey = config.getClickGuiKey();
        hudEditorKey = config.getHudEditorKey();
        panicKey = config.getPanicKey();

        modBus.addListener(FMLClientSetupEvent.class, this::clientSetup);
        NeoForge.EVENT_BUS.register(new EventBridge());

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { if (config != null) config.save(); }
            catch (Exception e) { LOGGER.warn("Could not save Phantom configuration on shutdown", e); }
        }, "phantom-config-save"));

        LOGGER.info("{} {} loaded with {} modules", NAME, VERSION, MODULES.getModules().size());
        notifications.push("Phantom Client", "Loaded " + MODULES.getModules().size() + " modules", Category.MISC.color());
    }

    private void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> LOGGER.info("Phantom client setup complete"));
    }

    public static ConfigManager config() { return config; }
    public static HudManager hud() { return hud; }
    public static ClickGuiScreen clickGui() { return clickGui; }
    public static NotificationManager notifications() { return notifications; }

    public static void onModuleStateChanged(Module module, boolean enabled) {
        // Profile loading toggles many modules; don't toast or save halfway through it.
        if (config != null && config.isLoading()) return;
        if (notifications != null) {
            notifications.push(module.getName(), enabled ? "Enabled" : "Disabled", module.getCategory().color());
        }
        if (config != null) config.saveSoon();
    }

    /** Forwards NeoForge client events into Phantom's own event bus. */
    public static final class EventBridge {
        private float lastFrameTime = System.nanoTime();

        @SubscribeEvent
        public void onFrame(RenderFrameEvent.Pre event) {
            long now = System.nanoTime();
            float delta = Math.min(0.1F, (now - lastFrameTime) / 1_000_000_000.0F);
            lastFrameTime = now;
            MODULES.onFrame(delta);
            DeltaTracker tracker = event.getPartialTick();
            float partial = tracker != null ? tracker.getGameTimeDeltaPartialTick(true) : 0.0F;
            if (hud != null) hud.tick(delta, partial);
            if (notifications != null) notifications.tick(delta);
            if (clickGui != null) clickGui.tick(delta);
        }

        @SubscribeEvent
        public void onClientTick(ClientTickEvent.Pre event) {
            EVENTS.post(new TickEvent(TickEvent.Phase.PRE));
            MODULES.onTick(new TickEvent(TickEvent.Phase.PRE));
        }

        @SubscribeEvent
        public void onClientTickPost(ClientTickEvent.Post event) {
            EVENTS.post(new TickEvent(TickEvent.Phase.POST));
            if (Minecraft.getInstance().level == null && config != null) config.saveSoon();
        }

        @SubscribeEvent
        public void onRenderGui(RenderGuiEvent.Post event) {
            GuiGraphics graphics = event.getGuiGraphics();
            Render2DEvent render = new Render2DEvent(graphics, event.getPartialTick(),
                    (int) (Minecraft.getInstance().mouseHandler.xpos() / Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale())),
                    (int) (Minecraft.getInstance().mouseHandler.ypos() / Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale())));
            EVENTS.post(render);
            MODULES.onRender2D(render);
            if (notifications != null) notifications.render(graphics);
            if (hud != null) hud.render(graphics, event.getPartialTick());
        }

        @SubscribeEvent
        public void onRenderLevel(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            EVENTS.post(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(), event.getModelViewMatrix(),
                    event.getProjectionMatrix(), event.getPartialTick(), event.getCamera(), event.getStage().toString()));
            MODULES.onRender3D(new Render3DEvent(event.getLevelRenderer(), event.getPoseStack(), event.getModelViewMatrix(),
                    event.getProjectionMatrix(), event.getPartialTick(), event.getCamera(), event.getStage().toString()),
                    event.getPartialTick().getGameTimeDeltaPartialTick(true));
        }

        @SubscribeEvent
        public void onKey(InputEvent.Key event) {
            if (event.getAction() != GLFW.GLFW_PRESS) return;
            Minecraft mc = Minecraft.getInstance();
            int key = event.getKey();
            if (key == panicKey) {
                MODULES.disableAll();
                if (notifications != null) notifications.push("Panic", "All modules disabled", Category.MISC.color());
                if (config != null) config.save();
                return;
            }
            if (key == clickGuiKey && clickGui != null) {
                if (mc.screen == clickGui) clickGui.onClose();
                else clickGui.open();
                return;
            }
            if (key == hudEditorKey && hud != null) { hud.toggleEditor(); return; }
            // The HUD editor owns the keyboard while open (same rule as the ClickGUI).
            if (hud != null && HudManager.EDITING) return;
            if (clickGui != null && clickGui.handleExternalKey(key)) return;
            EVENTS.post(event);
            MODULES.onKey(key);
        }

        @SubscribeEvent
        public void onMouse(InputEvent.MouseButton event) {
            if (event.getAction() == GLFW.GLFW_PRESS && hud != null) hud.registerClick(event.getButton());
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onScroll(InputEvent.MouseScrollingEvent event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onMovementInput(MovementInputUpdateEvent event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onRenderLivingPost(RenderLivingEvent.Post<?, ?> event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onNameTag(RenderNameTagEvent event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onBlockOverlay(RenderBlockScreenEffectEvent event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onChat(ClientChatReceivedEvent event) {
            EVENTS.post(event);
        }

        @SubscribeEvent
        public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            MODULES.disableUnsafe();
            if (config != null) config.save();
        }
    }
}
