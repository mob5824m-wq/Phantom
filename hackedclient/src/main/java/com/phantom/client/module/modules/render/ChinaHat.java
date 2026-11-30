package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws a projected cone ("hat") above the nearest visible player's head. */
public final class ChinaHat extends Module {
    private final NumberSetting radius = number("Radius", 1.4, 0.5, 5.0, 0.1, "Hat radius in blocks");
    private final NumberSetting height = number("Height", 1.1, 0.4, 4.0, 0.1, "Hat height above the head");
    private final NumberSetting segments = wholeNumber("Segments", 24, 8, 64, "Circle resolution");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Line thickness in pixels");
    private final ColorSetting color = color("Color", 0xFFFF5EA8, "Hat colour");

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public ChinaHat() {
        super("China Hat", "Draws a cone above the nearest player's head", Category.RENDER);
    }

    @Override
    protected void onEnable() { hasMatrices = false; }

    @Override
    protected void onDisable() { hasMatrices = false; }

    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        Vec3 pos = event.camera().getPosition();
        cameraPos = new Vec3(pos.x, pos.y, pos.z);
        modelView = new Matrix4f(event.modelView());
        projection = new Matrix4f(event.projection());
        hasMatrices = true;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (!hasMatrices || event == null) return;
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null) return;
        Player target = null;
        double nearest = Double.MAX_VALUE;
        for (Player player : level.players()) {
            if (player == null || player.isRemoved() || !player.isAlive() || player.isInvisibleTo(Mc.player())) continue;
            double dist = player.distanceToSqr(Mc.player());
            if (dist < nearest) { nearest = dist; target = player; }
        }
        if (target == null) return;

        int width = event.graphics().guiWidth();
        int screenHeight = event.graphics().guiHeight();
        double r = radius.getValue();
        double hatHeight = height.getValue();
        Vec3 center = target.getEyePosition().add(0.0, hatHeight + 0.35, 0.0);
        Vec3 apex = center.add(0.0, hatHeight, 0.0);
        Render3D.Point tip = Render3D.project(apex, cameraPos, modelView, projection, width, screenHeight);
        int count = Math.max(8, segments.getValue().intValue());
        Render3D.Point last = null;
        for (int i = 0; i <= count; i++) {
            double angle = i / (double) count * Math.PI * 2.0;
            Vec3 ring = center.add(Math.cos(angle) * r, 0.0, Math.sin(angle) * r);
            Render3D.Point point = Render3D.project(ring, cameraPos, modelView, projection, width, screenHeight);
            if (last != null && last.visible() && point.visible()) {
                Render3D.drawLine(event.graphics(), last.x(), last.y(), point.x(), point.y(), color.getValue(), thickness.getValue().intValue());
            }
            if (point.visible() && tip.visible()) {
                Render3D.drawLine(event.graphics(), tip.x(), tip.y(), point.x(), point.y(), color.getValue(), thickness.getValue().intValue());
            }
            last = point;
        }
    }
}
