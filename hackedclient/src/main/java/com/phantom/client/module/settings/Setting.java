package com.phantom.client.module.settings;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Base class for all persistent module settings. */
public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final List<Consumer<T>> listeners = new ArrayList<>();
    private T value;

    protected Setting(String name, String description, T value) {
        this.name = name;
        this.description = description == null ? "" : description;
        this.value = value;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public T getValue() { return value; }

    public void setValue(T value) {
        T sanitized = sanitize(value);
        if (sanitized == null || sanitized.equals(this.value)) return;
        this.value = sanitized;
        for (Consumer<T> listener : new ArrayList<>(listeners)) listener.accept(sanitized);
    }

    /** Rejects invalid values before they reach the setting. */
    protected abstract T sanitize(T value);

    public abstract JsonElement toJson();

    public abstract void fromJson(JsonElement element);

    public void addListener(Consumer<T> listener) {
        if (listener != null) listeners.add(listener);
    }

    @Override
    public String toString() {
        return name + ": " + value;
    }
}
