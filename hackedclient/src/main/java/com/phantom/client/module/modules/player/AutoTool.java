package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** Swaps to the fastest hotbar tool for the targeted block and restores the slot on disable. */
public final class AutoTool extends Module {
    private final BooleanSetting allowDowngrade = bool("Allow Downgrade", false,
            "Switch even when the current item is already the best option.");

    private int originalSlot = -1;

    public AutoTool() {
        super("AutoTool", "Automatically selects the best tool.", Category.PLAYER);
    }

    @Override
    protected void onEnable() {
        if (Mc.inGame()) originalSlot = Mc.player().getInventory().selected;
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || !(Mc.mc().hitResult instanceof BlockHitResult hit)) return;
        LocalPlayer player = Mc.player();
        var state = Mc.level().getBlockState(hit.getBlockPos());
        if (state.isAir()) return;

        int bestSlot = -1;
        float bestSpeed = -1.0F;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            float speed = stack.isEmpty() ? 1.0F : stack.getDestroySpeed(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }
        if (bestSlot < 0 || (!allowDowngrade.getValue() && bestSlot == player.getInventory().selected)) return;
        float current = player.getMainHandItem().getDestroySpeed(state);
        if (!allowDowngrade.getValue() && current >= bestSpeed) return;
        if (bestSlot != player.getInventory().selected) Mc.swapSlot(bestSlot);
    }

    @Override
    protected void onDisable() {
        if (originalSlot >= 0 && Mc.inGame()) Mc.swapSlot(originalSlot);
        originalSlot = -1;
    }
}
