package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/**
 * Toggle for the coordinates HUD element. Drawing is owned by
 * {@code HudElements.Coordinates}; this module only switches it on and off and
 * forwards its colour/position settings.
 */
public final class Coordinates extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 160, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF8B5CF6, "HUD element accent colour");

    public Coordinates() {
        super("Coordinates", "Shows your current XYZ position on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Coordinates", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Coordinates", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Coordinates", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Coordinates", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Coordinates", false, color.getValue()); }
}
