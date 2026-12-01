package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;

public final class ScreenOverlayEvent implements Cancellable {
    private final OverlayType value;
    private boolean cancelled;

    public ScreenOverlayEvent(OverlayType value) { this.value = value; }
    public OverlayType getOverlayType() { return value; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    public enum OverlayType { BLOCK, WATER, FIRE }
}
