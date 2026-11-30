package com.phantom.client.module.modules.world;

import com.phantom.client.event.events.Render2DEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.StringSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Render2D;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/**
 * Finds the world seed for XRay. Singleplayer/LAN seeds are read from the integrated
 * server; multiplayer servers never send their seed, so a known seed can be entered
 * manually in this module's settings.
 */
public final class SeedFinder extends Module {
    private static SeedFinder instance;

    private final BooleanSetting autoDetect = bool("Auto Detect", true,
            "Read the seed from the integrated singleplayer/LAN server");
    private final StringSetting manualSeed = string("Seed", "",
            "Known world seed; used on multiplayer servers");
    private final BooleanSetting overlay = bool("Overlay", true,
            "Show the active seed near the top of the screen");
    private final ColorSetting color = color("Color", 0xFFB78BFF, "Seed overlay colour");

    private long detectedSeed;
    private boolean detected;

    public SeedFinder() {
        super("Seed Finder", "Finds the world seed used by XRay", Category.WORLD);
        instance = this;
        onRender2DEvent(this::render);
    }

    @Override
    public void onTick() {
        if (!autoDetect.getValue()) {
            detected = false;
            return;
        }
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || server.getWorldData() == null) {
            detected = false;
            return;
        }
        long seed = server.getWorldData().worldGenOptions().seed();
        if (!detected || seed != detectedSeed) detectedSeed = seed;
        detected = true;
    }

    @Override
    protected void onDisable() { detected = false; }

    /** Active seed as text: manual entry wins, otherwise the detected singleplayer seed. */
    public static String activeSeed() {
        SeedFinder self = instance;
        if (self == null) return "";
        String manual = self.manualSeed.getValue();
        if (manual != null && !manual.isBlank()) return manual.trim();
        return self.detected ? Long.toString(self.detectedSeed) : "";
    }

    public static boolean hasSeed() { return !activeSeed().isEmpty(); }

    /** Where the active seed came from: Manual, Detected or Unknown. */
    public static String seedSource() {
        SeedFinder self = instance;
        if (self == null) return "Unknown";
        if (self.manualSeed != null && !self.manualSeed.isBlank()) return "Manual";
        return self.detected ? "Detected" : "Unknown";
    }

    private void render(Render2DEvent event) {
        if (!overlay.getValue() || event == null || Mc.mc().level == null || Mc.mc().player == null) return;
        String label = hasSeed() ? "Seed " + activeSeed() + " (" + seedSource() + ")"
                : "Seed unknown - enter a known seed in Seed Finder";
        int textWidth = Render2D.textWidth(label);
        int x = Math.max(6, event.graphics().guiWidth() - textWidth - 18);
        int y = 6;
        Render2D.roundRect(event.graphics(), x - 6, y - 4, textWidth + 12, 18, 5, 0x990C0D15);
        Render2D.text(event.graphics(), label, x, y, color.getValue(), false);
    }
}
