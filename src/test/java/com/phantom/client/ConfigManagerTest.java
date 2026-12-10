package com.phantom.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.phantom.client.config.ConfigManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Filesystem-level tests for profile storage.
 *
 * <p>The module registry is empty in a plain JVM, so no live Minecraft instance is needed.</p>
 */
class ConfigManagerTest {

    @TempDir
    Path gameDirectory;

    @Test
    void fabricSettingsDoNotOverwriteNeoForgeSettings() throws IOException {
        ConfigManager neoForge = new ConfigManager(gameDirectory);
        neoForge.setClickGuiKey(0x42);
        neoForge.save();
        Path neoForgeFile = gameDirectory.resolve("phantom/client.json");
        String original = Files.readString(neoForgeFile);

        ConfigManager fabric = new ConfigManager(gameDirectory, "phantom-fabric");
        fabric.setClickGuiKey(0x43);
        fabric.save();
        assertEquals(original, Files.readString(neoForgeFile));

        ConfigManager reopened = new ConfigManager(gameDirectory, "phantom-fabric");
        reopened.load();
        assertEquals(0x43, reopened.getClickGuiKey());
    }

    @Test
    void createRenameAndDeleteProfiles() {
        ConfigManager manager = new ConfigManager(gameDirectory);
        Path profiles = gameDirectory.resolve("phantom").resolve("profiles");
        assertTrue(Files.isDirectory(profiles));

        manager.createProfile("Alpha");
        Path alpha = profiles.resolve("alpha.json");
        assertTrue(Files.isRegularFile(alpha), "profile names are normalised to lower case");
        assertTrue(manager.getProfiles().contains("alpha"));
        assertThrows(IllegalArgumentException.class, () -> manager.createProfile("alpha"));

        manager.renameProfile("alpha", "Beta");
        Path beta = profiles.resolve("beta.json");
        assertFalse(Files.exists(alpha));
        assertTrue(Files.isRegularFile(beta));
        assertFalse(manager.getProfiles().contains("alpha"));
        assertTrue(manager.getProfiles().contains("beta"));

        assertThrows(IllegalArgumentException.class, () -> manager.renameProfile("default", "other"));
        assertThrows(IllegalArgumentException.class, () -> manager.createProfile("bad name!"));

        manager.deleteProfile("beta");
        assertFalse(Files.exists(beta));
        assertThrows(IllegalArgumentException.class, () -> manager.deleteProfile("default"));
    }

    @Test
    void exportedProfileAndClientConfigCanBeImported() throws IOException {
        ConfigManager source = new ConfigManager(gameDirectory);
        source.setThemeColor(0xFF00AA00);
        source.setGuiScale(1.5f);
        source.setSoundsEnabled(false);
        source.createProfile("pack");
        source.setCurrentProfile("pack");
        source.save();

        Path exportDirectory = gameDirectory.resolve("phantom").resolve("profiles").resolve("exports");
        Path exported = exportDirectory.resolve("pack.json");
        source.exportProfile("pack", exported);
        assertTrue(Files.isRegularFile(exported));

        String importedName = source.importProfile(exported, "Restored");
        assertEquals("restored", importedName);
        assertTrue(Files.isRegularFile(gameDirectory.resolve("phantom").resolve("profiles").resolve("restored.json")));
        // Re-importing identical content is idempotent; a different profile under an
        // existing name is rejected.
        source.importProfile(exported, "pack");
        Path otherExport = exportDirectory.resolve("other.json");
        Files.writeString(otherExport, Files.readString(exported).replace("\"version\": 2", "\"version\": 1"));
        assertThrows(IllegalArgumentException.class, () -> source.importProfile(otherExport, "pack"));

        JsonObject exportedJson = readJson(exported);
        JsonObject importedJson = readJson(gameDirectory.resolve("phantom").resolve("profiles").resolve("restored.json"));
        assertEquals(exportedJson.getAsJsonObject("modules"), importedJson.getAsJsonObject("modules"));
        assertEquals(exportedJson.get("version"), importedJson.get("version"));

        ConfigManager reopened = new ConfigManager(gameDirectory);
        reopened.load();
        assertEquals("pack", reopened.getCurrentProfile());
        assertEquals(0xFF00AA00, reopened.getThemeColor());
        assertEquals(1.5f, reopened.getGuiScale(), 0.0001f);
        assertFalse(reopened.isSoundsEnabled());
    }

    @Test
    void clientJsonRoundTrip() throws IOException {
        ConfigManager manager = new ConfigManager(gameDirectory);
        manager.setThemeColor(0xFF112233);
        manager.setGuiScale(1.25f);
        manager.setSoundsEnabled(false);
        manager.setClickGuiKey(0x42);
        manager.setHudEditorKey(0x43);
        manager.setPanicKey(0x44);
        manager.setCurrentProfile("custom");
        manager.save();

        JsonObject json = readJson(gameDirectory.resolve("phantom").resolve("client.json"));
        assertEquals("custom", json.get("currentProfile").getAsString());
        assertEquals(0xFF112233, json.get("themeColor").getAsInt());
        assertEquals(1.25f, json.get("guiScale").getAsFloat(), 0.0001f);
        assertFalse(json.get("sounds").getAsBoolean());
        assertEquals(0x42, json.get("clickGuiKey").getAsInt());
        assertEquals(0x43, json.get("hudEditorKey").getAsInt());
        assertEquals(0x44, json.get("panicKey").getAsInt());

        ConfigManager reopened = new ConfigManager(gameDirectory);
        reopened.load();
        assertEquals("custom", reopened.getCurrentProfile());
        assertEquals(0xFF112233, reopened.getThemeColor());
        assertEquals(1.25f, reopened.getGuiScale(), 0.0001f);
        assertFalse(reopened.isSoundsEnabled());
        assertEquals(0x42, reopened.getClickGuiKey());
        assertEquals(0x43, reopened.getHudEditorKey());
        assertEquals(0x44, reopened.getPanicKey());
    }

    @Test
    void freshDefaultsMatchPhantomClientDefaults() {
        ConfigManager manager = new ConfigManager(gameDirectory);
        assertEquals(ConfigManager.DEFAULT_CLICK_GUI_KEY, manager.getClickGuiKey());
        assertEquals(ConfigManager.DEFAULT_HUD_EDITOR_KEY, manager.getHudEditorKey());
        assertEquals(ConfigManager.DEFAULT_PANIC_KEY, manager.getPanicKey());
    }

    @Test
    void legacyKeyDefaultsAreMigratedOnce() throws IOException {
        // A pre-versioning client.json with the very first release's swapped defaults:
        // 344 = RIGHT_SHIFT (was clickGuiKey), 345 = RIGHT_CONTROL (was hudEditorKey).
        Path file = gameDirectory.resolve("phantom").resolve("client.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"currentProfile\":\"default\",\"clickGuiKey\":344,\"hudEditorKey\":345}");

        ConfigManager manager = new ConfigManager(gameDirectory);
        manager.load();
        // The legacy pair maps to the current defaults (GUI on RIGHT_CONTROL, editor on RIGHT_SHIFT).
        assertEquals(ConfigManager.DEFAULT_CLICK_GUI_KEY, manager.getClickGuiKey());
        assertEquals(ConfigManager.DEFAULT_HUD_EDITOR_KEY, manager.getHudEditorKey());

        // The migrated file is stamped with the version, so the migration never runs again.
        JsonObject json = readJson(file);
        assertEquals(ConfigManager.CLIENT_CONFIG_VERSION, json.get("configVersion").getAsInt());
    }

    @Test
    void deliberateKeySwapsSurviveReloading() throws IOException {
        // A user who deliberately swapped the two keys must not be silently re-swapped
        // on every load (that used to happen because the migration ran unconditionally).
        ConfigManager manager = new ConfigManager(gameDirectory);
        manager.setClickGuiKey(ConfigManager.DEFAULT_HUD_EDITOR_KEY);
        manager.setHudEditorKey(ConfigManager.DEFAULT_CLICK_GUI_KEY);
        manager.save();

        ConfigManager reopened = new ConfigManager(gameDirectory);
        reopened.load();
        assertEquals(ConfigManager.DEFAULT_HUD_EDITOR_KEY, reopened.getClickGuiKey());
        assertEquals(ConfigManager.DEFAULT_CLICK_GUI_KEY, reopened.getHudEditorKey());
    }

    private static JsonObject readJson(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
