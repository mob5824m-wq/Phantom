package com.phantom.client.module.modules.world;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.event.events.Render3DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.module.settings.StringSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import com.phantom.client.util.Render3D;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Highlights ore blocks through walls and optionally forces full brightness. */
public final class XRay extends Module {
    private static final TagKey<Block> COMMON_ORES = Mc.blockTag("c", "ores");
    private static final TagKey<Block> COAL_ORES = Mc.blockTag("minecraft", "coal_ores");
    private static final TagKey<Block> IRON_ORES = Mc.blockTag("minecraft", "iron_ores");
    private static final TagKey<Block> COPPER_ORES = Mc.blockTag("minecraft", "copper_ores");
    private static final TagKey<Block> GOLD_ORES = Mc.blockTag("minecraft", "gold_ores");
    private static final TagKey<Block> DIAMOND_ORES = Mc.blockTag("minecraft", "diamond_ores");
    private static final TagKey<Block> EMERALD_ORES = Mc.blockTag("minecraft", "emerald_ores");
    private static final TagKey<Block> LAPIS_ORES = Mc.blockTag("minecraft", "lapis_ores");
    private static final TagKey<Block> REDSTONE_ORES = Mc.blockTag("minecraft", "redstone_ores");
    private final BooleanSetting fullbright = bool("Fullbright", true, "Temporarily raise the gamma setting");
    private final ModeSetting detection = mode("Detection", "Tags + Names",
            new String[]{"Tags + Names", "Tags", "Names"}, "How ore blocks are identified");
    private final ModeSetting sort = mode("Sort By", "Distance",
            new String[]{"Distance", "Name", "Category"}, "Order to render highlighted blocks");
    private final StringSetting blockFilter = register(new StringSetting("Block Filter", "", 4096,
            "Click to open the block picker and choose exactly which ores are highlighted. Empty = all detected ores."));
    private final NumberSetting radius = wholeNumber("Radius", 18, 4, 48, "Search radius in blocks");
    private final NumberSetting scanInterval = wholeNumber("Scan Interval", 10, 1, 100, "Ticks between world scans");
    private final NumberSetting thickness = wholeNumber("Thickness", 2, 1, 5, "Outline thickness");
    private final ModeSetting colorMode = mode("Color Mode", "By Ore",
            new String[]{"By Ore", "Single"}, "Use a different outline colour per ore type, or one shared colour");
    private final ColorSetting color = color("Color", 0xFF62F2D0, "Shared outline colour when Color Mode is Single");
    private final ColorSetting diamondColor = color("Diamond Colour", 0xFF4FE3E3, "Outline colour for diamond ore");
    private final ColorSetting emeraldColor = color("Emerald Colour", 0xFF43E06A, "Outline colour for emerald ore");
    private final ColorSetting goldColor = color("Gold Colour", 0xFFFFD24A, "Outline colour for gold ore");
    private final ColorSetting ironColor = color("Iron Colour", 0xFFE0CDB8, "Outline colour for iron ore");
    private final ColorSetting copperColor = color("Copper Colour", 0xFFFF8A42, "Outline colour for copper ore");
    private final ColorSetting redstoneColor = color("Redstone Colour", 0xFFFF4D55, "Outline colour for redstone ore");
    private final ColorSetting lapisColor = color("Lapis Colour", 0xFF4D7BFF, "Outline colour for lapis ore");
    private final ColorSetting coalColor = color("Coal Colour", 0xFF9AA1B5, "Outline colour for coal ore");
    private final ColorSetting ancientColor = color("Ancient Debris Colour", 0xFFB269FF, "Outline colour for ancient debris and netherite scraps");
    private final ColorSetting otherColor = color("Other Colour", 0xFF62F2D0, "Outline colour for other detected ores (quartz, modded ores, etc.)");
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
            for (int y = Math.max(Mc.minBuildHeight(), center.getY() - r); y <= Math.min(Mc.maxBuildHeight() - 1, center.getY() + r); y++) {
                for (int z = center.getZ() - r; z <= center.getZ() + r; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && isOre(state) && matchesFilter(state)) ores.add(pos);
                }
            }
        }
        sortOres();
    }

    private boolean matchesFilter(BlockState state) {
        String filter = blockFilter.getValue();
        if (filter == null || filter.isBlank()) return true;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        String fullName = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(); // namespace:path
        String[] filters = filter.split(",");
        for (String f : filters) {
            String trimmed = f.trim().toLowerCase();
            if (trimmed.isEmpty()) continue;
            if (path.toLowerCase().contains(trimmed) || fullName.toLowerCase().contains(trimmed)) return true;
        }
        return false;
    }

    private void sortOres() {
        String sortMode = sort.getValue();
        if ("Name".equals(sortMode)) {
            ores.sort(Comparator.comparing(pos -> {
                ClientLevel level = Mc.level();
                if (level == null) return "";
                BlockState state = level.getBlockState(pos);
                return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            }));
        } else if ("Category".equals(sortMode)) {
            ores.sort(Comparator.comparing(pos -> {
                ClientLevel level = Mc.level();
                if (level == null) return 99;
                BlockState state = level.getBlockState(pos);
                String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                // Category priority: diamond > emerald > gold > iron > copper > redstone > lapis > coal > other
                if (path.contains("diamond")) return 0;
                if (path.contains("emerald")) return 1;
                if (path.contains("gold")) return 2;
                if (path.contains("iron")) return 3;
                if (path.contains("copper")) return 4;
                if (path.contains("redstone")) return 5;
                if (path.contains("lapis")) return 6;
                if (path.contains("coal")) return 7;
                if (path.contains("netherite") || path.contains("ancient")) return -1;
                return 99;
            }));
        } else { // Distance (default)
            ores.sort(Comparator.comparingDouble(pos -> {
                var player = Mc.player();
                return player == null ? 0 : player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            }));
        }
    }

    /** Uses vanilla/NeoForge ore tags and an optional registry-name fallback for modded ores. */
    private boolean isOre(BlockState state) {
        if (state == null || state.isAir()) return false;
        String selected = detection.getValue();
        boolean byTag = state.is(COMMON_ORES)
                || state.is(COAL_ORES) || state.is(IRON_ORES)
                || state.is(COPPER_ORES) || state.is(GOLD_ORES)
                || state.is(DIAMOND_ORES) || state.is(EMERALD_ORES)
                || state.is(LAPIS_ORES) || state.is(REDSTONE_ORES);
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        boolean byName = path.contains("ore") || path.endsWith("_ore") || path.startsWith("ore_");
        return (!"Names".equals(selected) && byTag) || (!"Tags".equals(selected) && byName);
    }

    /** Distinct outline colour per ore type, or the shared colour in Single mode. */
    private int colorFor(BlockState state) {
        if ("Single".equals(colorMode.getValue()) || state == null) return color.getValue();
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.contains("diamond")) return diamondColor.getValue();
        if (path.contains("emerald")) return emeraldColor.getValue();
        if (path.contains("ancient") || path.contains("netherite")) return ancientColor.getValue();
        if (path.contains("gold")) return goldColor.getValue();
        if (path.contains("iron")) return ironColor.getValue();
        if (path.contains("copper")) return copperColor.getValue();
        if (path.contains("redstone")) return redstoneColor.getValue();
        if (path.contains("lapis")) return lapisColor.getValue();
        if (path.contains("coal")) return coalColor.getValue();
        return otherColor.getValue();
    }

    @Override
    public void onRender3D(Render3DEvent event, float partialTick) {
        if (event == null || event.camera() == null || event.modelView() == null || event.projection() == null) return;
        // Update camera position to track player movement
        Vec3 pos = event.cameraPos();
        cameraPos = pos;
        // Update view matrices every frame so boxes move with player's view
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
        ClientLevel level = Mc.level();
        for (BlockPos pos : ores) {
            BlockState state = level == null ? null : level.getBlockState(pos);
            Render3D.drawBlockOutline(event.graphics(), new net.minecraft.world.phys.AABB(pos).deflate(0.02),
                    cameraPos, modelView, projection, width, height, colorFor(state), thickness.getValue().intValue());
        }
    }
}