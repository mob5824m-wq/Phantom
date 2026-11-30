package com.phantom.client.module.modules.render;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Map;

/** Outlines every nearby block entity that implements {@link Container}. */
public final class StorageEsp extends Module {
    private final BooleanSetting fill = bool("Fill", false, "Draw a translucent face over the container");
    private final BooleanSetting corners = bool("Corners", false, "Use corner accents instead of a full box");
    private final NumberSetting radius = wholeNumber("Chunk Radius", 3, 1, 8, "Chunks around the player to scan");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Line thickness in pixels");
    private final ColorSetting color = color("Color", 0xFF63D9A6, "Storage outline colour");

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public StorageEsp() {
        super("Storage ESP", "Outlines all nearby storage containers", Category.RENDER);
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
        int chunkRadius = radius.getValue().intValue();
        int centerX = Mc.player().getBlockX() >> 4;
        int centerZ = Mc.player().getBlockZ() >> 4;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        int outline = color.getValue();

        for (int cx = centerX - chunkRadius; cx <= centerX + chunkRadius; cx++) {
            for (int cz = centerZ - chunkRadius; cz <= centerZ + chunkRadius; cz++) {
                if (!(level.getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockEntity blockEntity = entry.getValue();
                    if (!(blockEntity instanceof Container) || blockEntity.isRemoved()) continue;
                    AABB box = new AABB(entry.getKey()).deflate(0.05);
                    if (fill.getValue()) {
                        float[] bounds = Render3D.screenBounds(box, cameraPos, modelView, projection, width, height);
                        if (bounds != null) {
                            event.graphics().fill((int) bounds[0], (int) bounds[1], (int) bounds[2], (int) bounds[3], Render2D.withAlpha(outline, 34));
                        }
                    }
                    Render3D.drawBox(event.graphics(), box, cameraPos, modelView, projection,
                            width, height, outline, corners.getValue(), thickness.getValue().intValue());
                }
            }
        }
    }
}
