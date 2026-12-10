package com.phantom.client.module.modules.misc;

import com.phantom.client.event.events.PacketEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Holds selected outbound packets for a fixed delay, then releases them in order.
 * Useful for testing how your anticheat handles bursty/laggy movement input.
 * (Movement-only by default; no packet mutation/spoofing.)
 */
public final class PacketDelay extends Module {
    private static final int MAX_QUEUE = 4096;

    private final ModeSetting scope = mode("Scope", "Movement",
            new String[]{"Movement", "All Sent"}, "Which outbound packets to delay.");
    private final NumberSetting delay = wholeNumber("Delay", 250, 0, 5000, "Delay in milliseconds.");
    private final NumberSetting burst = wholeNumber("Burst", 64, 1, 512,
            "Max packets released per tick (prevents a single-tick flood).");
    private final BooleanSetting flushOnDisable = bool("Flush On Disable", true,
            "Send queued packets when the module is turned off.");

    private final ConcurrentLinkedDeque<Queued> queue = new ConcurrentLinkedDeque<>();

    public PacketDelay() {
        super("PacketDelay", "Delays outbound packets by a fixed time for anticheat testing.", Category.MISC);
        listen(PacketEvent.class, this::onPacket, -40);
    }

    private void onPacket(PacketEvent event) {
        if (event.direction() != PacketEvent.Direction.SENT || PacketEvent.isBypass()) return;
        if (!matchesScope(event.packet())) return;
        event.setCancelled(true);
        queue.addLast(new Queued(event.packet(), System.currentTimeMillis()));
        if (queue.size() > MAX_QUEUE) {
            // Drop the oldest to keep memory bounded; never block the client forever.
            int drop = queue.size() - MAX_QUEUE;
            for (int i = 0; i < drop && !queue.isEmpty(); i++) queue.removeFirst();
        }
    }

    @Override
    public void onTick() {
        if (queue.isEmpty() || !Mc.inGame()) return;
        long now = System.currentTimeMillis();
        int sent = 0;
        int limit = burst.getValue().intValue();
        while (sent < limit && !queue.isEmpty()) {
            Queued head = queue.peekFirst();
            if (now - head.time() < delay.getValue().longValue()) break;
            queue.removeFirst();
            Mc.sendBypassed(head.packet());
            sent++;
        }
    }

    @Override
    protected void onDisable() {
        if (!flushOnDisable.getValue()) {
            queue.clear();
            return;
        }
        // Snapshot so re-entrant hooks can't mutate during iteration.
        Queued[] pending = queue.toArray(new Queued[0]);
        queue.clear();
        for (Queued queued : pending) Mc.sendBypassed(queued.packet());
    }

    private boolean matchesScope(Packet<?> packet) {
        return switch (scope.getValue()) {
            case "All Sent" -> true;
            default -> packet instanceof ServerboundMovePlayerPacket;
        };
    }

    private record Queued(Packet<?> packet, long time) {}
}
