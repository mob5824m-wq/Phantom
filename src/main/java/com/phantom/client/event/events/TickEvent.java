package com.phantom.client.event.events;

/** Fired once per client tick, before or after vanilla game tick work. */
public final class TickEvent {
    private final Phase phase;

    public TickEvent(Phase phase) { this.phase = phase; }

    public Phase getPhase() { return phase; }
    public boolean isPre() { return phase == Phase.PRE; }
    public boolean isPost() { return phase == Phase.POST; }

    public enum Phase { PRE, POST }
}
