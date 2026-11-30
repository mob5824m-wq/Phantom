package com.phantom.client.module.modules.combat;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;

/** Keeps a totem of undying in the offhand slot. */
public final class AutoTotem extends Module {
    private final NumberSetting healthThreshold;
    private final BooleanSetting onlyWhenLow;
    private final TickTimer timer = new TickTimer();

    public AutoTotem() {
        super("AutoTotem", "Automatically equips a totem of undying", Category.COMBAT);
        healthThreshold = number("HealthThreshold", 10.0, 0.0, 20.0, 0.5, "Health at which a totem is required");
        onlyWhenLow = bool("OnlyWhenLow", false, "Only equip a totem below the health threshold");
    }

    @Override
    public void onTick() {
        Minecraft mc = Mc.mc();
        LocalPlayer player = Mc.player();
        if (player == null || mc == null || mc.level == null) return;
        // Only operate on the plain player inventory (or the inventory screen).
        if (mc.screen != null && !(mc.screen instanceof InventoryScreen)) return;
        if (player.getOffhandItem().getItem() == Items.TOTEM_OF_UNDYING) return;
        if (onlyWhenLow.getValue() && player.getHealth() > healthThreshold.getValue().floatValue()) return;
        if (!timer.tryUse(150L)) return;

        int slot = Mc.findSlot(Items.TOTEM_OF_UNDYING);
        if (slot < 0) return;
        int containerId = player.containerMenu.containerId;
        // Pick up the current offhand item, swap it for the totem, then restore it.
        Mc.clickSlot(containerId, 45, 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, Mc.containerSlot(slot), 0, ClickType.PICKUP);
        Mc.clickSlot(containerId, 45, 0, ClickType.PICKUP);
    }
}
