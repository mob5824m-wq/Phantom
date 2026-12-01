package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;

public final class MouseScrollEvent implements Cancellable {
    private final double deltaY;
    private boolean cancelled;

    public MouseScrollEvent(double deltaY) { this.deltaY = deltaY; }
    public double getScrollDeltaY() { return deltaY; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
