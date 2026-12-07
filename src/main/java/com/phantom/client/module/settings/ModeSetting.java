package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Arrays;
import java.util.List;

/** A setting with a fixed list of valid string values. */
public final class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String value, String[] modes, String description) {
        super(name, description, initialMode(value, modes), initialMode(value, modes));
        this.modes = modes == null || modes.length == 0 ? List.of("") : List.copyOf(Arrays.asList(modes));
        if (!this.modes.contains(getValue())) setValue(this.modes.get(0));
    }

    /** The mode to start (and reset) at: the requested value if valid, else the first mode. */
    private static String initialMode(String value, String[] modes) {
        List<String> opts = modes == null || modes.length == 0 ? List.of("") : List.of(modes);
        return opts.contains(value) ? value : opts.get(0);
    }

    @Override protected String sanitize(String value) {
        return value != null && modes.contains(value) ? value : getValue();
    }

    public List<String> getModes() { return modes; }

    public void cycle(int direction) {
        int index = modes.indexOf(getValue());
        setValue(modes.get(Math.floorMod(index + direction, modes.size())));
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) setValue(element.getAsString());
    }
}
