package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.gui.clickgui.ClickGuiScreen;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;

/** Opens and closes the ClickGUI screen. */
public final class ClickGuiModule extends Module {
    private final BooleanSetting closeOnDisable = bool("Close On Disable", true, "Close the GUI when this module is disabled");

    public ClickGuiModule() {
        super("Click GUI", "Opens the Phantom ClickGUI", Category.MISC);
    }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null) return;
        // Restoring a profile must not pop the ClickGUI open over the game.
        if (PhantomClient.config() != null && PhantomClient.config().isLoading()) return;
        ClickGuiScreen screen = PhantomClient.clickGui();
        if (screen == null) return;
        Mc.mc().setScreen(screen);
    }

    @Override
    protected void onDisable() {
        if (closeOnDisable.getValue() && Mc.mc() != null && Mc.mc().screen instanceof ClickGuiScreen) {
            Mc.mc().setScreen(null);
        }
    }
}
