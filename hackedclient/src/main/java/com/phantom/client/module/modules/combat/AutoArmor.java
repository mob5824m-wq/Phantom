package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/** Equips the best available armor piece when a slot is empty or nearly broken. */
public final class AutoArmor extends Module {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    // Survival container ids: 5 helmet, 6 chestplate, 7 leggings, 8 boots.
    private static final int[] CONTAINER_SLOTS = {5, 6, 7, 8};

    private final NumberSetting threshold;
    private final TickTimer timer = new TickTimer();

    public AutoArmor() {
        super("AutoArmor", "Equips and replaces armor automatically", Category.COMBAT);
        threshold = number("Threshold", 25.0, 0.0, 100.0, 1.0, "Minimum durability percentage to equip");
    }

    @Override
    public void onTick() {
        Minecraft mc = Mc.mc();
        LocalPlayer player = Mc.player();
        if (player == null || mc == null || mc.level == null) return;
        if (mc.screen != null && !(mc.screen instanceof InventoryScreen)) return;
        if (!timer.tryUse(150L)) return;

        for (int k = 0; k < SLOTS.length; k++) {
            EquipmentSlot slot = SLOTS[k];
            ItemStack equipped = player.getInventory().armor.get(3 - k);
            double equippedDurability = durabilityPercent(equipped);
            if (!equipped.isEmpty() && equippedDurability >= threshold.getValue()) continue;

            int bestSlot = -1;
            double bestDurability = equippedDurability;
            for (int i = 9; i < 36; i++) {
                ItemStack candidate = player.getInventory().getItem(i);
                if (candidate.isEmpty() || player.getEquipmentSlotForItem(candidate) != slot) continue;
                double candidateDurability = durabilityPercent(candidate);
                if (candidateDurability <= bestDurability || candidateDurability < threshold.getValue()) continue;
                bestDurability = candidateDurability;
                bestSlot = i;
            }
            if (bestSlot < 0) continue;

            int containerId = player.containerMenu.containerId;
            int bestContainerSlot = Mc.containerSlot(bestSlot);
            Mc.clickSlot(containerId, bestContainerSlot, 0, ClickType.PICKUP);
            Mc.clickSlot(containerId, CONTAINER_SLOTS[k], 0, ClickType.PICKUP);
            Mc.clickSlot(containerId, bestContainerSlot, 0, ClickType.PICKUP);
            return;
        }
    }

    private static double durabilityPercent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1.0;
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return 100.0;
        return 100.0 * Mc.durability(stack) / stack.getMaxDamage();
    }
}
