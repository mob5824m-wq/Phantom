package com.phantom.client.module.modules.world;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Finds exposed air pockets around the player and marks them on screen. */
public final class CaveFinder extends Module {
    private final NumberSetting radius = wholeNumber("Radius", 20, 5, 64, "Search radius in blocks");
    private final NumberSetting scanInterval = wholeNumber("Scan Interval", 20, 2, 200, "Ticks between scans");
    private final NumberSetting maxMarkers = wholeNumber("Max Markers", 150, 10, 500, "Maximum markers kept");
    private final NumberSetting markerSize = wholeNumber("Marker Size", 4, 1, 12, "Marker half-size in pixels");
    private final ColorSetting color = color("Color", 0xFF9C7BFF, "Marker colour");

    private final List<BlockPos> markers = new ArrayList<>();
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;
    private int ticks;

    public CaveFinder() {
        super("Cave Finder", "Scans for nearby caves and draws screen markers", Category.WORLD);
    }

    @Override
    protected void onEnable() { markers.clear(); hasMatrices = false; ticks = 0; }

    @Override
    protected void onDisable() { markers.clear(); hasMatrices = false; }

    @Override
    public void onTick() {
        if (++ticks < scanInterval.getValue().intValue()) return;
        ticks = 0;
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null) return;
        markers.clear();
        BlockPos center = Mc.player().blockPosition();
        int r = radius.getValue().intValue();
        int limit = maxMarkers.getValue().intValue();
        for (int x = center.getX() - r; x <= center.getX() + r && markers.size() < limit; x += 2) {
            for (int y = Math.max(level.getMinBuildHeight() + 1, center.getY() - r);
                 y <= Math.min(level.getMaxBuildHeight() - 2, center.getY() + r) && markers.size() < limit; y += 2) {
                for (int z = center.getZ() - r; z <= center.getZ() + r && markers.size() < limit; z += 2) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (isExposedCave(level, pos)) markers.add(pos);
                }
            }
        }
    }

    private static boolean isExposedCave(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir()) return false;
        int solid = 0;
        int air = 0;
        for (BlockPos around : new BlockPos[]{pos.north(), pos.south(), pos.east(), pos.west(), pos.above(), pos.below()}) {
            BlockState neighbour = level.getBlockState(around);
            if (neighbour.isAir()) air++;
            else if (!neighbour.getCollisionShape(level, around).isEmpty()) solid++;
        }
        return air >= 3 && solid >= 2;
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
        if (!hasMatrices || markers.isEmpty() || event == null) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        int half = markerSize.getValue().intValue();
        int line = Math.max(1, half / 3);
        for (BlockPos pos : markers) {
            Render3D.Point point = Render3D.project(Vec3.atCenterOf(pos), cameraPos, modelView, projection, width, height);
            if (!point.visible()) continue;
            int x = (int) point.x();
            int y = (int) point.y();
            event.graphics().fill(x - half, y - line, x + half, y + line, color.getValue());
            event.graphics().fill(x - line, y - half, x + line, y + half, color.getValue());
        }
    }
}
