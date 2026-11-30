package com.phantom.client.module.modules.movement;

import com.phantom.client.event.events.PacketEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Holds outbound movement packets for a delay, then releases them in order. */
public final class Blink extends Module {
    private final NumberSetting delay = wholeNumber("Delay", 500, 50, 5000,
            "Milliseconds to hold movement packets.");

    private final List<Queued> queued = new ArrayList<>();

    public Blink() {
        super("Blink", "Delays movement packets to freeze server-side position.", Category.MOVEMENT);
        listen(PacketEvent.class, this::onPacket, -50);
    }

    private void onPacket(PacketEvent event) {
        if (event.direction() != PacketEvent.Direction.SENT || PacketEvent.isBypass()) return;
        Packet<?> packet = event.packet();
        if (!(packet instanceof ServerboundMovePlayerPacket)) return;
        event.setCancelled(true);
        queued.add(new Queued(packet, System.currentTimeMillis()));
    }

    @Override
    public void onTick() {
        long now = System.currentTimeMillis();
        Iterator<Queued> iterator = queued.iterator();
        while (iterator.hasNext()) {
            Queued entry = iterator.next();
            if (now - entry.time() >= delay.getValue()) {
                Mc.sendBypassed(entry.packet());
                iterator.remove();
            }
        }
    }

    @Override
    protected void onDisable() {
        // Always flush, otherwise the server position would never catch up. Snapshot
        // first so a re-entrant hook cannot modify the list we are iterating.
        List<Queued> pending = new ArrayList<>(queued);
        queued.clear();
        for (Queued entry : pending) Mc.sendBypassed(entry.packet());
    }

    private record Queued(Packet<?> packet, long time) {}
}
