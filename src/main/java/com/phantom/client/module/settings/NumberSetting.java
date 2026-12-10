package com.phantom.client.module.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/** A bounded numeric setting with a step increment used by GUI sliders. */
public final class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double increment;
    private final boolean integer;

    public NumberSetting(String name, double value, double min, double max, double increment, boolean integer, String description) {
        super(name, description, value, value);
        this.min = min;
        this.max = Math.max(min, max);
        this.increment = increment > 0 ? increment : 1.0;
        this.integer = integer;
    }

    public NumberSetting(String name, double value, double min, double max, double increment, String description) {
        this(name, value, min, max, increment, false, description);
    }

    @Override protected Double sanitize(Double value) {
        if (value == null || Double.isNaN(value)) return getValue();
        double result = Math.max(min, Math.min(max, value));
        if (integer) result = Math.round(result);
        else result = Math.round(result / increment) * increment;
        return Double.parseDouble(String.format(Locale.ROOT, "%.4f", result));
    }

    public double min() { return min; }
    public double max() { return max; }
    public double increment() { return increment; }
    public boolean isInteger() { return integer; }

    /** 0..1 slider position; 0 for degenerate ranges instead of NaN. */
    public float normalized() {
        double span = max - min;
        return span <= 0.0 ? 0.0F : (float) ((getValue() - min) / span);
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(getValue()); }

    @Override public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            setValue(element.getAsDouble());
        }
    }
}
