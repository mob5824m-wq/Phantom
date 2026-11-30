package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/** Toggle for the session statistics HUD element (time and deaths). */
public final class SessionInfo extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 474, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFFB7E3FF, "HUD element accent colour");

    public SessionInfo() {
        super("SessionInfo", "Shows session play time and deaths on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Session", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Session", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Session", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Session", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Session", false, color.getValue()); }
}
