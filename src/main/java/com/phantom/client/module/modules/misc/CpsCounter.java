package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;

/**
 * Toggle for the CPS HUD element. Click tracking is performed centrally by
 * {@code HudManager}, so this module does not listen to raw input or draw.
 */
public final class CpsCounter extends Module {
    private final NumberSetting x = wholeNumber("X", 8, 0, 500, "HUD element X position");
    private final NumberSetting y = wholeNumber("Y", 124, 0, 500, "HUD element Y position");
    private final ColorSetting color = color("Color", 0xFFF2D17A, "HUD element accent colour");

    public CpsCounter() {
        super("CPS Counter", "Shows clicks per second on the HUD", Category.MISC);
        x.addListener(value -> HudModuleSupport.position("CPS", x.getValue().intValue(), y.getValue().intValue()));
        y.addListener(value -> HudModuleSupport.position("CPS", x.getValue().intValue(), y.getValue().intValue()));
        color.addListener(value -> HudModuleSupport.color("CPS", color.getValue()));
    }

    @Override
    protected void onEnable() { HudModuleSupport.sync("CPS", true, color.getValue()); }

    @Override
    protected void onDisable() { HudModuleSupport.sync("CPS", false, color.getValue()); }

    /** Exposes the per-button counters tracked centrally by {@code HudManager}. */
    public int getLeftCps() { return PhantomClient.hud() == null ? 0 : PhantomClient.hud().getLeftCps(); }
    public int getRightCps() { return PhantomClient.hud() == null ? 0 : PhantomClient.hud().getRightCps(); }
    public int getCps() { return getLeftCps() + getRightCps(); }
}
