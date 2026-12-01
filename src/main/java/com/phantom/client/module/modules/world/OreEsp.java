package com.phantom.client.module.modules.world;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Dedicated ore outline renderer with per-ore colours and tag filtering. */
public final class OreEsp extends Module {
    private static final TagKey<Block> COMMON_ORES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("c", "ores"));
    private final ModeSetting filter = mode("Filter", "All Ores", new String[]{"All Ores", "Coal", "Iron", "Copper", "Gold", "Diamond", "Emerald", "Lapis", "Redstone"},
            "Which ore tag to highlight");
    private final BooleanSetting corners = bool("Corners", true, "Draw corner accents");
    private final NumberSetting radius = wholeNumber("Radius", 16, 4, 48, "Search radius in blocks");
    private final NumberSetting scanInterval = wholeNumber("Scan Interval", 8, 1, 100, "Ticks between scans");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Outline thickness");
    private final ColorSetting defaultColor = color("Color", 0xFF66E8FF, "Default ore outline colour");
    private final ColorSetting diamondColor = color("Diamond", 0xFF55F2E0, "Diamond ore colour");
    private final ColorSetting goldColor = color("Gold", 0xFFFFD45E, "Gold ore colour");
    private final ColorSetting redstoneColor = color("Redstone", 0xFFFF5B5B, "Redstone ore colour");

    private final List<BlockPos> ores = new ArrayList<>();
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;
    private int ticks;

    public OreEsp() {
        super("Ore ESP", "Outlines ores with configurable colours", Category.WORLD);
    }

    @Override
    protected void onEnable() { ores.clear(); hasMatrices = false; ticks = 0; }

    @Override
    protected void onDisable() { ores.clear(); hasMatrices = false; }

    @Override
    public void onTick() {
        if (++ticks < scanInterval.getValue().intValue()) return;
        ticks = 0;
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null) return;
        ores.clear();
        BlockPos center = Mc.player().blockPosition();
        int r = radius.getValue().intValue();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int y = Math.max(level.getMinBuildHeight(), center.getY() - r);
                 y <= Math.min(level.getMaxBuildHeight() - 1, center.getY() + r); y++) {
                for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && matches(state)) ores.add(pos);
                }
            }
        }
    }

    private boolean matches(BlockState state) {
        String selected = filter.getValue();
        if ("All Ores".equals(selected) && state.is(COMMON_ORES)) return true;
        boolean matched = switch (selected) {
            case "Coal" -> state.is(BlockTags.COAL_ORES);
            case "Iron" -> state.is(BlockTags.IRON_ORES);
            case "Copper" -> state.is(BlockTags.COPPER_ORES);
            case "Gold" -> state.is(BlockTags.GOLD_ORES);
            case "Diamond" -> state.is(BlockTags.DIAMOND_ORES);
            case "Emerald" -> state.is(BlockTags.EMERALD_ORES);
            case "Lapis" -> state.is(BlockTags.LAPIS_ORES);
            case "Redstone" -> state.is(BlockTags.REDSTONE_ORES);
            default -> false;
        };
        if (matched) return true;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.contains("ore") && ("All Ores".equals(selected) || path.contains(selected.toLowerCase()));
    }

    private int colorFor(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.contains("diamond")) return diamondColor.getValue();
        if (path.contains("gold")) return goldColor.getValue();
        if (path.contains("redstone")) return redstoneColor.getValue();
        return defaultColor.getValue();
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
        if (!hasMatrices || ores.isEmpty() || event == null || Mc.level() == null) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        for (BlockPos pos : ores) {
            BlockState state = Mc.level().getBlockState(pos);
            Render3D.drawBox(event.graphics(), new AABB(pos).deflate(0.02), cameraPos, modelView, projection,
                    width, height, colorFor(state), corners.getValue(), thickness.getValue().intValue());
        }
    }
}
