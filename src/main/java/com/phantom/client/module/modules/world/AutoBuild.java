package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Places a simple 3x3 platform or a vertical pillar from the player's hotbar. */
public final class AutoBuild extends Module {
    private final ModeSetting structure = mode("Structure", "Platform", new String[]{"Platform", "Pillar"},
            "Platform builds a 3x3 pad; Pillar stacks blocks upward");
    private final NumberSetting delay = wholeNumber("Delay", 3, 0, 40, "Ticks between placements");
    private final NumberSetting height = wholeNumber("Height", 4, 1, 32, "Maximum pillar height");

    private int cooldown;
    private int index;

    public AutoBuild() {
        super("Auto Build", "Builds a small platform or pillar automatically", Category.WORLD);
    }

    @Override
    protected void onEnable() { index = 0; cooldown = 0; }

    @Override
    public void onDisable() { cooldown = 0; }

    @Override
    public void onTick() {
        if (cooldown > 0) { cooldown--; return; }
        LocalPlayer player = Mc.player();
        ClientLevel level = Mc.level();
        if (player == null || level == null || Mc.gameMode() == null || player.isSpectator()) return;
        int slot = blockSlot(player);
        if (slot < 0) return;
        if (player.getInventory().selected != slot) Mc.swapSlot(slot);

        BlockPos target = nextPosition(player);
        if (target == null) { index = 0; return; }
        if (!level.getBlockState(target).isAir()) { advance(); return; }
        BlockPos support = target.below();
        if (level.getBlockState(support).isAir()) return;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
        Mc.gameMode().useItemOn(player, InteractionHand.MAIN_HAND, hit);
        advance();
        cooldown = Math.max(0, delay.getValue().intValue());
    }

    private BlockPos nextPosition(LocalPlayer player) {
        BlockPos base = player.blockPosition().below();
        if ("Pillar".equals(structure.getValue())) {
            if (index >= height.getValue().intValue()) return null;
            // Index 0 is the solid block underfoot; later indices stack upward from it.
            return player.blockPosition().below().above(index);
        }
        if (index >= 9) return null;
        int dx = (index % 3) - 1;
        int dz = (index / 3) - 1;
        return base.offset(dx, 0, dz);
    }

    private void advance() {
        index++;
        if ("Pillar".equals(structure.getValue()) && index >= height.getValue().intValue()) index = 0;
        else if (!"Pillar".equals(structure.getValue()) && index >= 9) index = 0;
    }

    private static int blockSlot(LocalPlayer player) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) return i;
        }
        return -1;
    }
}
