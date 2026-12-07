package com.phantom.client.module.modules.misc;

import com.phantom.client.event.events.PacketEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;

/**
 * Drops selected outbound packets (for testing how a server/anticheat reacts to missing packets).
 * Diagnostic only — it does not rewrite or spoof packet contents.
 */
public final class PacketDrop extends Module {
    private final BooleanSetting movement = bool("Movement", false, "Drop movement/position packets.");
    private final BooleanSetting actions = bool("Actions", false, "Drop dig/action packets.");
    private final BooleanSetting commands = bool("Commands", false, "Drop player command packets (sprint/sneak/jump state).");
    private final BooleanSetting swing = bool("Swing", false, "Drop arm swing packets.");
    private final BooleanSetting use = bool("Use Item", false, "Drop use/interact packets.");
    private final NumberSetting reportEvery = wholeNumber("Report Every", 100, 20, 1200,
            "Ticks between dropped-packet count reports.");

    private int dropped;
    private int ticks;

    public PacketDrop() {
        super("PacketDrop", "Drops selected outbound packets for anticheat/server testing.", Category.MISC);
        listen(PacketEvent.class, this::onPacket);
    }

    private void onPacket(PacketEvent event) {
        if (event.direction() != PacketEvent.Direction.SENT || PacketEvent.isBypass()) return;
        if (!shouldDrop(event.packet())) return;
        event.setCancelled(true);
        dropped++;
    }

    private boolean shouldDrop(Packet<?> packet) {
        if (movement.getValue() && packet instanceof ServerboundMovePlayerPacket) return true;
        if (actions.getValue() && packet instanceof ServerboundPlayerActionPacket) return true;
        if (commands.getValue() && packet instanceof ServerboundPlayerCommandPacket) return true;
        if (swing.getValue() && packet instanceof ServerboundSwingPacket) return true;
        if (use.getValue() && (packet instanceof ServerboundUseItemPacket || packet instanceof ServerboundUseItemOnPacket)) return true;
        return false;
    }

    @Override
    public void onTick() {
        if (dropped <= 0) return;
        ticks++;
        if (ticks < reportEvery.getValue().intValue()) return;
        ticks = 0;
        Mc.message("[PacketDrop] dropped " + dropped + " packets (selected categories).");
        dropped = 0;
    }

    @Override
    protected void onDisable() {
        if (dropped > 0) {
            Mc.message("[PacketDrop] dropped " + dropped + " packets total.");
            dropped = 0;
        }
        ticks = 0;
    }
}
