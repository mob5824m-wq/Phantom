package com.phantom.client.event.events;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;

/** World-space rendering hook, fired after each relevant level render stage. */
public final class Render3DEvent {
    private final LevelRenderer levelRenderer;
    private final PoseStack poseStack;
    private final Matrix4f modelView;
    private final Matrix4f projection;
    private final DeltaTracker deltaTracker;
    private final Camera camera;
    private final String stage;

    public Render3DEvent(LevelRenderer levelRenderer, PoseStack poseStack, Matrix4f modelView,
                         Matrix4f projection, DeltaTracker deltaTracker, Camera camera, String stage) {
        this.levelRenderer = levelRenderer;
        this.poseStack = poseStack;
        this.modelView = modelView;
        this.projection = projection;
        this.deltaTracker = deltaTracker;
        this.camera = camera;
        this.stage = stage;
    }

    public LevelRenderer levelRenderer() { return levelRenderer; }
    public PoseStack poseStack() { return poseStack; }
    public Matrix4f modelView() { return modelView; }
    public Matrix4f projection() { return projection; }
    public DeltaTracker deltaTracker() { return deltaTracker; }
    public float partialTick() { return deltaTracker.getGameTimeDeltaPartialTick(true); }
    public Camera camera() { return camera; }
    /** Era-safe camera position (1.21.9 renamed {@code Camera.getPosition} to {@code position}). */
    public net.minecraft.world.phys.Vec3 cameraPos() { return com.phantom.client.util.Mc.cameraPos(camera); }
    public String stage() { return stage; }
}
