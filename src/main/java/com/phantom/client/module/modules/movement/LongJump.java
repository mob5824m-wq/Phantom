package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Charges while grounded and converts the charge into a horizontal jump boost. */
public final class LongJump extends Module {
    private final NumberSetting maxCharge = wholeNumber("Max Charge", 20, 1, 60,
            "Ticks of ground contact needed for a full charge.");
    private final NumberSetting boost = number("Boost", 1.8, 1.0, 3.0, 0.1,
            "Horizontal velocity multiplier on release.");

    private int charge;
    private boolean lastJump;

    public LongJump() {
        super("LongJump", "Charges a boosted jump while standing still.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        PlayerInput input = event.getInput();
        boolean jumping = input != null && input.jumping();
        if (jumping && !lastJump && charge > 0 && player.onGround()) {
            float chargeRatio = Math.min(1.0F, charge / maxCharge.getValue().floatValue());
            double factor = 1.0 + (boost.getValue() - 1.0) * chargeRatio;
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x * factor, motion.y, motion.z * factor);
            charge = 0;
        }
        lastJump = jumping;
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (player.onGround() && !player.isInWater()) {
            charge = Math.min(maxCharge.getValue().intValue(), charge + 1);
        } else if (!player.onGround()) {
            charge = 0;
        }
    }

    @Override
    protected void onDisable() {
        charge = 0;
        lastJump = false;
    }
}
