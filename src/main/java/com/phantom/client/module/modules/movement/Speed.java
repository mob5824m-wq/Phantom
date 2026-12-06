package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side speed aid. Impulses stay inside the vanilla [-1, 1] range and the
 * strafe mode is capped at vanilla sprint speed, so the prediction remains visually legal.
 */
public final class Speed extends Module {
    private final ModeSetting mode = mode("Mode", "Input", new String[]{"Input", "Strafe"},
            "Input scales key impulses; Strafe nudges predicted horizontal velocity.");
    private final NumberSetting multiplier = number("Multiplier", 1.3, 1.0, 2.0, 0.05,
            "Speed multiplier. Strafe mode is capped at vanilla sprint speed.");

    public Speed() {
        super("Speed", "Increases movement speed while staying within vanilla limits.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!"Input".equals(mode.getValue())) return;
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        PlayerInput input = event.getInput();
        if (input == null) return;
        float factor = multiplier.getValue().floatValue();
        input.setForwardImpulse(clamp(input.forwardImpulse() * factor));
        input.setLeftImpulse(clamp(input.leftImpulse() * factor));
    }

    private static float clamp(float value) {
        return Math.max(-1.0F, Math.min(1.0F, value));
    }

    @Override
    public void onTick() {
        if (!"Strafe".equals(mode.getValue()) || !Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (!player.onGround() || player.isInWater()) return;
        PlayerInput input = Mc.inputOf(player);
        if (input == null || (!input.hasForwardImpulse() && Math.abs(input.leftImpulse()) < 1.0E-5F)) return;
        Vec3 motion = player.getDeltaMovement();
        double horizontal = Math.hypot(motion.x, motion.z);
        if (horizontal < 1.0E-4) return;
        double cap = player.getSpeed() * 1.4F;
        double factor = Math.min(cap / horizontal, multiplier.getValue());
        if (factor > 1.0) player.setDeltaMovement(motion.x * factor, motion.y, motion.z * factor);
    }
}
