package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.MovementInputUpdateEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;
import com.phantom.client.util.PlayerInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Cancels predicted movement when the block under the next position is unsupported. */
public final class SafeWalk extends Module {
    private static final double LOOKAHEAD = 0.85;

    public SafeWalk() {
        super("SafeWalk", "Prevents walking off edges.", Category.MOVEMENT);
        listen(MovementInputUpdateEvent.class, this::onMovementInput);
    }

    private void onMovementInput(MovementInputUpdateEvent event) {
        if (!Mc.inGame() || event.getEntity() != Mc.player()) return;
        LocalPlayer player = Mc.player();
        PlayerInput input = event.getInput();
        if (input == null) return;
        if (input.jumping() || player.onGround() == false) return;
        if (!input.hasForwardImpulse() && Math.abs(input.leftImpulse()) < 1.0E-5F) return;

        Vec3 forward = player.getForward();
        forward = new Vec3(forward.x, 0.0, forward.z);
        if (forward.lengthSqr() < 1.0E-6) return;
        forward = forward.normalize();
        Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
        double dx = forward.x * input.forwardImpulse() + right.x * input.leftImpulse();
        double dz = forward.z * input.forwardImpulse() + right.z * input.leftImpulse();

        BlockPos below = BlockPos.containing(
                player.getX() + dx * LOOKAHEAD,
                player.getY() - 0.5,
                player.getZ() + dz * LOOKAHEAD);
        BlockState state = Mc.level() == null ? null : Mc.level().getBlockState(below);
        if (state == null || state.getCollisionShape(Mc.level(), below).isEmpty()) {
            input.setForwardImpulse(0.0F);
            input.setLeftImpulse(0.0F);
        }
    }
}
