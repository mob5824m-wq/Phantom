package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.util.Mc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/**
 * Convenience: sort your own inventory. Requires no container open; works on hotbar +
 * main inventory, leaving armor/offhand untouched. Sorting runs locally on your own inventory
 * only (no other containers, no permission checks). Toggle on to sort once.
 */
public final class InventorySorter extends Module {
    private final ModeSetting order = mode("Order", "Name",
            new String[]{"Name", "Count", "Type"}, "How items are ordered.");
    private final BooleanSetting includeHotbar = bool("Include Hotbar", true, "Sort hotbar slots too.");

    public InventorySorter() { super("InventorySorter", "Sort your inventory once.", Category.PLAYER); }

    @Override
    protected void onEnable() {
        try { sort(); } catch (Exception e) {
            com.phantom.client.PhantomClient.LOGGER.warn("InventorySorter failed", e);
        }
        // Re-enable toggles re-sort; turning it off changes nothing in your inventory.
    }

    /** Sort the player's inventory in place; returns silently when not safely applicable. */
    public void sort() {
        LocalPlayer player = Mc.player();
        if (player == null || Mc.gameMode() == null) return;
        if (Mc.screen() != null) return;                       // don't fight a container screen
        if (player.containerMenu != player.inventoryMenu) return;  // don't touch someone else's chest

        int containerId = player.inventoryMenu.containerId;
        int start = includeHotbar.getValue() ? 0 : 9;
        int size = player.getInventory().getContainerSize();    // hotbar + main (36); armor/offhand live elsewhere
        int end = Math.min(36, size);

        // Selection sort over physical inventory slots; empties sink to the end.
        for (int i = start; i < end - 1; i++) {
            int best = i;
            for (int j = i + 1; j < end; j++) {
                if (less(current(player, j), current(player, best))) best = j;
            }
            if (best == i) continue;
            swap(containerId, Mc.containerSlot(best), Mc.containerSlot(i));
        }
    }

    private static ItemStack current(LocalPlayer player, int inventoryIndex) {
        ItemStack stack = player.getInventory().getItem(inventoryIndex);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    /** Swap two container slots with a 3-click pickup cycle; cursor starts/ends empty. */
    private static void swap(int containerId, int containerA, int containerB) {
        if (containerA == containerB) return;
        Mc.clickSlot(containerId, containerA, 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, containerB, 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, containerA, 0, ClickType.PICKUP);
    }

    /** Sort key order; empties always sort last. */
    private boolean less(ItemStack a, ItemStack b) {
        boolean aEmpty = a == null || a.isEmpty();
        boolean bEmpty = b == null || b.isEmpty();
        if (aEmpty && bEmpty) return false;
        if (aEmpty) return false;      // empties sink; don't move empty into place
        if (bEmpty) return true;       // anything non-empty beats empty

        String orderMode = order.getValue();
        int cmp;
        if ("Count".equals(orderMode)) {
            cmp = Integer.compare(b.getCount(), a.getCount());     // larger stacks first
            if (cmp == 0) cmp = name(a).compareToIgnoreCase(name(b));
        } else if ("Type".equals(orderMode)) {
            cmp = type(a).compareToIgnoreCase(type(b));
            if (cmp == 0) cmp = name(a).compareToIgnoreCase(name(b));
        } else {
            cmp = name(a).compareToIgnoreCase(name(b));
            if (cmp == 0) cmp = type(a).compareToIgnoreCase(type(b));
        }
        return cmp < 0;
    }

    private static String name(ItemStack stack) {
        try { return stack.getHoverName().getString(); } catch (Exception e) { return ""; }
    }

    private static String type(ItemStack stack) {
        try {
            // Registry id string differs per version; class name keeps ordering stable across eras.
            return stack.getItem().getClass().getSimpleName();
        } catch (Exception e) { return ""; }
    }
}
