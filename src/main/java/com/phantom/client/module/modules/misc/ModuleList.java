package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/**
 * Toggle for the module list HUD element. The name matches {@code HudManager}'s
 * element lookup so the element is hidden while this module is disabled.
 */
public final class ModuleList extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 8, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF8A9CB8, "HUD element accent colour");

    public ModuleList() {
        super("ModuleList", "Shows the active module list on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("ModuleList", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("ModuleList", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("ModuleList", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("ModuleList", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("ModuleList", false, color.getValue()); }
}
