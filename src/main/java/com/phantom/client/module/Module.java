package com.phantom.client.module;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.EventBus;
import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.event.events.TickEvent;
import com.phantom.client.module.settings.*;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Base class for every Phantom module. All event subscriptions are automatically
 * installed on enable and removed on disable, so modules are fully independent.
 */
public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final List<PendingSubscription> pending = new ArrayList<>();
    private final List<EventBus.Subscription> active = new ArrayList<>();
    private int keybind = GLFW.GLFW_KEY_UNKNOWN;
    private boolean enabled;
    private boolean visible = true;
    private boolean drawn = true;
    /** Runtime-only safety flag; deliberately not serialised into profiles. */
    private boolean unsafe;
    private float expandAnimation;
    private float hoverAnimation;

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    /* ------------------------------------------------------------------ */
    /* Lifecycle                                                           */
    /* ------------------------------------------------------------------ */

    /** Called when the module is enabled, after its listeners are installed. */
    protected void onEnable() {}
    /** Called when the module is disabled, before its listeners are removed. */
    protected void onDisable() {}

    /** Called once per client tick while enabled. */
    public void onTick() {}
    /** Called after the HUD is drawn while enabled. */
    public void onRender2D(Render2DEvent event) {}
    /** Called during world rendering while enabled. */
    public void onRender3D(Render3DEvent event, float partialTick) {}
    /** Called once per frame while enabled, before HUD rendering. */
    public void onFrame(float delta) {}

    public final void setEnabled(boolean value) {
        if (enabled == value) return;
        if (value) {
            for (PendingSubscription subscription : pending) {
                active.add(PhantomClient.EVENTS.subscribeRaw(subscription.type, subscription.listener, subscription.priority));
            }
            enabled = true;
            try { onEnable(); } catch (Exception e) {
                PhantomClient.LOGGER.error("Failed to enable {}", name, e);
            }
        } else {
            try { onDisable(); } catch (Exception e) {
                PhantomClient.LOGGER.error("Failed to disable {}", name, e);
            }
            for (EventBus.Subscription subscription : active) PhantomClient.EVENTS.unsubscribe(subscription);
            active.clear();
            enabled = false;
        }
        PhantomClient.onModuleStateChanged(this, value);
    }

    public final void toggle() { setEnabled(!enabled); }

    /* ------------------------------------------------------------------ */
    /* Event registration                                                  */
    /* ------------------------------------------------------------------ */

    protected final <T> void listen(Class<T> type, Consumer<T> listener) {
        pending.add(new PendingSubscription(type, listener, 0));
    }

    protected final <T> void listen(Class<T> type, Consumer<T> listener, int priority) {
        pending.add(new PendingSubscription(type, listener, priority));
    }

    protected final void onTickEvent(Consumer<TickEvent> listener) { listen(TickEvent.class, listener); }
    protected final void onRender2DEvent(Consumer<Render2DEvent> listener) { listen(Render2DEvent.class, listener); }
    protected final void onRender3DEvent(Consumer<Render3DEvent> listener) { listen(Render3DEvent.class, listener); }

    /* ------------------------------------------------------------------ */
    /* Settings helpers                                                    */
    /* ------------------------------------------------------------------ */

    protected final <T extends Setting<?>> T register(T setting) {
        if (setting != null) settings.add(setting);
        return setting;
    }

    /** Reset every setting of this module back to the value it was created with. */
    public void resetToDefaults() {
        for (Setting<?> setting : settings) setting.reset();
    }

    protected final BooleanSetting bool(String name, boolean value, String description) {
        return register(new BooleanSetting(name, value, description));
    }

    protected final NumberSetting number(String name, double value, double min, double max, double step, String description) {
        return register(new NumberSetting(name, value, min, max, step, description));
    }

    protected final NumberSetting wholeNumber(String name, int value, int min, int max, String description) {
        return register(new NumberSetting(name, value, min, max, 1, true, description));
    }

    protected final ModeSetting mode(String name, String value, String[] modes, String description) {
        return register(new ModeSetting(name, value, modes, description));
    }

    protected final ColorSetting color(String name, int argb, String description) {
        return register(new ColorSetting(name, argb, description));
    }

    protected final KeybindSetting keybindSetting(String name, int key, String description) {
        return register(new KeybindSetting(name, key, description));
    }

    protected final StringSetting string(String name, String value, String description) {
        return register(new StringSetting(name, value, description));
    }

    public Setting<?> getSetting(String name) {
        for (Setting<?> setting : settings) {
            if (setting.getName().equalsIgnoreCase(name)) return setting;
        }
        return null;
    }

    /** Drops a setting registered by a superclass; used by specialised subclasses. */
    protected final void removeSetting(String name) {
        settings.removeIf(setting -> setting.getName().equalsIgnoreCase(name));
    }

    /* ------------------------------------------------------------------ */
    /* State                                                               */
    /* ------------------------------------------------------------------ */

    public String getName() { return name; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public List<Setting<?>> getSettings() { return Collections.unmodifiableList(settings); }
    public int getKeybind() { return keybind; }
    public void setKeybind(int keybind) { this.keybind = Math.max(-1, keybind); }
    public boolean isEnabled() { return enabled; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }
    public boolean isDrawn() { return drawn; }
    public void setDrawn(boolean drawn) { this.drawn = drawn; }
    public boolean isUnsafe() { return unsafe; }
    public void setUnsafe(boolean unsafe) { this.unsafe = unsafe; }
    public float getExpandAnimation() { return expandAnimation; }
    public void setExpandAnimation(float value) { this.expandAnimation = value; }
    public float getHoverAnimation() { return hoverAnimation; }
    public void setHoverAnimation(float value) { this.hoverAnimation = value; }

    @Override
    public String toString() { return name; }

    private record PendingSubscription(Class<?> type, Consumer<?> listener, int priority) {}
}
