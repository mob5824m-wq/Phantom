package com.phantom.client.module.modules.movement;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps the predicted player close to the water surface. This is client-side
 * prediction only; a vanilla server still treats the player as swimming.
 */
public final class Jesus extends Module {
    private final NumberSetting buoyancy = number("Buoyancy", 0.08, 0.01, 0.25, 0.01,
            "Upward velocity applied per tick near the surface.");
    private final BooleanSetting allowJump = bool("Jump Out", true,
            "Allow jumping out of the water normally.");

    public Jesus() {
        super("Jesus", "Walks on the surface of water.", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame()) return;
        LocalPlayer player = Mc.player();
        if (!player.isInWater() || player.onGround() || player.isPassenger()) return;
        PlayerInput input = Mc.inputOf(player);
        if (allowJump.getValue() && input != null && input.jumping()) return;

        Vec3 motion = player.getDeltaMovement();
        double lift = buoyancy.getValue();
        double y = motion.y;
        if (y < lift) y = Math.min(lift, y + lift);
        if (player.isUnderWater()) y = Math.max(y, lift);
        player.setDeltaMovement(motion.x, y, motion.z);
        player.fallDistance = 0.0F;
    }
}
