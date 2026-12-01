package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;

public final class InteractionInputEvent implements Cancellable {
    private final boolean value;
    private boolean cancelled;

    public InteractionInputEvent(boolean value) { this.value = value; }
    public boolean isAttack() { return value; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    public boolean isUseItem() { return !value; }
}
