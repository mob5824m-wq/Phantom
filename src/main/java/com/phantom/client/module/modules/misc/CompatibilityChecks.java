package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

import java.util.ArrayList;
import java.util.List;

/**
 * Performance/safety diagnostic: verifies runtime compatibility (Java, Minecraft version,
 * memory headroom, OS, renderer flags) and prints a checklist when enabled. Re-run by toggling.
 */
public final class CompatibilityChecks extends Module {
    public CompatibilityChecks() { super("CompatibilityChecks", "Check Java/Minecraft/memory compatibility and print a report.", Category.MISC); }

    @Override
    protected void onEnable() {
        for (String line : runChecks()) {
            PhantomClient.LOGGER.info("[CompatibilityChecks] {}", line);
            if (Mc.inGame()) Mc.message(line);
        }
    }

    /** Returns one result line per check: [OK]/[WARN]/[FAIL] + explanation. */
    public List<String> runChecks() {
        List<String> results = new ArrayList<>();

        int javaFeature = Runtime.version().feature();
        results.add((javaFeature >= 21 ? "[OK]" : "[FAIL]") + " Java version: " + System.getProperty("java.version")
                + " (need 21+; running feature " + javaFeature + ")");

        String mcVersion = minecraftVersion();
        boolean mcOk = mcVersion.startsWith("1.21") || mcVersion.startsWith("26.");
        results.add((mcOk ? "[OK]" : "[WARN]") + " Minecraft version: " + mcVersion
                + (mcOk ? "" : " (Phantom targets 1.21.x; unsupported lines are experimental)"));

        long maxMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        results.add((maxMb >= 512 ? "[OK]" : "[WARN]") + " Max heap: " + maxMb + "MB (recommend 1024MB+)");

        long totalMemory = totalPhysicalMemoryMb();
        if (totalMemory > 0) {
            results.add((totalMemory >= 4096 ? "[OK]" : "[WARN]") + " System RAM: " + totalMemory + "MB");
        }

        String os = System.getProperty("os.name", "unknown") + " / " + System.getProperty("os.arch", "unknown");
        results.add("[OK] OS: " + os);

        int conflicts = conflictingModules();
        results.add((conflicts == 0 ? "[OK]" : "[WARN]") + " Conflicting Phantom rendering modules enabled: " + conflicts);

        return results;
    }

    /** How many rendering modules that override vanilla visuals are currently enabled. */
    private int conflictingModules() {
        if (PhantomClient.MODULES == null) return 0;
        int count = 0;
        for (String name : new String[]{"FullBright", "XRay", "Chams", "Esp", "PlayerEsp", "MobEsp", "Tracers",
                "StorageEsp", "ChestEsp", "ItemEsp", "CaveFinder", "OreEsp", "SeedFinder"}) {
            var module = PhantomClient.MODULES.getModule(name);
            if (module != null && module.isEnabled()) count++;
        }
        return count;
    }

    private static String minecraftVersion() {
        try { return net.minecraft.SharedConstants.VERSION_STRING; }
        catch (Throwable t) { return "unknown"; }
    }

    private static long totalPhysicalMemoryMb() {
        try {
            // JDK-internal MXBean; guarded because it is not on every runtime.
            var os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            var method = os.getClass().getMethod("getTotalMemorySize");
            Object value = method.invoke(os);
            if (value instanceof Long bytes) return bytes / (1024L * 1024L);
        } catch (Throwable ignored) { }
        return -1;
    }
}
