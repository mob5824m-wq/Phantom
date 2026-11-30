package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;

/** Records the local player's trail and draws it as projected world lines. */
public final class Breadcrumbs extends Module {
    private final NumberSetting interval = wholeNumber("Interval", 10, 1, 100, "Ticks between recorded points");
    private final NumberSetting minDistance = number("Min Distance", 0.35, 0.1, 5.0, 0.05, "Minimum movement before recording");
    private final NumberSetting maxPoints = wholeNumber("Max Points", 400, 20, 2000, "Maximum stored trail points");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 6, "Line thickness in pixels");
    private final ColorSetting color = color("Color", 0xFF8CF0C8, "Trail colour");

    private final Deque<Vec3> points = new ArrayDeque<>();
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;
    private int ticks;

    public Breadcrumbs() {
        super("Breadcrumbs", "Draws a trail of recent player positions", Category.RENDER);
    }

    @Override
    protected void onEnable() {
        points.clear();
        ticks = 0;
        hasMatrices = false;
        if (Mc.player() != null) points.addLast(Mc.player().position());
    }

    @Override
    protected void onDisable() {
        points.clear();
        hasMatrices = false;
    }

    @Override
    public void onTick() {
        if (Mc.player() == null) return;
        if (++ticks < interval.getValue().intValue()) return;
        ticks = 0;
        Vec3 current = Mc.player().position();
        Vec3 last = points.peekLast();
        if (last != null && last.distanceToSqr(current) < minDistance.getValue() * minDistance.getValue()) return;
        points.addLast(current);
        while (points.size() > maxPoints.getValue().intValue()) points.pollFirst();
    }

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
        if (!hasMatrices || points.size() < 2 || event == null) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        Render3D.Point previous = null;
        for (Vec3 point : points) {
            Render3D.Point current = Render3D.project(point.add(0.0, 0.15, 0.0), cameraPos, modelView, projection, width, height);
            if (previous != null && previous.visible() && current.visible()) {
                Render3D.drawLine(event.graphics(), previous.x(), previous.y(), current.x(), current.y(),
                        color.getValue(), thickness.getValue().intValue());
            }
            previous = current;
        }
    }
}
