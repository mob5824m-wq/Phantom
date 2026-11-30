package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/**
 * Toggle for the armour HUD element. The exact name matches the element lookup
 * in {@code HudManager}, so disabling this module hides the element.
 */
public final class ArmorHud extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 298, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF8FE0A0, "HUD element accent colour");

    public ArmorHud() {
        super("ArmorHUD", "Shows armour durability on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Armor", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Armor", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Armor", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Armor", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Armor", false, color.getValue()); }
}
