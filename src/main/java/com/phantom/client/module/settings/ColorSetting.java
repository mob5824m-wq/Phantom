package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** An ARGB colour setting (0xAARRGGBB). */
public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String name, int value, String description) {
        super(name, description, value, value);
    }

    @Override protected Integer sanitize(Integer value) { return value == null ? getValue() : value; }

    public int rgb() { return getValue() & 0xFFFFFF; }
    public int alpha() { return (getValue() >>> 24) & 0xFF; }
    public int red() { return (getValue() >> 16) & 0xFF; }
    public int green() { return (getValue() >> 8) & 0xFF; }
    public int blue() { return getValue() & 0xFF; }

    public void setComponents(int a, int r, int g, int b) {
        setValue(((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF));
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            setValue(element.getAsInt());
        }
    }
}
