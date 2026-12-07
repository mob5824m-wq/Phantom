package com.phantom.client.module.modules.misc;

import com.phantom.client.PhantomClient;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Safety: write diagnostic crash logs for uncaught client exceptions. Files contain
 * Java/Minecraft/OS version, Phantom version, currently enabled modules and the stack
 * trace. Secrets (accounts, tokens, chat) are never included. Restores the previous
 * uncaught-exception handler when disabled.
 */
public final class CrashLogs extends Module {
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").withZone(ZoneId.systemDefault());

    private Thread.UncaughtExceptionHandler previousHandler;
    private volatile boolean active;

    public CrashLogs() { super("CrashLogs", "Write diagnostic logs for uncaught exceptions.", Category.MISC); }

    @Override
    protected void onEnable() {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        active = true;
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try { writeCrashLog(thread, throwable); }
            catch (Exception e) { PhantomClient.LOGGER.error("CrashLogs failed to write report", e); }
            // Chain to whatever was installed before (vanilla/NeoForge/Fabric crash handling).
            Thread.UncaughtExceptionHandler previous = previousHandler;
            if (previous != null) {
                try { previous.uncaughtException(thread, throwable); } catch (Throwable ignored) { }
            } else {
                throwable.printStackTrace();
            }
        });
    }

    @Override
    protected void onDisable() {
        active = false;
        if (previousHandler != null || Thread.getDefaultUncaughtExceptionHandler() != null) {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }
        previousHandler = null;
    }

    /** Write one report; returns the created file. */
    public Path writeCrashLog(Thread thread, Throwable throwable) throws Exception {
        MinecraftDirs dirs = MinecraftDirs.current();
        Path dir = dirs.gameDirectory().resolve("phantom").resolve("crash-logs");
        Files.createDirectories(dir);
        String stamp = STAMP.format(Instant.now());
        Path file = dir.resolve("crash-" + stamp + ".log");
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write("Phantom Crash Log\n");
            writer.write("=================\n");
            writer.write("Time: " + Instant.now() + "\n");
            writer.write("Phantom version: " + PhantomClient.VERSION + "\n");
            writer.write("Minecraft version: " + minecraftVersion() + "\n");
            writer.write("Java version: " + System.getProperty("java.version", "unknown") + "\n");
            writer.write("Java vendor: " + System.getProperty("java.vendor", "unknown") + "\n");
            writer.write("OS: " + System.getProperty("os.name", "unknown") + " "
                    + System.getProperty("os.version", "unknown") + " / " + System.getProperty("os.arch", "unknown") + "\n");
            writer.write("Thread: " + (thread == null ? "unknown" : thread.getName()) + "\n");
            writer.write("Enabled modules (" + enabledModules().size() + "):\n");
            for (String name : enabledModules()) writer.write("  - " + name + "\n");
            writer.write("\nException:\n");
            writer.write(String.valueOf(throwable) + "\n");
            writer.write("\nStack trace:\n");
            if (throwable != null) {
                for (StackTraceElement element : throwable.getStackTrace()) writer.write("\tat " + element + "\n");
                Throwable cause = throwable.getCause();
                while (cause != null) {
                    writer.write("\nCaused by: " + cause + "\n");
                    for (StackTraceElement element : cause.getStackTrace()) writer.write("\tat " + element + "\n");
                    cause = cause.getCause();
                }
            }
        }
        PhantomClient.LOGGER.info("Wrote crash log: {}", file);
        return file;
    }

    /** Enabled Phantom module names (no per-setting contents, no personal data). */
    private java.util.List<String> enabledModules() {
        java.util.List<String> names = new java.util.ArrayList<>();
        try {
            if (PhantomClient.MODULES != null) {
                for (Module module : PhantomClient.MODULES.getEnabledModules()) names.add(module.getName());
            }
        } catch (Throwable ignored) { }
        java.util.Collections.sort(names);
        return names;
    }

    private static String minecraftVersion() {
        try { return com.phantom.client.util.Mc.minecraftVersion(); } catch (Throwable t) { return "unknown"; }
    }

    /** Game directory resolution that works even when Minecraft itself is shutting down. */
    private record MinecraftDirs(Path gameDirectory) {
        static MinecraftDirs current() {
            try {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (mc != null && mc.gameDirectory != null) return new MinecraftDirs(mc.gameDirectory.toPath());
            } catch (Throwable ignored) { }
            String userHome = System.getProperty("user.dir", ".");
            return new MinecraftDirs(Path.of(userHome));
        }
    }
}
