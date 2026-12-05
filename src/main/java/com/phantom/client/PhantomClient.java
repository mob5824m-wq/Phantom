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
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;


/** Phantom Client entry point. */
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

    private PhantomClient() {}

    public static void initialize(ConfigManager manager) {
        config = manager;
        hud = new HudManager();
        notifications = new NotificationManager();
        clickGui = new ClickGuiScreen();

        MODULES.registerModules();
        config.load();
        clickGuiKey = config.getClickGuiKey();
        hudEditorKey = config.getHudEditorKey();
        panicKey = config.getPanicKey();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { if (config != null) config.save(); }
            catch (Exception e) { LOGGER.warn("Could not save Phantom configuration on shutdown", e); }
        }, "phantom-config-save"));

        LOGGER.info("{} {} loaded with {} modules", NAME, VERSION, MODULES.getModules().size());
        notifications.push("Phantom Client", "Loaded " + MODULES.getModules().size() + " modules", Category.MISC.color());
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

    public static final class ClientHooks {
        private long lastFrameTime = System.nanoTime();

        public void onFrame(DeltaTracker tracker) {
            long now = System.nanoTime();
            float delta = Math.min(0.1F, (now - lastFrameTime) / 1_000_000_000.0F);
            lastFrameTime = now;
            MODULES.onFrame(delta);
            float partial = tracker != null ? tracker.getGameTimeDeltaPartialTick(true) : 0.0F;
            if (hud != null) hud.tick(delta, partial);
            if (notifications != null) notifications.tick(delta);
            if (clickGui != null) clickGui.tick(delta);
        }

        public void onClientTick() {
            EVENTS.post(new TickEvent(TickEvent.Phase.PRE));
            MODULES.onTick(new TickEvent(TickEvent.Phase.PRE));
        }

        public void onClientTickPost() {
            EVENTS.post(new TickEvent(TickEvent.Phase.POST));
            if (config != null) config.flushSoon();
        }

        public void onRenderGui(GuiGraphics graphics, DeltaTracker tracker) {
            Render2DEvent render = new Render2DEvent(graphics, tracker,
                    (int) (Minecraft.getInstance().mouseHandler.xpos() / Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale())),
                    (int) (Minecraft.getInstance().mouseHandler.ypos() / Math.max(1.0, Minecraft.getInstance().getWindow().getGuiScale())));
            EVENTS.post(render);
            MODULES.onRender2D(render);
            if (notifications != null) notifications.render(graphics);
            if (hud != null) hud.render(graphics, tracker);
        }

        public void onRenderLevel(Render3DEvent event) {
            EVENTS.post(event);
            MODULES.onRender3D(event, event.partialTick());
        }

        public void onKey(int key, int action) {
            if (action != GLFW.GLFW_PRESS) return;
            Minecraft mc = Minecraft.getInstance();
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
            // A screen (chat, inventory, ...) owns the keyboard: module keybinds must not
            // fire while the player is typing, and raw input events stay gameplay-only.
            if (mc.screen != null) return;
            EVENTS.post(new KeyInputEvent(key, action));
            MODULES.onKey(key);
        }

        public void onMouse(int button, int action) {
            // Only gameplay clicks count towards CPS; clicks inside GUIs do not.
            if (action == GLFW.GLFW_PRESS && hud != null && Minecraft.getInstance().screen == null) hud.registerClick(button);
        }

        public void onLogout() {
            MODULES.disableUnsafe();
            if (config != null) config.save();
        }
    }
}
