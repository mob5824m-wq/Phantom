package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.gui.hud.HudElement;
import com.phantom.client.gui.hud.HudManager;

/**
 * Bridges the HUD toggle modules to the drawable elements owned by
 * {@link HudManager}. The modules never draw anything themselves; they only
 * enable/disable and configure the corresponding element.
 */
final class HudModuleSupport {
    private HudModuleSupport() {}

    private static HudElement element(String name) {
        HudManager manager = PhantomClient.hud();
        return manager == null ? null : manager.getElement(name);
    }

    /** Called when a HUD toggle module changes state. */
    static void sync(String elementName, boolean enabled, int color) {
        HudElement element = element(elementName);
        if (element == null) return;
        element.setEnabled(enabled);
        if (enabled) element.setColor(color);
    }

    /** Applies a colour setting immediately, independent of module state. */
    static void color(String elementName, int color) {
        HudElement element = element(elementName);
        if (element != null) element.setColor(color);
    }

    /** Applies a position setting immediately (HUD editor layout wins on load). */
    static void position(String elementName, int x, int y) {
        HudElement element = element(elementName);
        if (element != null) element.setPosition(x, y);
    }
}
