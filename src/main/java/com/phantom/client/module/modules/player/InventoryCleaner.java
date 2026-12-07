package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Drops inventory items that do not match the selected whitelist. */
public final class InventoryCleaner extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 120, 0, 1000,
            "Milliseconds between drops.");
    private final ModeSetting whitelist = mode("Whitelist", "Tools",
            new String[]{"None", "Tools", "Food", "Valuables"}, "Items that are never dropped.");
    private final BooleanSetting protectHotbar = bool("Protect Hotbar", true,
            "Never drop the currently selected hotbar slot.");
    private final BooleanSetting protectArmor = bool("Protect Armor", true,
            "Never drop equipped armor.");
    private final TickTimer timer = new TickTimer();

    public InventoryCleaner() {
        super("InventoryCleaner", "Drops unwanted inventory items.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.mc().screen != null || !timer.tryUse(delay.getValue().longValue())) return;
        LocalPlayer player = Mc.player();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (protectHotbar.getValue() && slot == Mc.selectedSlot(player)) continue;
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty() || keep(stack, player)) continue;
            // Button 1 drops the whole stack; button 0 would trickle one item per cycle.
            Mc.clickSlot(0, Mc.containerSlot(slot), 1, ClickType.THROW);
            break;
        }
    }

    private boolean keep(ItemStack stack, LocalPlayer player) {
        if (protectArmor.getValue()) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
                if (player.getItemBySlot(slot) == stack) return true;
            }
        }
        return switch (whitelist.getValue()) {
            case "Tools" -> stack.isDamageableItem();
            case "Food" -> stack.has(DataComponents.FOOD);
            case "Valuables" -> stack.is(Items.DIAMOND) || stack.is(Items.EMERALD)
                    || stack.is(Items.GOLD_INGOT) || stack.is(Items.IRON_INGOT);
            default -> false;
        };
    }
}
