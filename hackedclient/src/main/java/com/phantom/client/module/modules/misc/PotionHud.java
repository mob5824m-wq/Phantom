package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/** Toggle for the active potion effects HUD element. */
public final class PotionHud extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 346, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFFC79BFF, "HUD element accent colour");

    public PotionHud() {
        super("PotionHUD", "Shows active potion effects on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Potions", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Potions", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Potions", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Potions", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Potions", false, color.getValue()); }
}
