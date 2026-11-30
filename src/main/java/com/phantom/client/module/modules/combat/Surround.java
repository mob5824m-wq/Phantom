package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Places solid blocks around the player, one block per delay interval. */
public final class Surround extends Module {
    private final NumberSetting blocks;
    private final NumberSetting delay;
    private final ModeSetting blockMode;
    private final ModeSetting activation;
    private final TickTimer timer = new TickTimer();
    private int nextOffset;

    public Surround() {
        super("Surround", "Places blocks around the player", Category.COMBAT);
        blocks = number("Blocks", 4.0, 4.0, 8.0, 1.0, "Number of blocks in the ring");
        delay = number("Delay", 120.0, 20.0, 1000.0, 20.0, "Milliseconds between placements");
        blockMode = mode("Block", "Any", new String[]{"Any", "Obsidian"}, "Which block item to use");
        activation = mode("Activation", "Always", new String[]{"Always", "Airborne"}, "When the module places blocks");
    }

    @Override
    protected void onDisable() {
        nextOffset = 0;
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;
        if ("Airborne".equals(activation.getValue()) && player.onGround()) return;
        if (!timer.tryUse(delay.getValue().longValue())) return;

        int slot = findBlockSlot(player);
        if (slot < 0) return;
        if (player.getInventory().selected != slot) {
            if (slot < 9) {
                Mc.swapSlot(slot);
            } else {
                int containerId = player.containerMenu.containerId;
                int from = Mc.containerSlot(slot);
                int to = Mc.containerSlot(player.getInventory().selected);
                Mc.clickSlot(containerId, from, 0, ClickType.PICKUP);
                Mc.clickSlot(containerId, to, 0, ClickType.PICKUP);
                Mc.clickSlot(containerId, from, 0, ClickType.PICKUP);
            }
            return;
        }
        if (!(Mc.heldItem().getItem() instanceof BlockItem)) return;

        BlockPos target = offset(player.blockPosition(), nextOffset);
        int ringSize = Math.max(4, blocks.getValue().intValue());
        nextOffset = (nextOffset + 1) % ringSize;
        BlockPos support = target.below();
        BlockState supportState = Mc.level().getBlockState(support);
        BlockState targetState = Mc.level().getBlockState(target);
        if (supportState.isAir() || !targetState.canBeReplaced()) return;

        Vec3 location = new Vec3(support.getX() + 0.5, support.getY() + 1.0, support.getZ() + 0.5);
        BlockHitResult hit = new BlockHitResult(location, Direction.UP, support, false);
        Mc.gameMode().useItemOn(player, InteractionHand.MAIN_HAND, hit);
    }

    private int findBlockSlot(LocalPlayer player) {
        int fallback = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) continue;
            if (stack.getItem() == Items.OBSIDIAN) return i;
            if (fallback < 0 && !"Obsidian".equals(blockMode.getValue())) fallback = i;
        }
        return fallback;
    }

    private static BlockPos offset(BlockPos origin, int index) {
        return switch (index) {
            case 0 -> origin.relative(Direction.NORTH);
            case 1 -> origin.relative(Direction.SOUTH);
            case 2 -> origin.relative(Direction.EAST);
            case 3 -> origin.relative(Direction.WEST);
            case 4 -> origin.relative(Direction.NORTH).relative(Direction.EAST);
            case 5 -> origin.relative(Direction.NORTH).relative(Direction.WEST);
            case 6 -> origin.relative(Direction.SOUTH).relative(Direction.EAST);
            default -> origin.relative(Direction.SOUTH).relative(Direction.WEST);
        };
    }
}
