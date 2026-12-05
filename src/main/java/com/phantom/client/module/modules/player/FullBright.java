package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Maximises gamma, with a client-only night-vision fallback. */
public final class FullBright extends Module {
    private final ModeSetting mode = mode("Mode", "Gamma", new String[]{"Gamma", "Night Vision"},
            "Gamma changes the option; Night Vision is a visual-only fallback.");
    private final BooleanSetting reapply = bool("Reapply", true,
            "Re-apply the selected method in case the game resets it.");

    private double originalGamma;
    private boolean gammaStored;
    /** True only when Phantom added the night-vision effect itself. */
    private boolean nightVisionOurs;

    public FullBright() {
        super("FullBright", "Brightens the world in dark areas.", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        originalGamma = Mc.mc().options.gamma().get();
        gammaStored = true;
        apply();
    }

    @Override
    public void onTick() {
        if (reapply.getValue()) apply();
    }

    private void apply() {
        if ("Night Vision".equals(mode.getValue())) {
            if (!Mc.inGame()) return;
            LocalPlayer player = Mc.player();
            if (!player.hasEffect(MobEffects.NIGHT_VISION)) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 60 * 60, 0, true, false));
                nightVisionOurs = true;
            }
            return;
        }
        if (Mc.mc().options.gamma().get() < 1.0) Mc.mc().options.gamma().set(1.0);
    }

    @Override
    protected void onDisable() {
        if (gammaStored) {
            Mc.mc().options.gamma().set(originalGamma);
            gammaStored = false;
        }
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        // Only remove the effect if Phantom granted it; beacon/conduit night vision
        // must survive toggling the module.
        if (nightVisionOurs && player.hasEffect(MobEffects.NIGHT_VISION)) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
        nightVisionOurs = false;
    }
}
