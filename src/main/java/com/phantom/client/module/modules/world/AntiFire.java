package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;

/** Extinguishes the player and nearby fire blocks, and suppresses the fire overlay. */
public final class AntiFire extends Module {
    private final BooleanSetting extinguish = bool("Extinguish", true, "Extinguish the local player every tick");
    private final BooleanSetting removeFire = bool("Remove Fire", true, "Replace nearby fire blocks with air");
    private final BooleanSetting hideOverlay = bool("Hide Overlay", true, "Cancel the fire screen effect");
    private final NumberSetting radius = wholeNumber("Radius", 3, 1, 16, "Fire removal radius");
    private final NumberSetting delay = wholeNumber("Delay", 2, 0, 40, "Ticks between fire removal passes");

    private int cooldown;

    public AntiFire() {
        super("Anti Fire", "Prevents fire damage and hides the fire overlay", Category.WORLD);
        listen(RenderBlockScreenEffectEvent.class, this::onOverlay);
    }

    @Override
    protected void onEnable() { cooldown = 0; }

    @Override
    public void onTick() {
        Player player = Mc.player();
        ClientLevel level = Mc.level();
        if (player == null || level == null) return;
        if (extinguish.getValue() && player.isOnFire()) player.extinguishFire();
        if (!removeFire.getValue() || cooldown > 0) return;
        cooldown = Math.max(0, delay.getValue().intValue());
        BlockPos center = player.blockPosition();
        int r = radius.getValue().intValue();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int y = center.getY() - r; y <= center.getY() + r; y++) {
                for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (isFire(level, pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static boolean isFire(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.FIRE) || level.getBlockState(pos).is(Blocks.SOUL_FIRE);
    }

    private void onOverlay(RenderBlockScreenEffectEvent event) {
        if (hideOverlay.getValue() && event != null && event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.FIRE) {
            event.setCanceled(true);
        }
    }
}
