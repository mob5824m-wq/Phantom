package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

/**
 * Accessibility: reduce camera motion. Disables view bobbing, damage shake/tilt, and FOV
 * changes; restores your originals when disabled. Personal accessibility only.
 */
public final class CameraMotion extends Module {
    private boolean prevBobView;
    private double prevDamageTilt;
    private double prevFovEffect;
    private boolean stored;

    public CameraMotion() { super("CameraMotion", "Disable camera bobbing, shake and FOV pumping.", Category.MISC); }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null || Mc.mc().options == null) return;
        prevBobView = Mc.mc().options.bobView().get();
        prevDamageTilt = Mc.mc().options.damageTiltStrength().get();
        prevFovEffect = Mc.mc().options.fovEffectScale().get();
        stored = true;
        apply();
    }

    @Override
    public void onTick() { if (Mc.mc() != null && Mc.mc().options != null) apply(); }

    private void apply() {
        Mc.mc().options.bobView().set(false);
        Mc.mc().options.damageTiltStrength().set(0.0);
        Mc.mc().options.fovEffectScale().set(0.0);
    }

    @Override
    protected void onDisable() {
        if (!stored || Mc.mc() == null || Mc.mc().options == null) return;
        Mc.mc().options.bobView().set(prevBobView);
        Mc.mc().options.damageTiltStrength().set(prevDamageTilt);
        Mc.mc().options.fovEffectScale().set(prevFovEffect);
        stored = false;
    }
}
