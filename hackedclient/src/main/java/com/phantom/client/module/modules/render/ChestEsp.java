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
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.joml.Matrix4f;

import java.util.Map;

/** Outlines chests, barrels and shulker boxes stored in nearby chunks. */
public final class ChestEsp extends Module {
    private final BooleanSetting chests = bool("Chests", true, "Outline chests and trapped chests");
    private final BooleanSetting barrels = bool("Barrels", true, "Outline barrels");
    private final BooleanSetting shulkers = bool("Shulker Boxes", true, "Outline shulker boxes");
    private final BooleanSetting corners = bool("Corners", true, "Draw corner accents");
    private final NumberSetting radius = wholeNumber("Chunk Radius", 2, 1, 8, "Chunks around the player to scan");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Line thickness in pixels");
    private final ColorSetting chestColor = color("Chest Color", 0xFFE8A54B, "Chest outline colour");
    private final ColorSetting otherColor = color("Other Color", 0xFF8CD1F0, "Barrel and shulker outline colour");

    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;

    public ChestEsp() {
        super("Chest ESP", "Shows nearby chests, barrels and shulker boxes", Category.RENDER);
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

        for (int cx = centerX - chunkRadius; cx <= centerX + chunkRadius; cx++) {
            for (int cz = centerZ - chunkRadius; cz <= centerZ + chunkRadius; cz++) {
                if (!(level.getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockEntity blockEntity = entry.getValue();
                    if (blockEntity == null || blockEntity.isRemoved()) continue;
                    int color;
                    if (blockEntity instanceof ChestBlockEntity) {
                        if (!chests.getValue()) continue;
                        color = chestColor.getValue();
                    } else if (blockEntity instanceof BarrelBlockEntity) {
                        if (!barrels.getValue()) continue;
                        color = otherColor.getValue();
                    } else if (blockEntity instanceof ShulkerBoxBlockEntity) {
                        if (!shulkers.getValue()) continue;
                        color = otherColor.getValue();
                    } else {
                        continue;
                    }
                    AABB box = new AABB(entry.getKey()).deflate(0.06);
                    Render3D.drawBox(event.graphics(), box, cameraPos, modelView, projection,
                            width, height, color, corners.getValue(), thickness.getValue().intValue());
                }
            }
        }
    }
}
