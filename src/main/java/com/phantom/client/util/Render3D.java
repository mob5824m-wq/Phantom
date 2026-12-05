package com.phantom.client.util;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.Arrays;

/** Projects world-space geometry onto the screen for ESP-style overlays. */
public final class Render3D {
    private Render3D() {}

    public record Point(float x, float y, boolean visible) {}

    public static Point project(Vec3 world, Vec3 cameraPos, Matrix4f modelView, Matrix4f projection, int width, int height) {
        Vector4f vector = new Vector4f(
                (float) (world.x - cameraPos.x),
                (float) (world.y - cameraPos.y),
                (float) (world.z - cameraPos.z), 1.0F);
        vector = modelView.transform(vector);
        if (vector.w <= 0.0F) return new Point(0, 0, false);
        vector = projection.transform(vector);
        if (vector.w <= 0.0F) return new Point(0, 0, false);
        float x = (vector.x / vector.w * 0.5F + 0.5F) * width;
        float y = (1.0F - (vector.y / vector.w * 0.5F + 0.5F)) * height;
        return new Point(x, y, x > -width && x < width * 2 && y > -height && y < height * 2);
    }

    public static float[] screenBounds(AABB box, Vec3 cameraPos, Matrix4f modelView, Matrix4f projection, int width, int height) {
        Vec3[] corners = corners(box);
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Vec3 corner : corners) {
            Point point = project(corner, cameraPos, modelView, projection, width, height);
            if (!point.visible()) continue;
            minX = Math.min(minX, point.x());
            minY = Math.min(minY, point.y());
            maxX = Math.max(maxX, point.x());
            maxY = Math.max(maxY, point.y());
        }
        if (minX == Float.MAX_VALUE) return null;
        return new float[]{minX, minY, maxX, maxY};
    }

    /** Draws a projected 2D bounding box with corner accents. */
    public static void drawBox(GuiGraphics g, AABB box, Vec3 cameraPos, Matrix4f modelView, Matrix4f projection,
                               int width, int height, int color, boolean corners, int thickness) {
        float[] b = screenBounds(box, cameraPos, modelView, projection, width, height);
        if (b == null) return;
        int x = (int) b[0], y = (int) b[1];
        int w = Math.max(1, (int) (b[2] - b[0]));
        int h = Math.max(1, (int) (b[3] - b[1]));
        int t = Math.max(1, thickness);
        if (corners) {
            int c = Math.max(3, Math.min(w, h) / 4);
            g.fill(x, y, x + c, y + t, color); g.fill(x, y, x + t, y + c, color);
            g.fill(x + w - c, y, x + w, y + t, color); g.fill(x + w - t, y, x + w, y + c, color);
            g.fill(x, y + h - t, x + c, y + h, color); g.fill(x, y + h - c, x + t, y + h, color);
            g.fill(x + w - c, y + h - t, x + w, y + h, color); g.fill(x + w - t, y + h - c, x + w, y + h, color);
        } else {
            g.fill(x, y, x + w, y + t, color);
            g.fill(x, y + h - t, x + w, y + h, color);
            g.fill(x, y, x + t, y + h, color);
            g.fill(x + w - t, y, x + w, y + h, color);
        }
    }

    public static void drawLine(GuiGraphics g, float x1, float y1, float x2, float y2, int color, int thickness) {
        int steps = (int) Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        int t = Math.max(1, thickness);
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            int x = (int) (x1 + (x2 - x1) * f);
            int y = (int) (y1 + (y2 - y1) * f);
            g.fill(x, y, x + t, y + t, color);
        }
    }

    public static Vec3[] corners(AABB box) {
        return new Vec3[]{
                new Vec3(box.minX, box.minY, box.minZ),
                new Vec3(box.maxX, box.minY, box.minZ),
                new Vec3(box.minX, box.maxY, box.minZ),
                new Vec3(box.maxX, box.maxY, box.minZ),
                new Vec3(box.minX, box.minY, box.maxZ),
                new Vec3(box.maxX, box.minY, box.maxZ),
                new Vec3(box.minX, box.maxY, box.maxZ),
                new Vec3(box.maxX, box.maxY, box.maxZ)
        };
    }

    public static AABB expanded(AABB box, double amount) {
        return new AABB(box.minX - amount, box.minY - amount, box.minZ - amount,
                box.maxX + amount, box.maxY + amount, box.maxZ + amount);
    }

    /** Draws a 3D wireframe outline of a block (all 12 edges of the AABB). */
    public static void drawBlockOutline(GuiGraphics g, AABB box, Vec3 cameraPos, Matrix4f modelView, Matrix4f projection,
                                      int width, int height, int color, int thickness) {
        Vec3[] corners = corners(box);
        Point[] points = new Point[8];
        for (int i = 0; i < 8; i++) {
            points[i] = project(corners[i], cameraPos, modelView, projection, width, height);
        }
        
        // Define all 12 edges of a cube (8 corners): the two squares are the
        // minZ and maxZ faces of the box, plus four connecting edges.
        int[][] edges = {
            {0, 1}, {1, 3}, {3, 2}, {2, 0},  // minZ square
            {4, 5}, {5, 7}, {7, 6}, {6, 4},  // maxZ square
            {0, 4}, {1, 5}, {2, 6}, {3, 7}   // vertical edges
        };
        
        for (int[] edge : edges) {
            Point p1 = points[edge[0]];
            Point p2 = points[edge[1]];
            if (!p1.visible() || !p2.visible()) continue;
            drawLine(g, p1.x(), p1.y(), p2.x(), p2.y(), color, thickness);
        }
    }
}
