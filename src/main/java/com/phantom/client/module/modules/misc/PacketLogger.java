package com.phantom.client.module.modules.misc;

import com.phantom.client.event.events.PacketEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.module.settings.StringSetting;
import com.phantom.client.util.Mc;
import net.minecraft.network.protocol.Packet;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Logs packet traffic for debugging your own server/anticheat. This is a diagnostic tool
 * (no packet spoofing or mutation) — it reports what the client is sending/receiving.
 */
public final class PacketLogger extends Module {
    private final ModeSetting direction = mode("Direction", "Sent",
            new String[]{"Sent", "Received", "Both"}, "Which packet direction to log.");
    private final StringSetting filter = string("Filter", "",
            "Only log packet class names containing this text (blank = all).");
    private final BooleanSetting chat = bool("Chat", false,
            "Print matches to chat. Off logs to the game log only.");
    private final BooleanSetting verbose = bool("Verbose Fields", false,
            "Print readable packet fields (numbers/bools/enums/Vec3) per packet; implies per-packet mode.");
    private final BooleanSetting summary = bool("Summary", true,
            "Every summary interval, report per-packet counts instead of every packet.");
    private final NumberSetting interval = wholeNumber("Interval", 100, 20, 1200,
            "Ticks between summary dumps when Summary is on.");
    private final NumberSetting maxLines = wholeNumber("Max Lines", 12, 1, 60,
            "Maximum lines printed per summary dump.");

    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private int ticks;

    public PacketLogger() {
        super("PacketLogger", "Logs packet traffic for anticheat testing/debugging.", Category.MISC);
        listen(PacketEvent.class, this::onPacket);
    }

    private void onPacket(PacketEvent event) {
        if (PacketEvent.isBypass()) return;
        if (!matchesDirection(event.direction())) return;
        String name = event.packet().getClass().getSimpleName();
        String needle = filter.getValue().trim().toLowerCase(Locale.ROOT);
        if (!needle.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(needle)) return;

        if (verbose.getValue() || !summary.getValue()) {
            String label = directionLabel(event.direction()) + " " + name;
            if (verbose.getValue()) label += fields(event.packet());
            logLine(label);
            return;
        }
        counts.computeIfAbsent(directionLabel(event.direction()) + " " + name, k -> new AtomicInteger()).incrementAndGet();
    }

    @Override
    public void onTick() {
        if (!summary.getValue() || counts.isEmpty()) return;
        ticks++;
        if (ticks < interval.getValue().intValue()) return;
        ticks = 0;
        flushSummary();
    }

    @Override
    protected void onDisable() {
        flushSummary();
        ticks = 0;
    }

    private void flushSummary() {
        if (counts.isEmpty()) return;
        int limit = maxLines.getValue().intValue();
        int shown = 0;
        logLine("[PacketLogger] --- packet summary ---");
        for (Map.Entry<String, AtomicInteger> entry : counts.entrySet()) {
            if (shown++ >= limit) {
                logLine("[PacketLogger] ... (" + (counts.size() - limit) + " more)");
                break;
            }
            logLine("[PacketLogger] " + entry.getKey() + " x" + entry.getValue().get());
        }
        counts.clear();
    }

    private boolean matchesDirection(PacketEvent.Direction d) {
        return switch (direction.getValue()) {
            case "Received" -> d == PacketEvent.Direction.RECEIVED;
            case "Both" -> true;
            default -> d == PacketEvent.Direction.SENT;
        };
    }

    private static String directionLabel(PacketEvent.Direction d) {
        return d == PacketEvent.Direction.RECEIVED ? "IN " : "OUT";
    }

    /**
     * Best-effort readable field dump for anticheat testing: numeric/boolean/enum/Vec3 fields
     * across the packet class hierarchy. Strings, components, buffers and identities are not printed.
     */
    private static String fields(Packet<?> packet) {
        StringBuilder sb = new StringBuilder();
        int printed = 0;
        Class<?> type = packet.getClass();
        while (type != null && type != Object.class && printed < 24) {
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
                if (printed >= 24) break;
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                String fieldName = field.getName();
                Object value;
                try {
                    field.setAccessible(true);
                    value = field.get(packet);
                } catch (Exception e) { continue; }
                String rendered = renderValue(value);
                if (rendered == null) continue;
                if (printed == 0) sb.append(" {");
                if (printed > 0) sb.append(", ");
                sb.append(fieldName).append('=').append(rendered);
                printed++;
            }
            type = type.getSuperclass();
        }
        if (printed > 0) sb.append('}');
        return sb.toString();
    }

    /** Renders supported value kinds; returns null for anything we intentionally skip. */
    private static String renderValue(Object value) {
        if (value == null) return "null";
        if (value instanceof Number number) {
            if (value instanceof java.math.BigDecimal || value instanceof java.math.BigInteger) return value.toString();
            double d = number.doubleValue();
            // Round very noisy floats but keep integers exact.
            if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) return value.toString();
            return String.format(Locale.ROOT, "%.4f", d);
        }
        if (value instanceof Boolean) return value.toString();
        if (value instanceof Character) return "'" + value + "'";
        if (value instanceof Enum<?> e) return e.name();
        if (value.getClass().getName().equals("net.minecraft.world.phys.Vec3")) {
            try {
                double x = (double) value.getClass().getField("x").get(value);
                double y = (double) value.getClass().getField("y").get(value);
                double z = (double) value.getClass().getField("z").get(value);
                return String.format(Locale.ROOT, "(%.4f,%.4f,%.4f)", x, y, z);
            } catch (Exception e) { return value.getClass().getSimpleName(); }
        }
        return null;   // skip strings/components/identities/buffers/etc. for safety
    }

    private void logLine(String line) {
        if (chat.getValue()) {
            // Inbound packets arrive on the netty thread; chat must be touched on the main thread.
            net.minecraft.client.Minecraft.getInstance().execute(() -> Mc.message(line));
        } else {
            com.phantom.client.PhantomClient.LOGGER.info(line);
        }
    }
}
