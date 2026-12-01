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
import com.phantom.client.util.Render2D;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Highlights ore blocks through walls and optionally forces full brightness. */
public final class XRay extends Module {
    private static final TagKey<Block> COMMON_ORES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("c", "ores"));
    private final BooleanSetting fullbright = bool("Fullbright", true, "Temporarily raise the gamma setting");
    private final BooleanSetting corners = bool("Corners", false, "Draw corner accents");
    private final ModeSetting detection = mode("Detection", "Tags + Names",
            new String[]{"Tags + Names", "Tags", "Names"}, "How ore blocks are identified");
    private final NumberSetting radius = wholeNumber("Radius", 18, 4, 48, "Search radius in blocks");
    private final NumberSetting scanInterval = wholeNumber("Scan Interval", 10, 1, 100, "Ticks between world scans");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Outline thickness");
    private final ColorSetting color = color("Color", 0xFF62F2D0, "Ore outline colour");
    private final BooleanSetting showSeed = bool("Show Seed", true,
            "Show the active world seed from Seed Finder");

    private final List<BlockPos> ores = new ArrayList<>();
    private Vec3 cameraPos = Vec3.ZERO;
    private Matrix4f modelView = new Matrix4f();
    private Matrix4f projection = new Matrix4f();
    private boolean hasMatrices;
    private double previousGamma = 0.5;
    private boolean gammaSaved;
    private int ticks;

    public XRay() {
        super("XRay", "Reveals nearby ores through solid blocks", Category.WORLD);
    }

    @Override
    protected void onEnable() {
        ores.clear();
        hasMatrices = false;
        ticks = 0;
        if (fullbright.getValue() && Mc.mc() != null && !gammaSaved) {
            previousGamma = Mc.mc().options.gamma().get();
            Mc.mc().options.gamma().set(1.0);
            gammaSaved = true;
        }
    }

    @Override
    protected void onDisable() {
        ores.clear();
        hasMatrices = false;
        if (gammaSaved && Mc.mc() != null) {
            Mc.mc().options.gamma().set(previousGamma);
            gammaSaved = false;
        }
    }

    @Override
    public void onTick() {
        if (fullbright.getValue() && Mc.mc() != null && !gammaSaved) {
            previousGamma = Mc.mc().options.gamma().get();
            gammaSaved = true;
        }
        if (fullbright.getValue() && Mc.mc() != null) Mc.mc().options.gamma().set(1.0);
        if (!fullbright.getValue() && gammaSaved && Mc.mc() != null) {
            Mc.mc().options.gamma().set(previousGamma);
            gammaSaved = false;
        }
        if (++ticks < scanInterval.getValue().intValue()) return;
        ticks = 0;
        scan();
    }

    private void scan() {
        ClientLevel level = Mc.level();
        if (level == null || Mc.player() == null) return;
        ores.clear();
        BlockPos center = Mc.player().blockPosition();
        int r = radius.getValue().intValue();
        for (int x = center.getX() - r; x <= center.getX() + r; x++) {
            for (int y = Math.max(level.getMinBuildHeight(), center.getY() - r); y <= Math.min(level.getMaxBuildHeight() - 1, center.getY() + r); y++) {
                for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && isOre(state)) ores.add(pos);
                }
            }
        }
    }

    /** Uses vanilla/NeoForge ore tags and an optional registry-name fallback for modded ores. */
    private boolean isOre(BlockState state) {
        if (state == null || state.isAir()) return false;
        String selected = detection.getValue();
        boolean byTag = state.is(COMMON_ORES)
                || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.GOLD_ORES)
                || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES)
                || state.is(BlockTags.LAPIS_ORES) || state.is(BlockTags.REDSTONE_ORES);
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        boolean byName = path.contains("ore") || path.endsWith("_ore") || path.startsWith("ore_");
        return (!"Names".equals(selected) && byTag) || (!"Tags".equals(selected) && byName);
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
        if (event == null || !hasMatrices) return;
        if (showSeed.getValue()) {
            String label = SeedFinder.hasSeed()
                    ? "XRay - seed " + SeedFinder.activeSeed() + " (" + SeedFinder.seedSource() + ")"
                    : "XRay - seed unknown";
            int textWidth = Render2D.textWidth(label);
            Render2D.roundRect(event.graphics(), 6, 6, textWidth + 12, 18, 5, 0x990C0D15);
            Render2D.text(event.graphics(), label, 12, 10, color.getValue(), false);
        }
        if (ores.isEmpty()) return;
        int width = event.graphics().guiWidth();
        int height = event.graphics().guiHeight();
        for (BlockPos pos : ores) {
            Render3D.drawBox(event.graphics(), new net.minecraft.world.phys.AABB(pos).deflate(0.02),
                    cameraPos, modelView, projection, width, height, color.getValue(), corners.getValue(), thickness.getValue().intValue());
        }
    }
}
