package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

/**
 * Accessibility: reduce flashing effects. Disables lightning screen flashes, nausea/portal
 * screen effects, and darkness flickering; restores your originals when disabled.
 */
public final class ReducedFlashing extends Module {
    private boolean prevHideLightningFlash;
    private double prevScreenEffectScale;
    private double prevDarknessEffectScale;
    private boolean stored;

    public ReducedFlashing() { super("ReducedFlashing", "Reduce flashing screen effects for photosensitivity.", Category.MISC); }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        prevHideLightningFlash = Mc.mc().options.hideLightningFlash().get();
        prevScreenEffectScale = Mc.mc().options.screenEffectScale().get();
        prevDarknessEffectScale = Mc.mc().options.darknessEffectScale().get();
        stored = true;
        apply();
    }

    @Override
    public void onTick() { if (Mc.mc() != null && Mc.mc().options != null) apply(); }

    private void apply() {
        Mc.mc().options.hideLightningFlash().set(true);
        Mc.mc().options.screenEffectScale().set(0.0);
        Mc.mc().options.darknessEffectScale().set(0.0);
    }

    @Override
    protected void onDisable() {
        if (!stored || Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.hideLightningFlash().set(prevHideLightningFlash);
        Mc.mc().options.screenEffectScale().set(prevScreenEffectScale);
        Mc.mc().options.darknessEffectScale().set(prevDarknessEffectScale);
        stored = false;
    }
}
