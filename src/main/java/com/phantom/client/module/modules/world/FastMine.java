package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Repeatedly feeds the vanilla breaker so a targeted block is mined quickly. */
public final class FastMine extends Module {
    private final BooleanSetting switchTarget = bool("Start New Targets", true, "Call startDestroyBlock for a new block");
    private final BooleanSetting autoStop = bool("Stop When Done", true, "Send an abort packet when looking away");
    private final NumberSetting speed = wholeNumber("Speed", 2, 1, 20, "Continue-destroy calls per tick");

    private BlockPos current;
    private Direction currentDirection;

    public FastMine() {
        super("Fast Mine", "Accelerates breaking the block under the crosshair", Category.WORLD);
    }

    @Override
    protected void onDisable() { stop(); }

    @Override
    public void onTick() {
        if (Mc.gameMode() == null || Mc.level() == null || Mc.player() == null) { stop(); return; }
        if (!(Mc.mc().hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            if (autoStop.getValue()) stop();
            return;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = Mc.level().getBlockState(pos);
        if (state.isAir()) { stop(); return; }
        Direction direction = hit.getDirection();
        if (!pos.equals(current) || direction != currentDirection) {
            stop();
            current = pos;
            currentDirection = direction;
            if (switchTarget.getValue()) Mc.gameMode().startDestroyBlock(pos, direction);
        }
        int calls = Math.max(1, speed.getValue().intValue());
        for (int i = 0; i < calls; i++) {
            if (!Mc.gameMode().continueDestroyBlock(current, currentDirection)) break;
        }
    }

    private void stop() {
        if (current != null && Mc.gameMode() != null) Mc.gameMode().stopDestroyBlock();
        current = null;
        currentDirection = null;
    }
}
