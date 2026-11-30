package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;

/** Holds sneak automatically when the block in front of the player has no support. */
public final class Eagle extends Module {
    private final BooleanSetting onlyWhenMoving = bool("Only When Moving", true, "Only activate while walking forward");
    private final BooleanSetting diagonalEdges = bool("Check Corners", true, "Also check the diagonal forward corner");
    private final NumberSetting edgeDistance = number("Look Ahead", 1.0, 0.2, 3.0, 0.1, "How far ahead to test for an edge");

    private boolean sneaking;

    public Eagle() {
        super("Eagle", "Holds shift near edges to prevent falling", Category.WORLD);
    }

    @Override
    protected void onDisable() { release(); }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null) { release(); return; }
        if (player.input == null) { release(); return; }
        boolean moving = Math.abs(player.input.forwardImpulse) > 0.05F
                || Math.abs(player.input.leftImpulse) > 0.05F;
        boolean shouldSneak = (!onlyWhenMoving.getValue() || moving) && isNearEdge(player);
        if (shouldSneak == sneaking) return;
        sneaking = shouldSneak;
        if (sneaking) {
            player.input.shiftKeyDown = true;
            player.setShiftKeyDown(true);
            Mc.send(new ServerboundPlayerInputPacket(player.input.leftImpulse, player.input.forwardImpulse,
                    player.input.jumping, true));
        } else {
            release();
        }
    }

    private boolean isNearEdge(LocalPlayer player) {
        net.minecraft.world.phys.Vec3 look = player.getViewVector(1.0F);
        int dx = Math.abs(look.x) >= 0.5F ? Integer.signum((int) Math.round(look.x)) : 0;
        int dz = Math.abs(look.z) >= 0.5F ? Integer.signum((int) Math.round(look.z)) : 0;
        int ahead = Math.max(1, (int) Math.round(edgeDistance.getValue()));
        BlockPos base = player.blockPosition();
        if (isAirBelow(base.offset(dx * ahead, 0, dz * ahead))) return true;
        if (!diagonalEdges.getValue()) return false;
        if (dx != 0 && isAirBelow(base.offset(dx * ahead, 0, 0))) return true;
        return dz != 0 && isAirBelow(base.offset(0, 0, dz * ahead));
    }

    private boolean isAirBelow(BlockPos pos) {
        return Mc.level() != null && Mc.level().getBlockState(pos.below()).isAir();
    }

    private void release() {
        LocalPlayer player = Mc.player();
        if (player != null && player.input != null) {
            player.input.shiftKeyDown = false;
            player.setShiftKeyDown(false);
            Mc.send(new ServerboundPlayerInputPacket(player.input.leftImpulse, player.input.forwardImpulse,
                    player.input.jumping, false));
        }
        sneaking = false;
    }
}
