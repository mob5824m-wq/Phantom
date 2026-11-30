package com.phantom.client.event;

/** Implemented by Phantom events that can be cancelled by modules. */
public interface Cancellable {
    boolean isCancelled();
    void setCancelled(boolean cancelled);
}
