package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.module.settings.StringSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import com.phantom.client.util.Render3D;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Convenience: session waypoints, single-player only. Nothing is shared with any server;
 * on multiplayer servers the module renders nothing. Add key saves the current position
 * under "Name"; Remove key drops the most recent waypoint.
 */
public final class SinglePlayerWaypoints extends Module {
    /** One saved spot. */
    public record Waypoint(String name, Vec3 pos) {}

    private final KeybindSetting addKey = keybindSetting("Add Key", GLFW.GLFW_KEY_B, "Save current position as a waypoint.");
    private final KeybindSetting removeKey = keybindSetting("Remove Key", GLFW.GLFW_KEY_X, "Remove the last waypoint.");
    private final StringSetting name = string("Name", "Waypoint", "Name for newly added waypoints.");
    private final ColorSetting color = color("Color", 0xFF62F2D0, "Waypoint colour.");

    private final List<Waypoint> waypoints = new ArrayList<>();
    private boolean addDown;
    private boolean removeDown;

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public SinglePlayerWaypoints() { super("SinglePlayerWaypoints", "Local waypoints in single-player worlds.", Category.RENDER); }

    /** Whether waypoints may be shown/added: only inside a local single-player world. */
    private boolean singlePlayer() {
        return Mc.inGame() && Mc.mc() != null && Mc.mc().hasSingleplayerServer();
    }

    public List<Waypoint> waypoints() { return new ArrayList<>(waypoints); }

    public void add(String wpName, Vec3 pos) {
        if (pos == null) return;
        String label = wpName == null || wpName.isBlank() ? "Waypoint" : wpName;
        waypoints.add(new Waypoint(label, pos));
    }

    public boolean removeLast() { return !waypoints.isEmpty() && waypoints.remove(waypoints.size() - 1) != null; }
    public void clear() { waypoints.clear(); }

    @Override
    protected void onDisable() { addDown = removeDown = false; }

    @Override
    public void onTick() {
        boolean addNow = Mc.isKeyDown(addKey.getValue());
        boolean removeNow = Mc.isKeyDown(removeKey.getValue());
        if (singlePlayer() && Mc.mc().screen == null) {
            if (addNow && !addDown) {
                Vec3 pos = Mc.player() == null ? null : Mc.player().position();
                if (pos != null) add(name.getValue(), pos);
            }
            if (removeNow && !removeDown) removeLast();
        }
        addDown = addNow;
        removeDown = removeNow;
    }

    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        cameraPos = event.cameraPos();
        modelView = new Matrix4f(event.modelView());
        projection = new Matrix4f(event.projection());
        hasMatrices = true;
    }

    @Override
    public void onRender2D(Render2DEvent event) {
        if (!hasMatrices || event == null || !singlePlayer() || waypoints.isEmpty()) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        int argb = color.getValue();
        for (Waypoint wp : waypoints) {
            Vec3 base = wp.pos();
            AABB box = new AABB(base.x - 0.5, base.y, base.z - 0.5, base.x + 0.5, base.y + 1.0, base.z + 0.5);
            Render3D.drawBox(event.graphics(), box, cameraPos, modelView, projection, width, height, argb, false, 1);
            Render3D.Point label = Render3D.project(base.add(0.0, 1.5, 0.0), cameraPos, modelView, projection, width, height);
            if (label.visible()) {
                String tag = wp.name() + " (" + Math.round(base.distanceTo(cameraPos)) + "m)";
                int half = Render2D.textWidth(tag) / 2;
                Render2D.text(event.graphics(), tag, label.x() - half, label.y(), argb, true);
            }
        }
    }
}
