package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Eats golden apples when health or saturation is low, or on demand. */
public final class AutoGapple extends Module {
    private final ModeSetting mode;
    private final NumberSetting healthThreshold;
    private final NumberSetting saturationThreshold;
    private final KeybindSetting holdKey;

    public AutoGapple() {
        super("AutoGapple", "Automatically eats golden apples", Category.COMBAT);
        mode = mode("Mode", "Health", new String[]{"Health", "Always"}, "When apples should be eaten");
        healthThreshold = number("Health", 12.0, 0.0, 20.0, 0.5, "Health below which an apple is eaten");
        saturationThreshold = number("Saturation", 4.0, 0.0, 20.0, 0.5, "Saturation below which an apple is eaten");
        holdKey = keybindSetting("HoldKey", -1, "Optional key that forces eating while held");
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.level() == null || Mc.gameMode() == null) return;
        if (player.isUsingItem()) return; // already eating; wait until the item is finished

        boolean keyHeld = holdKey.isBound()
                && InputConstants.isKeyDown(Mc.mc().getWindow().getWindow(), holdKey.getValue());
        boolean low = player.getHealth() <= healthThreshold.getValue().floatValue()
                || player.getFoodData().getSaturationLevel() <= saturationThreshold.getValue().floatValue();
        if (!"Always".equals(mode.getValue()) && !keyHeld && !low) return;

        int slot = Mc.findSlot(Items.ENCHANTED_GOLDEN_APPLE);
        if (slot < 0) slot = Mc.findSlot(Items.GOLDEN_APPLE);
        if (slot < 0) return;

        if (!isApple(Mc.heldItem())) {
            equipSlot(player, slot);
            return;
        }
        Mc.gameMode().useItem(player, InteractionHand.MAIN_HAND);
    }

    private static boolean isApple(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.getItem() == Items.GOLDEN_APPLE || stack.getItem() == Items.ENCHANTED_GOLDEN_APPLE);
    }

    /** Moves an inventory item into the selected hotbar slot using survival clicks. */
    private static void equipSlot(LocalPlayer player, int inventorySlot) {
        if (inventorySlot < 0) return;
        int containerId = player.containerMenu.containerId;
        if (inventorySlot < 9) {
            Mc.swapSlot(inventorySlot);
            return;
        }
        int from = Mc.containerSlot(inventorySlot);
        int to = Mc.containerSlot(player.getInventory().selected);
        Mc.clickSlot(containerId, from, 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, to, 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, from, 0, ClickType.PICKUP);
    }
}
