package com.phantom.client.util;

import com.phantom.client.event.events.Render3DEvent;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Captures the camera and matrix state from a 3D render pass so 2D overlays
 * (ESP boxes, tracers) can project world geometry onto the screen during the
 * following HUD pass.
 */
public final class RenderContext {
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean valid;

    /** Copies the matrices out of the render event; tolerates nulls and partial state. */
    public void update(Render3DEvent event) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        Vec3 pos = event.camera().getPosition();
        cameraPos = new Vec3(pos.x, pos.y, pos.z);
        modelView = new Matrix4f(event.modelView());
        projection = new Matrix4f(event.projection());
        valid = true;
    }

    public void invalidate() { valid = false; }

    public boolean valid() { return valid; }
    public Vec3 cameraPos() { return cameraPos; }
    public Matrix4f modelView() { return modelView; }
    public Matrix4f projection() { return projection; }
}
