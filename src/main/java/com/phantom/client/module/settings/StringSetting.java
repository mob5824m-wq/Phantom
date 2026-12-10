package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A bounded free-text setting, used for values such as world seeds. */
public final class StringSetting extends Setting<String> {
    private final int maxLength;

    public StringSetting(String name, String value, int maxLength, String description) {
        super(name, description, value == null ? "" : value, value == null ? "" : value);
        this.maxLength = Math.max(1, maxLength);
        if (getValue().length() > this.maxLength) setValue(getValue().substring(0, this.maxLength));
    }

    public StringSetting(String name, String value, String description) {
        this(name, value, 128, description);
    }

    @Override
    protected String sanitize(String value) {
        if (value == null) return getValue();
        String clean = value.replace("\r", "").replace("\n", "");
        return clean.length() <= maxLength ? clean : clean.substring(0, maxLength);
    }

    public int maxLength() { return maxLength; }
    public boolean isBlank() { return getValue().isBlank(); }

    @Override
    public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) setValue(element.getAsString());
    }
}
