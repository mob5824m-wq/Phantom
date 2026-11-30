package com.phantom.client.event.events;

import com.phantom.client.event.Cancellable;
import net.minecraft.world.phys.Vec3;

/** Fired when the server sends a velocity change for the local player (knockback). */
public final class MotionEvent implements Cancellable {
    private Vec3 motion;
    private boolean cancelled;
    private double horizontalFactor = 1.0;
    private double verticalFactor = 1.0;

    public MotionEvent(Vec3 motion) { this.motion = motion; }

    public Vec3 motion() { return motion; }
    public void setMotion(Vec3 motion) { if (motion != null) this.motion = motion; }
    public double horizontalFactor() { return horizontalFactor; }
    public void setHorizontalFactor(double factor) { this.horizontalFactor = Math.max(0.0, factor); }
    public double verticalFactor() { return verticalFactor; }
    public void setVerticalFactor(double factor) { this.verticalFactor = Math.max(0.0, factor); }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
