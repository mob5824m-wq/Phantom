package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;
import net.minecraft.network.protocol.Packet;

/** Fired for selected outbound packets; used by Blink and NoFall. */
public final class PacketEvent implements Cancellable {
    private static volatile boolean bypass;

    private final Packet<?> packet;
    private final Direction direction;
    private boolean cancelled;

    /** Set while re-sending packets that were previously held, to avoid re-capture. */
    public static void setBypass(boolean value) { bypass = value; }
    public static boolean isBypass() { return bypass; }

    public PacketEvent(Packet<?> packet, Direction direction) {
        this.packet = packet;
        this.direction = direction;
    }

    public Packet<?> packet() { return packet; }
    public Direction direction() { return direction; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    public enum Direction { SENT, RECEIVED }
}
