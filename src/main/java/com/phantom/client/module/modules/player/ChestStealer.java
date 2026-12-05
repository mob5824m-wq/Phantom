package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/** Quick-moves items out of the currently open container. */
public final class ChestStealer extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 80, 0, 1000,
            "Milliseconds between quick-moves.");
    private final ModeSetting ignore = mode("Ignore", "None", new String[]{"None", "Armor", "Tools", "Food"},
            "Item group that should be left in the container.");
    private final TickTimer timer = new TickTimer();

    public ChestStealer() {
        super("ChestStealer", "Quickly transfers items from containers.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || !(Mc.mc().screen instanceof AbstractContainerScreen<?> screen)) return;
        if (!timer.tryUse(delay.getValue().longValue())) return;
        AbstractContainerMenu menu = screen.getMenu();
        for (Slot slot : menu.slots) {
            if (slot.container == Mc.player().getInventory()) continue;
            // Never quick-move output slots (crafting results would be craft-bombed).
            if (slot instanceof net.minecraft.world.inventory.ResultSlot) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || ignored(stack)) continue;
            Mc.clickSlot(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE);
            break;
        }
    }

    private boolean ignored(ItemStack stack) {
        return switch (ignore.getValue()) {
            case "Armor" -> stack.getItem() instanceof ArmorItem;
            case "Tools" -> stack.isDamageableItem();
            case "Food" -> stack.has(DataComponents.FOOD);
            default -> false;
        };
    }
}
