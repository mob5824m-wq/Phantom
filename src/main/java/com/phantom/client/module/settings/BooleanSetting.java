package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A true/false setting. */
public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, boolean value, String description) {
        super(name, description, value, value);
    }

    @Override protected Boolean sanitize(Boolean value) { return Boolean.TRUE.equals(value); }

    public void toggle() { setValue(!getValue()); }

    @Override public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) setValue(element.getAsBoolean());
    }
}
