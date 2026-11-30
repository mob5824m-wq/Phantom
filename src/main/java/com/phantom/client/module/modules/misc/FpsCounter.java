package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/** Toggle for the FPS HUD element; the element itself renders the value. */
public final class FpsCounter extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 56, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF8CE8FF, "HUD element accent colour");

    public FpsCounter() {
        super("FPS Counter", "Shows the current frame rate on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("FPS", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("FPS", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("FPS", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("FPS", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("FPS", false, color.getValue()); }
}
