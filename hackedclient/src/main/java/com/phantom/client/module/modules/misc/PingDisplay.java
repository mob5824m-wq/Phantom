package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/** Toggle for the server latency HUD element. */
public final class PingDisplay extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 90, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFF8CE8FF, "HUD element accent colour");

    public PingDisplay() {
        super("Ping Display", "Shows your server latency on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("Ping", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("Ping", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("Ping", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("Ping", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("Ping", false, color.getValue()); }
}
