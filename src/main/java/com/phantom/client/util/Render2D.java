package com.phantom.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Small 2D drawing toolkit used by the ClickGUI, HUD and visual modules. */
public final class Render2D {
    private Render2D() {}

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int mix(int from, int to, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int a = lerp((from >>> 24) & 0xFF, (to >>> 24) & 0xFF, t);
        int r = lerp((from >> 16) & 0xFF, (to >> 16) & 0xFF, t);
        int g = lerp((from >> 8) & 0xFF, (to >> 8) & 0xFF, t);
        int b = lerp(from & 0xFF, to & 0xFF, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp(int a, int b, float t) { return (int) (a + (b - a) * t); }

    /** Anti-aliased-looking rounded rectangle built from horizontal spans. */
    public static void roundRect(GuiGraphics g, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (r == 0) { g.fill(x, y, x + width, y + height, color); return; }
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = (int) Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            g.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            g.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }
        g.fill(x, y + r, x + width, y + height - r, color);
    }

    public static void roundOutline(GuiGraphics g, int x, int y, int width, int height, int radius, int thickness, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        int t = Math.max(1, thickness);
        for (int row = 0; row < r; row++) {
            double outer = r - row - 0.5;
            int outerInset = (int) Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - outer * outer)));
            double inner = Math.max(0.0, r - t - row - 0.5);
            int innerInset = (int) Math.floor(r - Math.sqrt(Math.max(0.0, r * r - inner * inner)));
            for (int i = outerInset; i < Math.max(outerInset + 1, innerInset + 1); i++) {
                g.fill(x + i, y + row, x + i + 1, y + row + 1, color);
                g.fill(x + width - i - 1, y + row, x + width - i, y + row + 1, color);
                g.fill(x + i, y + height - row - 1, x + i + 1, y + height - row, color);
                g.fill(x + width - i - 1, y + height - row - 1, x + width - i, y + height - row, color);
            }
        }
        g.fill(x + r, y, x + width - r, y + t, color);
        g.fill(x + r, y + height - t, x + width - r, y + height, color);
        g.fill(x, y + r, x + t, y + height - r, color);
        g.fill(x + width - t, y + r, x + width, y + height - r, color);
    }

    public static void verticalGradient(GuiGraphics g, int x, int y, int width, int height, int top, int bottom) {
        if (height <= 0) return;
        for (int row = 0; row < height; row++) {
            g.fill(x, y + row, x + width, y + row + 1, mix(top, bottom, row / (float) Math.max(1, height - 1)));
        }
    }

    public static void text(GuiGraphics g, String value, float x, float y, int color, boolean shadow) {
        if (value == null) return;
        g.drawString(Minecraft.getInstance().font, value, Math.round(x), Math.round(y), color, shadow);
    }

    public static void centeredText(GuiGraphics g, String value, float centerX, float y, int color, boolean shadow) {
        if (value == null) return;
        g.drawString(Minecraft.getInstance().font, value, Math.round(centerX - textWidth(value) / 2.0F), Math.round(y), color, shadow);
    }

    public static int textWidth(String value) {
        return value == null ? 0 : Minecraft.getInstance().font.width(value);
    }

    public static int textHeight() { return Minecraft.getInstance().font.lineHeight; }

    public static void horizontalLine(GuiGraphics g, int x, int y, int width, int color) {
        g.fill(x, y, x + width, y + 1, color);
    }

    public static boolean contains(int x, int y, int px, int py, int width, int height) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    /**
     * Draws a Phantom-styled tooltip. Vanilla's {@code renderTooltip} lost its simple
     * {@code (Font, Component, int, int)} overload after 1.21.5, so the ClickGUI uses this
     * instead — identical drawing primitives in every Minecraft version.
     */
    /** Multi-line, word-wrapped tooltip; returns silently on blank text. */
    public static void tooltip(GuiGraphics g, String text, int x, int y) {
        if (text == null || text.isEmpty()) return;
        int maxContent = 220;
        List<String> lines = wrap(text, maxContent);
        int innerWidth = 0;
        for (String line : lines) innerWidth = Math.max(innerWidth, textWidth(line));
        int width = innerWidth + 10;
        int lineHeight = textHeight() + 1;
        int height = lineHeight * lines.size() + 6;
        int screenWidth = g.guiWidth();
        int screenHeight = g.guiHeight();
        if (x + width > screenWidth) x = Math.max(0, screenWidth - width - 2);
        if (y + height > screenHeight) y = Math.max(0, screenHeight - height - 2);
        roundRect(g, x, y, width, height, 3, Render2D.withAlpha(0xFF0B0D14, 240));
        roundOutline(g, x, y, width, height, 3, 1, 0xFF3A3F55);
        int lineY = y + 4;
        for (String line : lines) {
            g.drawString(Minecraft.getInstance().font, line, x + 5, lineY, 0xFFE8EAF4, false);
            lineY += lineHeight;
        }
    }

    /** Greedy word-wrap to lines no wider than {@code maxWidth} pixels. */
    private static List<String> wrap(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\n", -1)) {
            String current = "";
            for (String word : paragraph.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (!current.isEmpty() && textWidth(candidate) > maxWidth) {
                    lines.add(current);
                    current = word;
                } else {
                    current = candidate;
                }
            }
            lines.add(current);
        }
        if (lines.isEmpty()) lines.add("");
        return lines;
    }
}
