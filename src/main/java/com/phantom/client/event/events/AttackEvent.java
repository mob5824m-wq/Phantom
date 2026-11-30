package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;
import net.minecraft.world.entity.Entity;

/** Fired whenever the local player attacks an entity (vanilla or module driven). */
public final class AttackEvent implements Cancellable {
    private final Entity target;
    private boolean cancelled;

    public AttackEvent(Entity target) { this.target = target; }

    public Entity target() { return target; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
