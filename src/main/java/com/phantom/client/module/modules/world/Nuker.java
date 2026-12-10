package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Destroys breakable blocks near the crosshair or player on a timed delay. */
public final class Nuker extends Module {
    private final BooleanSetting crosshair = bool("Crosshair", true, "Prefer the block under the crosshair");
    private final BooleanSetting avoidBedrock = bool("Avoid Bedrock", true, "Skip unbreakable blocks");
    private final BooleanSetting onlyAirAbove = bool("Exposed Only", false, "Only break blocks with air above them");
    private final NumberSetting radius = wholeNumber("Radius", 4, 1, 12,
            "Search radius around the player (breaking is capped at interaction reach)");
    private final NumberSetting delay = wholeNumber("Delay", 2, 0, 40, "Ticks between blocks");

    private int cooldown;

    public Nuker() {
        super("Nuker", "Breaks nearby blocks automatically", Category.WORLD);
    }

    @Override
    protected void onEnable() { cooldown = 0; }

    @Override
    public void onTick() {
        if (cooldown > 0) { cooldown--; return; }
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null || Mc.gameMode() == null) return;
        BlockPos target = findTarget(level);
        if (target == null) return;
        if (Mc.gameMode().destroyBlock(target)) cooldown = Math.max(0, delay.getValue().intValue());
    }

    private BlockPos findTarget(ClientLevel level) {
        // The server only accepts destroy starts for blocks within interaction reach;
        // anything further silently desyncs the client.
        double reach = Math.min(radius.getValue(), 4.5);
        double reachSq = reach * reach;
        if (crosshair.getValue() && Mc.mc().hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && level.getBlockState(hit.getBlockPos()).isAir() == false) {
            BlockPos pos = hit.getBlockPos();
            if (level.getBlockState(pos).getDestroySpeed(level, pos) >= 0.0F
                    && pos.distSqr(Mc.player().blockPosition()) <= reachSq) {
                return pos;
            }
        }
        BlockPos center = Mc.player().blockPosition();
        int r = (int) Math.ceil(reach);
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int y = center.getY() - r; y <= center.getY() + r; y++) {
                for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    double dist = pos.distSqr(center);
                    if (dist > reachSq) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (avoidBedrock.getValue() && state.getDestroySpeed(level, pos) < 0.0F) continue;
                    if (onlyAirAbove.getValue() && !level.getBlockState(pos.above()).isAir()) continue;
                    if (dist < bestDistance) { bestDistance = dist; best = pos; }
                }
            }
        }
        return best;
    }
}
