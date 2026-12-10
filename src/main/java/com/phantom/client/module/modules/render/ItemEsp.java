package com.phantom.client.module.modules.render;

import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Marks dropped item entities with their projected bounding box. */
public final class ItemEsp extends Esp {
    private final BooleanSetting valuableOnly = bool("Stacks Only", false, "Only show stacks with more than one item");
    private final NumberSetting minimumCount = wholeNumber("Minimum Count", 2, 2, 64, "Minimum stack size when Stacks Only is enabled");
    private final ColorSetting itemOutline = color("Item Outline", 0xFFFFD45E, "Dropped item outline colour");

    public ItemEsp() {
        super("Item ESP", "Highlights dropped items on the ground");
        // Drop the inherited toggles/colours that the item-only accept() ignores.
        removeSetting("Players");
        removeSetting("Mobs");
        removeSetting("Items");
        removeSetting("Self");
        removeSetting("Player Color");
        removeSetting("Mob Color");
        removeSetting("Item Color");
    }

    @Override
    protected boolean accept(Entity entity) {
        if (!(entity instanceof ItemEntity item) || !Esp.shouldRender(entity)) return false;
        ItemStack stack = item.getItem();
        return !valuableOnly.getValue() || !stack.isEmpty() && stack.getCount() >= minimumCount.getValue().intValue();
    }

    @Override
    protected int colorFor(Entity entity) { return itemOutline.getValue(); }
}
