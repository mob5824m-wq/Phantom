package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Climbs walls by holding the predicted vertical velocity while horizontally colliding. */
public final class Spider extends Module {
    private final NumberSetting climbSpeed = number("Climb Speed", 0.22, 0.05, 0.6, 0.01,
            "Upward velocity while touching a wall.");

    public Spider() {
        super("Spider", "Climbs walls when moving into them.", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (!player.horizontalCollision || player.isPassenger() || player.isInWater()) return;
        Vec3 motion = player.getDeltaMovement();
        double y = Math.max(motion.y, climbSpeed.getValue());
        player.setDeltaMovement(motion.x, y, motion.z);
        player.fallDistance = 0.0F;
    }
}
