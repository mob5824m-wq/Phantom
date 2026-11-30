package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.ParticleStatus;

/** Caps client render distance and particle density through verified options. */
public final class AntiCrash extends Module {
    private final BooleanSetting capParticles = bool("Cap Particles", true, "Force the minimal particle setting");
    private final BooleanSetting capRenderDistance = bool("Cap Render Distance", true, "Limit render distance");
    private final BooleanSetting forceFullBrightOff = bool("Sanitize Gamma", false, "Reset gamma to the default value");
    private final NumberSetting maxRenderDistance = wholeNumber("Max Render Distance", 4, 2, 32, "Maximum render distance in chunks");

    private ParticleStatus previousParticles;
    private int previousRenderDistance;
    private double previousGamma;
    private boolean saved;

    public AntiCrash() {
        super("Anti Crash", "Reduces client load to avoid crash-heavy scenes", Category.MISC);
    }

    @Override
    protected void onEnable() {
        if (Mc.mc() == null || saved) return;
        previousParticles = Mc.mc().options.particles().get();
        previousRenderDistance = Mc.mc().options.renderDistance().get();
        previousGamma = Mc.mc().options.gamma().get();
        saved = true;
        apply();
    }

    @Override
    protected void onDisable() {
        if (Mc.mc() == null || !saved) return;
        Mc.mc().options.particles().set(previousParticles);
        Mc.mc().options.renderDistance().set(previousRenderDistance);
        Mc.mc().options.gamma().set(previousGamma);
        saved = false;
    }

    @Override
    public void onTick() { apply(); }

    private void apply() {
        if (Mc.mc() == null) return;
        if (!saved) onEnable();
        if (capParticles.getValue()) Mc.mc().options.particles().set(ParticleStatus.MINIMAL);
        if (capRenderDistance.getValue()) {
            int value = Math.min(previousRenderDistance, Math.max(2, maxRenderDistance.getValue().intValue()));
            Mc.mc().options.renderDistance().set(value);
        }
        if (forceFullBrightOff.getValue()) Mc.mc().options.gamma().set(0.5);
    }
}
