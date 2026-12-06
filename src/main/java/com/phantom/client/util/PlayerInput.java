package com.phantom.client.util;

/**
 * Version-stable view over the client player's movement input.
 *
 * <p>Minecraft reworked its input classes between releases (the 1.21 {@code Input} class became the
 * 1.21.2+ {@code ClientInput} wrapper around an immutable {@code Input} record), so modules never
 * touch those types directly: {@link Mc#inputOf(net.minecraft.client.player.LocalPlayer)} hands out
 * this view, and {@link Mc} provides the per-era implementation.
 */
public interface PlayerInput {
    boolean jumping();

    void setJumping(boolean jumping);

    boolean shiftKeyDown();

    void setShiftKeyDown(boolean shift);

    float forwardImpulse();

    void setForwardImpulse(float impulse);

    float leftImpulse();

    void setLeftImpulse(float impulse);

    boolean hasForwardImpulse();
}
