package com.phantom.client.gui.hud;

import com.phantom.client.util.Render2D;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

/** A movable, resizable HUD component. */
public abstract class HudElement {
    protected final String name;
    protected int x;
    protected int y;
    protected int width;
    protected int height;
    protected int color = 0xFF8B5CF6;
    protected float scale = 1.0F;
    protected float alpha = 1.0F;
    protected boolean enabled = true;

    protected HudElement(String name, int x, int y, int width, int height) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public abstract void render(GuiGraphics g, float partialTick);

    public void tick(float delta) {}

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getName() { return name; }
    public int getX() { return x; }
    public int getY() { return y; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getColor() { return color; }
    public float getScale() { return scale; }
    public float getAlpha() { return alpha; }
    public void setPosition(int x, int y) { this.x = Math.max(0, x); this.y = Math.max(0, y); }
    public void setSize(int width, int height) { this.width = Math.max(40, width); this.height = Math.max(16, height); }
    public void setColor(int color) { this.color = color; }
    public void setScale(float scale) { this.scale = Math.max(0.5F, Math.min(2.0F, scale)); }
    public void setAlpha(float alpha) { this.alpha = Math.max(0.0F, Math.min(1.0F, alpha)); }

    /** Applies this element's opacity to an ARGB colour (used for text and accents). */
    protected int tint(int argb) {
        int originalAlpha = (argb >>> 24) & 0xFF;
        int scaled = Math.max(0, Math.min(255, (int) Math.round(originalAlpha * alpha)));
        return Render2D.withAlpha(argb, scaled);
    }

    public boolean contains(int mouseX, int mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    public boolean resizeHandleContains(int mouseX, int mouseY) {
        return mouseX >= x + width - 9 && mouseX <= x + width + 2 && mouseY >= y + height - 9 && mouseY <= y + height + 2;
    }

    public void drawOutline(GuiGraphics g, boolean selected) {
        Render2D.roundOutline(g, x - 3, y - 3, width + 6, height + 6, 6, 1,
                selected ? 0xFFFFFFFF : Render2D.withAlpha(color, 170));
        if (selected) {
            g.fill(x + width - 7, y + height - 7, x + width + 1, y + height + 1, 0xFFFFFFFF);
            Render2D.text(g, name, x, y - 15, 0xFFFFFFFF, true);
        }
    }

    public void save(JsonObject json) {
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("width", width);
        json.addProperty("height", height);
        json.addProperty("color", color);
        json.addProperty("scale", scale);
        json.addProperty("alpha", alpha);
        json.addProperty("enabled", enabled);
    }

    public void load(JsonObject json) {
        if (json == null) return;
        setPosition(getInt(json, "x", x), getInt(json, "y", y));
        setSize(getInt(json, "width", width), getInt(json, "height", height));
        color = getInt(json, "color", color);
        // Route through the setters so corrupted profiles cannot bypass the clamps.
        setScale((float) getDouble(json, "scale", scale));
        setAlpha((float) getDouble(json, "alpha", alpha));
        enabled = getBool(json, "enabled", enabled);
    }

    protected static int getInt(JsonObject json, String key, int fallback) {
        try { return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : fallback; }
        catch (Exception e) { return fallback; }
    }
    protected static double getDouble(JsonObject json, String key, double fallback) {
        try { return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsDouble() : fallback; }
        catch (Exception e) { return fallback; }
    }
    protected static boolean getBool(JsonObject json, String key, boolean fallback) {
        try { return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : fallback; }
        catch (Exception e) { return fallback; }
    }
}
