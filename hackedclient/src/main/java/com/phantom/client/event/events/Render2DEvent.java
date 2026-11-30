package com.phantom.client.event.events;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** Fired after the vanilla HUD has been drawn. */
public final class Render2DEvent {
    private final GuiGraphics graphics;
    private final DeltaTracker deltaTracker;
    private final int mouseX;
    private final int mouseY;

    public Render2DEvent(GuiGraphics graphics, DeltaTracker deltaTracker, int mouseX, int mouseY) {
        this.graphics = graphics;
        this.deltaTracker = deltaTracker;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    public GuiGraphics graphics() { return graphics; }
    public DeltaTracker deltaTracker() { return deltaTracker; }
    public float partialTick() { return deltaTracker.getGameTimeDeltaPartialTick(true); }
    public int mouseX() { return mouseX; }
    public int mouseY() { return mouseY; }
}
