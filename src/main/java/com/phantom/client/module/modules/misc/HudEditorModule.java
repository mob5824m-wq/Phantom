package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.gui.hud.HudEditorScreen;
import com.phantom.client.gui.hud.HudManager;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;

/**
 * Master toggle for the HUD editor. {@link HudManager#EDITING} is the single
 * source of truth; the editor screen itself renders all hints and outlines.
 */
public final class HudEditorModule extends Module {
    private final BooleanSetting autoOpen = bool("Auto Open", true, "Open the editor screen when this module is enabled in-game");

    public HudEditorModule() {
        super("HUD Editor", "Enables the HUD editor overlay", Category.MISC);
    }

    @Override
    protected void onEnable() {
        HudManager manager = PhantomClient.hud();
        if (manager == null || HudManager.EDITING) return;
        // Restoring a profile must not yank the player into the editor screen;
        // "Auto Open" applies when the user enables the module themselves.
        if (PhantomClient.config() != null && PhantomClient.config().isLoading()) return;
        if (autoOpen.getValue() && Mc.mc() != null && Mc.mc().level != null) {
            manager.toggleEditor();
        } else {
            HudManager.EDITING = true;
        }
    }

    @Override
    protected void onDisable() {
        HudManager manager = PhantomClient.hud();
        if (manager == null || !HudManager.EDITING) return;
        if (Mc.mc() != null && Mc.mc().screen instanceof HudEditorScreen) {
            manager.toggleEditor();
        } else {
            HudManager.EDITING = false;
        }
    }
}
