package com.phantom.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ColorSetting;
import com.phantom.client.module.settings.KeybindSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.module.settings.StringSetting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** JSON round trips and sanitisation for the real setting implementations. */
class SettingTest {

    private Locale previousLocale;

    @BeforeEach
    void useDeterministicLocale() {
        previousLocale = Locale.getDefault();
        // Keep display formatting deterministic for assertions.
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(previousLocale);
    }

    @Test
    void numberSettingIsLocaleIndependent() {
        // A comma-decimal locale used to make Double.parseDouble(String.format(...)) throw.
        Locale.setDefault(Locale.GERMANY);
        NumberSetting setting = new NumberSetting("range", 1.0, 0.0, 10.0, 0.1, "desc");
        setting.setValue(3.25);
        assertEquals(3.3, setting.getValue(), 0.0001);
        setting.fromJson(new JsonPrimitive(2.5));
        assertEquals(2.5, setting.getValue(), 0.0001);
    }

    @Test
    void stringSettingRoundTripAndLengthLimit() {
        StringSetting original = new StringSetting("Seed", "-9223372036854775808", 24, "desc");
        assertEquals(original.toJson(), new JsonPrimitive("-9223372036854775808"));

        StringSetting restored = new StringSetting("Seed", "", 24, "desc");
        restored.fromJson(original.toJson());
        assertEquals("-9223372036854775808", restored.getValue());

        restored.setValue("a\nb".repeat(30));
        assertEquals(24, restored.getValue().length());
        assertFalse(restored.getValue().contains("\n"));
        assertTrue(restored.getValue().startsWith("abab"));

        restored.fromJson(JsonParser.parseString("{}"));
        assertEquals(24, restored.getValue().length(), "non-strings are ignored");
    }

    @Test
    void booleanSettingRoundTrip() {
        BooleanSetting original = new BooleanSetting("enabled", true, "desc");
        JsonElement json = original.toJson();
        assertTrue(json.getAsBoolean());

        BooleanSetting restored = new BooleanSetting("enabled", false, "desc");
        restored.fromJson(json);
        assertTrue(restored.getValue());
        assertEquals(json, restored.toJson());

        restored.fromJson(new JsonPrimitive(false));
        assertFalse(restored.getValue());
        restored.toggle();
        assertTrue(restored.getValue());

        // Non-primitive JSON is ignored rather than corrupting the value.
        restored.fromJson(JsonParser.parseString("{}"));
        assertTrue(restored.getValue());
    }

    @Test
    void numberSettingClampsAndRoundTrips() {
        NumberSetting original = new NumberSetting("range", 5.0, 0.0, 10.0, 0.5, "desc");

        original.setValue(100.0);
        assertEquals(10.0, original.getValue(), 0.0001);
        original.setValue(-100.0);
        assertEquals(0.0, original.getValue(), 0.0001);
        original.setValue(3.7);
        assertEquals(3.5, original.getValue(), 0.0001, "values snap to the increment");

        JsonElement json = original.toJson();
        NumberSetting restored = new NumberSetting("range", 0.0, 0.0, 10.0, 0.5, "desc");
        restored.fromJson(json);
        assertEquals(original.getValue(), restored.getValue(), 0.0001);
        assertEquals(json, restored.toJson());

        // Non-numeric JSON is ignored.
        restored.fromJson(new JsonPrimitive("oops"));
        assertEquals(original.getValue(), restored.getValue(), 0.0001);
    }

    @Test
    void numberSettingIntegerModeRoundTrips() {
        NumberSetting original = new NumberSetting("count", 3, 0, 10, 1, true, "desc");
        assertTrue(original.isInteger());

        original.setValue(4.7);
        assertEquals(5.0, original.getValue(), 0.0001);
        JsonElement json = original.toJson();
        assertEquals(5, json.getAsInt());

        NumberSetting restored = new NumberSetting("count", 0, 0, 10, 1, true, "desc");
        restored.fromJson(json);
        assertEquals(5.0, restored.getValue(), 0.0001);
        assertEquals(json, restored.toJson());
    }

    @Test
    void numberSettingNormalizedHandlesDegenerateRange() {
        // min == max must not produce NaN for GUI sliders.
        NumberSetting degenerate = new NumberSetting("flat", 5.0, 5.0, 5.0, 1.0, "desc");
        assertEquals(0.0F, degenerate.normalized(), 0.0001F);
        assertTrue(Float.isFinite(degenerate.normalized()));

        NumberSetting normal = new NumberSetting("range", 2.5, 0.0, 10.0, 0.1, "desc");
        assertEquals(0.25F, normal.normalized(), 0.0001F);
    }

    @Test
    void modeSettingRejectsInvalidValues() {
        ModeSetting original = new ModeSetting("mode", "fast", new String[]{"slow", "fast", "off"}, "desc");
        assertEquals("fast", original.getValue());

        JsonElement json = original.toJson();
        assertEquals(new JsonPrimitive("fast"), json);

        ModeSetting restored = new ModeSetting("mode", "slow", new String[]{"slow", "fast", "off"}, "desc");
        restored.fromJson(json);
        assertEquals("fast", restored.getValue());

        restored.fromJson(new JsonPrimitive("bogus"));
        assertEquals("fast", restored.getValue(), "invalid modes must be rejected");
        restored.cycle(1);
        assertEquals("off", restored.getValue());
    }

    @Test
    void colorSettingRoundTripsArgb() {
        ColorSetting original = new ColorSetting("color", 0xFF8B5CF6, "desc");
        original.setComponents(0x80, 0x12, 0x34, 0x56);
        assertEquals(0x80123456, original.getValue());

        JsonElement json = original.toJson();
        assertEquals(0x80123456, json.getAsInt());

        ColorSetting restored = new ColorSetting("color", 0, "desc");
        restored.fromJson(json);
        assertEquals(0x80123456, restored.getValue());
        assertEquals(0x80, restored.alpha());
        assertEquals(0x12, restored.red());
        assertEquals(0x34, restored.green());
        assertEquals(0x56, restored.blue());
        assertEquals(0x123456, restored.rgb());
        assertEquals(json, restored.toJson());
    }

    @Test
    void keybindSettingRoundTrips() {
        KeybindSetting original = new KeybindSetting("key", 42, "desc");
        assertTrue(original.isBound());

        JsonElement json = original.toJson();
        assertEquals(42, json.getAsInt());

        KeybindSetting restored = new KeybindSetting("key", -1, "desc");
        restored.fromJson(json);
        assertEquals(42, restored.getValue());
        assertTrue(restored.isBound());
        assertEquals(json, restored.toJson());

        restored.fromJson(new JsonPrimitive(-1));
        assertEquals(-1, restored.getValue());
        assertFalse(restored.isBound());
    }
}
