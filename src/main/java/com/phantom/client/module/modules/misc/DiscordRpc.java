package com.phantom.client.module.modules.misc;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Real local Rich Presence bridge: writes the current activity as JSON to
 * {@code <gameDir>/phantom/presence.json} for an external bridge/reader. It
 * never claims an IPC connection that was not actually established. An actual
 * Discord IPC update is only attempted when a supported Java Discord RPC
 * library is already on the classpath; detection and invocation are reflective
 * so this class compiles without any optional dependency.
 */
public final class DiscordRpc extends Module {
    private final BooleanSetting showDetails = bool("Show Details", true, "Write the current activity details");
    private final BooleanSetting showState = bool("Show State", true, "Write the current activity state");
    private final BooleanSetting tryIpc = bool("Optional IPC", true, "Update a Discord RPC library if one is installed");
    private final NumberSetting updateInterval = wholeNumber("Update Interval", 100, 20, 1200, "Ticks between presence writes");

    private static final String APPLICATION_ID = "1213462400000000000";
    private static final Gson GSON = new Gson();
    private final long startTime = System.currentTimeMillis() / 1000L;
    private int ticks = Integer.MAX_VALUE - 1;
    private boolean ipcInitialised;
    private boolean warned;

    public DiscordRpc() {
        super("Discord RPC", "Writes local Rich Presence state for a Discord bridge", Category.MISC);
    }

    @Override
    protected void onEnable() {
        ticks = Integer.MAX_VALUE - 1;
        ipcInitialised = false;
        warned = false;
    }

    @Override
    protected void onDisable() {
        try {
            Path file = presenceFile();
            if (file != null) Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // Best effort cleanup only.
        }
        ipcInitialised = false;
    }

    @Override
    public void onTick() {
        if (++ticks < updateInterval.getValue().intValue()) return;
        ticks = 0;
        if (Mc.mc() == null) return;
        JsonObject presence = new JsonObject();
        presence.addProperty("applicationId", APPLICATION_ID);
        presence.addProperty("details", showDetails.getValue() ? details() : "");
        presence.addProperty("state", showState.getValue() ? state() : "");
        presence.addProperty("startTime", startTime);
        presence.addProperty("timestamp", System.currentTimeMillis());
        presence.addProperty("largeImage", "minecraft");
        presence.addProperty("largeText", "Phantom Client");
        presence.addProperty("connected", false);
        try {
            Path file = presenceFile();
            if (file != null) Files.writeString(file, GSON.toJson(presence), StandardCharsets.UTF_8);
        } catch (IOException e) {
            if (!warned) {
                com.phantom.client.PhantomClient.LOGGER.warn("Could not write Discord presence file: {}", e.getMessage());
                warned = true;
            }
        }
        if (tryIpc.getValue()) tryIpc(presence);
    }

    private static Path presenceFile() {
        if (Mc.mc() == null || Mc.mc().gameDirectory == null) return null;
        Path dir = Mc.mc().gameDirectory.toPath().resolve("phantom");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            return null;
        }
        return dir.resolve("presence.json");
    }

    private static String details() {
        if (!Mc.inGame()) return "Main menu";
        return "Playing Minecraft";
    }

    private static String state() {
        if (!Mc.inGame() || Mc.player() == null) return "Idle";
        String dimension = Mc.resourcePath(Mc.level() == null ? null : Mc.level().dimension());
        if (dimension.isEmpty()) dimension = "Unknown";
        return "In " + dimension.replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    /** Reflective integration with the widely used net.arikia.dev.drpc library, if present. */
    private void tryIpc(JsonObject presence) {
        try {
            Class<?> rpc = Class.forName("net.arikia.dev.drpc.DiscordRPC");
            Class<?> richPresence = Class.forName("net.arikia.dev.drpc.DiscordRichPresence");
            if (!ipcInitialised) {
                Method init = findMethod(rpc, "discordInitialize", 3);
                if (init == null) throw new NoSuchMethodException("discordInitialize");
                init.invoke(null, APPLICATION_ID, null, true);
                ipcInitialised = true;
            }
            Object instance = richPresence.getConstructor().newInstance();
            setIfPresent(richPresence, instance, "details", presence.get("details").getAsString(), String.class);
            setIfPresent(richPresence, instance, "state", presence.get("state").getAsString(), String.class);
            setIfPresent(richPresence, instance, "startTimestamp", startTime, long.class);
            Method update = findMethod(rpc, "discordUpdatePresence", 1);
            if (update == null) throw new NoSuchMethodException("discordUpdatePresence");
            update.invoke(null, instance);
        } catch (ClassNotFoundException ignored) {
            if (!warned) {
                com.phantom.client.PhantomClient.LOGGER.info("No Discord RPC library on the classpath; using local presence.json bridge only.");
                warned = true;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                com.phantom.client.PhantomClient.LOGGER.warn("Discord IPC update skipped: {}", e.getMessage());
                warned = true;
            }
        }
    }

    private static void setIfPresent(Class<?> type, Object target, String name, Object value, Class<?> valueType) throws ReflectiveOperationException {
        Field field = type.getField(name);
        if (field.getType() == valueType || field.getType().isAssignableFrom(valueType)) field.set(target, value);
    }

    private static Method findMethod(Class<?> type, String name, int parameterCount) {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == parameterCount) return method;
        }
        return null;
    }
}
