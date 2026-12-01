package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;
import net.minecraft.world.entity.LivingEntity;

public final class LivingRenderEvent implements Cancellable {
    private final LivingEntity value;
    private boolean cancelled;

    public LivingRenderEvent(LivingEntity value) { this.value = value; }
    public LivingEntity getEntity() { return value; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
