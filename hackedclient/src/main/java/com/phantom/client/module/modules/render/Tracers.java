package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws lines from the screen centre to filtered entities. */
public final class Tracers extends Module {
    private final BooleanSetting players = bool("Players", true, "Trace players");
    private final BooleanSetting mobs = bool("Mobs", true, "Trace mobs");
    private final BooleanSetting items = bool("Items", false, "Trace dropped items");
    private final NumberSetting range = number("Range", 64.0, 8.0, 256.0, 1.0, "Maximum trace distance");
    private final NumberSetting thickness = wholeNumber("Thickness", 1, 1, 5, "Line thickness in pixels");
    private final ColorSetting playerColor = color("Player Color", 0xFF55E0FF, "Player tracer colour");
    private final ColorSetting mobColor = color("Mob Color", 0xFFFF7A5C, "Mob tracer colour");
    private final ColorSetting itemColor = color("Item Color", 0xFFFFD45E, "Item tracer colour");

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public Tracers() {
        super("Tracers", "Draws lines from the crosshair to entities", Category.RENDER);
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
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        double maxSq = range.getValue() * range.getValue();
        float centerX = width / 2.0F;
        float centerY = height / 2.0F;

        for (Entity entity : level.entitiesForRendering()) {
            if (!Esp.shouldRender(entity) || entity == Mc.player()) continue;
            if (entity.distanceToSqr(Mc.player()) > maxSq) continue;
            int color;
            if (entity instanceof Player) {
                if (!players.getValue()) continue;
                color = playerColor.getValue();
            } else if (entity instanceof ItemEntity) {
                if (!items.getValue()) continue;
                color = itemColor.getValue();
            } else if (entity instanceof Mob) {
                if (!mobs.getValue()) continue;
                color = mobColor.getValue();
            } else {
                continue;
            }
            Render3D.Point point = Render3D.project(entity.getBoundingBox().getCenter(), cameraPos, modelView, projection, width, height);
            if (point.visible()) {
                Render3D.drawLine(event.graphics(), centerX, centerY, point.x(), point.y(), color, thickness.getValue().intValue());
            }
        }
    }
}
