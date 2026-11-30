package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** A GLFW key code, -1 meaning unbound. */
public final class KeybindSetting extends Setting<Integer> {
    public KeybindSetting(String name, int value, String description) {
        super(name, description, value);
    }

    @Override protected Integer sanitize(Integer value) {
        return value == null ? getValue() : Math.max(-1, value);
    }

    /** User-facing name for this key. */
    public String displayName() {
        int key = getValue();
        if (key < 0) return "None";
        String name = InputConstants.getKey(key, 0).getDisplayName().getString();
        return name.isEmpty() ? "Key " + key : name;
    }

    public boolean isBound() { return getValue() >= 0 && getValue() != GLFW.GLFW_KEY_UNKNOWN; }

    @Override public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            setValue(element.getAsInt());
        }
    }
}
