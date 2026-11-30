package com.phantom.client.module.modules.world;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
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

/** Places blocks under the player's feet from the hotbar. */
public final class Scaffold extends Module {
    private final BooleanSetting always = bool("Always", false, "Place even while standing on the ground");
    private final BooleanSetting useRaytrace = bool("Use Crosshair", true, "Prefer a valid block hit from the crosshair");
    private final NumberSetting delay = wholeNumber("Delay", 2, 0, 20, "Ticks between placements");

    private int cooldown;

    public Scaffold() {
        super("Scaffold", "Automatically places blocks beneath you", Category.WORLD);
    }

    @Override
    protected void onEnable() { cooldown = 0; }

    @Override
    public void onTick() {
        if (cooldown > 0) { cooldown--; return; }
        LocalPlayer player = Mc.player();
        ClientLevel level = Mc.level();
        if (player == null || level == null || Mc.gameMode() == null) return;
        if (!always.getValue() && player.onGround()) return;
        if (player.isSpectator()) return;

        int slot = findBlockSlot(player);
        if (slot < 0) return;
        if (player.getInventory().selected != slot) Mc.swapSlot(slot);

        BlockHitResult hit = null;
        if (useRaytrace.getValue() && Mc.mc().hitResult instanceof BlockHitResult ray && ray.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            hit = ray;
        } else {
            BlockPos support = player.blockPosition().below().below();
            if (!level.getBlockState(support).isAir()) {
                hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
            }
        }
        if (hit == null || level.getBlockState(hit.getBlockPos().relative(hit.getDirection())).isAir() == false) return;
        Mc.gameMode().useItemOn(player, InteractionHand.MAIN_HAND, hit);
        cooldown = Math.max(0, delay.getValue().intValue());
    }

    private static int findBlockSlot(LocalPlayer player) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) return i;
        }
        return -1;
    }
}
