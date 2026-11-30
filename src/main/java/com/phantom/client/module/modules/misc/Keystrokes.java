package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/** Toggle for the WASD keystrokes HUD element. */
public final class Keystrokes extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 218, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF73D0FF, "HUD element accent colour");

    public Keystrokes() {
        super("Keystrokes", "Shows keyboard input states on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Keystrokes", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Keystrokes", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Keystrokes", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Keystrokes", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Keystrokes", false, color.getValue()); }
}
