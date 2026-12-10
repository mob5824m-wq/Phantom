package com.phantom.client.config;

import com.google.gson.*;
import com.phantom.client.PhantomClient;
import com.phantom.client.module.Module;
import com.phantom.client.module.ModuleManager;
import com.phantom.client.module.settings.Setting;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JSON profile storage. Everything that should survive a session lives either
 * in the active profile or in client.json (profile selection and theme).
 */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final String DEFAULT_PROFILE = "default";
    public static final int PROFILE_VERSION = 2;

    /** Legacy module keys (already normalised) mapped to their current names. */
    private static final Map<String, String> LEGACY_MODULE_NAMES = Map.of(
            ModuleManager.normalize("Armor HUD"), "ArmorHUD",
            ModuleManager.normalize("Potion HUD"), "PotionHUD",
            ModuleManager.normalize("Fullbright"), "FullBright",
            ModuleManager.normalize("Target HUD"), "TargetHud",
            ModuleManager.normalize("ClickGUI"), "ClickGuiModule",
            ModuleManager.normalize("HUD Editor"), "HudEditorModule"
    );

    private final Path directory;
    private final Path profilesDirectory;
    private String currentProfile = DEFAULT_PROFILE;
    private int themeColor = 0xFF8B5CF6;
    private float guiScale = 1.0f;
    private boolean soundsEnabled = true;
    /** Schema version of client.json; bumped when legacy migrations must run once. */
    public static final int CLIENT_CONFIG_VERSION = 2;
    /** Matches the defaults documented in {@link PhantomClient}. */
    public static final int DEFAULT_CLICK_GUI_KEY = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL;
    public static final int DEFAULT_HUD_EDITOR_KEY = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT;
    public static final int DEFAULT_PANIC_KEY = org.lwjgl.glfw.GLFW.GLFW_KEY_INSERT;
    /** The very first release shipped the GUI and HUD-editor keys swapped. */
    private static final int LEGACY_CLICK_GUI_KEY = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT;
    private static final int LEGACY_HUD_EDITOR_KEY = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL;
    private int clickGuiKey = DEFAULT_CLICK_GUI_KEY;
    private int hudEditorKey = DEFAULT_HUD_EDITOR_KEY;
    private int panicKey = DEFAULT_PANIC_KEY;
    private long lastSave;
    /** Set by {@link #saveSoon()} when a save had to be deferred. */
    private boolean dirty;
    /** True while a profile is being applied; suppresses intermediate saves/toasts. */
    private boolean loading;

    public ConfigManager(Path gameDirectory) {
        this(gameDirectory, "phantom");
    }

    public ConfigManager(Path gameDirectory, String directoryName) {
        this.directory = gameDirectory.resolve(directoryName);
        this.profilesDirectory = directory.resolve("profiles");
        try {
            Files.createDirectories(profilesDirectory);
        } catch (IOException e) {
            PhantomClient.LOGGER.error("Could not create Phantom config directory", e);
        }
    }

    public void load() {
        loadClientConfig();
        loadProfile(currentProfile);
    }

    public void save() {
        saveProfile(currentProfile);
        saveClientConfig();
        lastSave = System.currentTimeMillis();
        dirty = false;
    }

    /** Debounced save used by module toggles and GUI edits. */
    public void saveSoon() {
        if (loading) return;
        if (System.currentTimeMillis() - lastSave > 1500L) {
            save();
        } else {
            dirty = true; // too soon after the last write; retried by flushSoon()
        }
    }

    /** Retries a deferred save; called once per client tick so debounced saves are never lost. */
    public void flushSoon() {
        if (dirty && !loading && System.currentTimeMillis() - lastSave > 1500L) save();
    }

    /** True while profile data is still being applied to modules and GUIs. */
    public boolean isLoading() { return loading; }

    private void loadClientConfig() {
        Path file = directory.resolve("client.json");
        if (!Files.isRegularFile(file)) return;
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            if (json == null) return;
            currentProfile = readString(json, "currentProfile", DEFAULT_PROFILE);
            if (!currentProfile.matches("[a-zA-Z0-9_-]+")) currentProfile = DEFAULT_PROFILE;
            themeColor = readInt(json, "themeColor", themeColor);
            guiScale = (float) readDouble(json, "guiScale", guiScale);
            soundsEnabled = readBool(json, "sounds", true);
            clickGuiKey = readInt(json, "clickGuiKey", DEFAULT_CLICK_GUI_KEY);
            hudEditorKey = readInt(json, "hudEditorKey", DEFAULT_HUD_EDITOR_KEY);
            panicKey = readInt(json, "panicKey", DEFAULT_PANIC_KEY);
            // One-time migration for files written before the version marker existed: the
            // first release shipped the GUI and HUD-editor keys swapped. Files saved by the
            // current version carry "configVersion", so deliberate key swaps survive reloads.
            int configVersion = readInt(json, "configVersion", 1);
            if (configVersion < CLIENT_CONFIG_VERSION
                    && clickGuiKey == LEGACY_CLICK_GUI_KEY && hudEditorKey == LEGACY_HUD_EDITOR_KEY) {
                clickGuiKey = DEFAULT_CLICK_GUI_KEY;
                hudEditorKey = DEFAULT_HUD_EDITOR_KEY;
                // Persist the version stamp immediately so the migration only runs once.
                saveClientConfig();
            }
        } catch (Exception e) {
            PhantomClient.LOGGER.error("Could not read client.json", e);
        }
    }

    private void saveClientConfig() {
        JsonObject json = new JsonObject();
        json.addProperty("configVersion", CLIENT_CONFIG_VERSION);
        json.addProperty("currentProfile", currentProfile);
        json.addProperty("themeColor", themeColor);
        json.addProperty("guiScale", guiScale);
        json.addProperty("sounds", soundsEnabled);
        json.addProperty("clickGuiKey", clickGuiKey);
        json.addProperty("hudEditorKey", hudEditorKey);
        json.addProperty("panicKey", panicKey);
        writeJson(directory.resolve("client.json"), json);
    }

    public void loadProfile(String profile) {
        if (!profile.matches("[a-zA-Z0-9_-]+")) return;
        this.currentProfile = profile;
        loading = true;
        try {
            Path file = profileFile(profile);
            if (!Files.isRegularFile(file)) {
                PhantomClient.LOGGER.info("Creating new configuration profile '{}'", profile);
                return;
            }
            try (Reader reader = Files.newBufferedReader(file)) {
                JsonObject root = GSON.fromJson(reader, JsonObject.class);
                if (root == null) return;
                if (migrate(root)) {
                    PhantomClient.LOGGER.info("Migrated Phantom profile '{}' to schema version {}", profile, PROFILE_VERSION);
                }
                applyModules(root.getAsJsonObject("modules"));
                if (root.has("hud") && PhantomClient.hud() != null) PhantomClient.hud().loadLayout(root.getAsJsonObject("hud"));
                if (root.has("clickgui") && PhantomClient.clickGui() != null) PhantomClient.clickGui().loadState(root.getAsJsonObject("clickgui"));
            }
        } catch (Exception e) {
            PhantomClient.LOGGER.error("Could not load profile '{}'", profile, e);
        } finally {
            loading = false;
        }
    }

    public void saveProfile(String profile) {
        if (!profile.matches("[a-zA-Z0-9_-]+")) return;
        writeJson(profileFile(profile), buildProfileJson());
    }

    /** Serialises the complete current state of every module plus GUI layout. */
    private JsonObject buildProfileJson() {
        JsonObject root = new JsonObject();
        JsonObject modules = new JsonObject();
        for (Module module : PhantomClient.MODULES.getModules()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("enabled", module.isEnabled());
            entry.addProperty("visible", module.isVisible());
            entry.addProperty("drawn", module.isDrawn());
            entry.addProperty("keybind", module.getKeybind());
            JsonObject settings = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                try { settings.add(setting.getName(), setting.toJson()); }
                catch (Exception e) { PhantomClient.LOGGER.warn("Could not serialise setting {}", setting.getName(), e); }
            }
            entry.add("settings", settings);
            modules.add(module.getName(), entry);
        }
        root.add("modules", modules);
        root.addProperty("version", PROFILE_VERSION);
        root.addProperty("saved", System.currentTimeMillis());

        if (PhantomClient.hud() != null) {
            JsonObject hud = new JsonObject();
            PhantomClient.hud().saveLayout(hud);
            root.add("hud", hud);
        }
        if (PhantomClient.clickGui() != null) {
            JsonObject gui = new JsonObject();
            PhantomClient.clickGui().saveState(gui);
            root.add("clickgui", gui);
        }
        return root;
    }

    /** Applies profile data, resolving module and setting names case-insensitively. */
    private void applyModules(JsonObject modules) {
        if (modules == null) return;
        for (Map.Entry<String, JsonElement> entry : modules.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            Module module = PhantomClient.MODULES.getModule(entry.getKey());
            if (module == null) continue;
            JsonObject data = entry.getValue().getAsJsonObject();
            JsonObject settings = data.getAsJsonObject("settings");

            // Legacy files kept these flags in "settings"; newer ones keep them on the entry.
            module.setVisible(readBool(data, "visible", readBool(settings, "visible", true)));
            module.setDrawn(readBool(data, "drawn", readBool(settings, "drawn", true)));
            if (data.has("keybind") || (settings != null && settings.has("keybind"))) {
                module.setKeybind(readInt(data, "keybind", readInt(settings, "keybind", -1)));
            }

            if (settings != null) {
                for (Setting<?> setting : module.getSettings()) {
                    JsonElement value = settings.get(setting.getName());
                    if (value == null) {
                        String wanted = ModuleManager.normalize(setting.getName());
                        for (Map.Entry<String, JsonElement> candidate : settings.entrySet()) {
                            if (ModuleManager.normalize(candidate.getKey()).equals(wanted)) {
                                value = candidate.getValue();
                                break;
                            }
                        }
                    }
                    if (value != null) {
                        try { setting.fromJson(value); }
                        catch (Exception e) { PhantomClient.LOGGER.warn("Invalid value for {}", setting.getName()); }
                    }
                }
            }
            module.setEnabled(readBool(data, "enabled", readBool(settings, "enabled", false)));
        }
    }

    /**
     * Rewrites legacy module keys to their current names, normalises every key and
     * stamps the schema version. Returns true when something was migrated.
     */
    private boolean migrate(JsonObject root) {
        int version = readInt(root, "version", 0);
        boolean oldVersion = version < PROFILE_VERSION;
        boolean changed = oldVersion;
        JsonObject modules = root.getAsJsonObject("modules");
        if (modules == null) {
            if (oldVersion) root.addProperty("version", PROFILE_VERSION);
            return changed;
        }

        JsonObject migrated = new JsonObject();
        // Pass 0 handles already-current keys, pass 1 handles legacy aliases, so a
        // current key always wins if both spellings exist in the same file.
        for (int pass = 0; pass < 2; pass++) {
            for (Map.Entry<String, JsonElement> entry : modules.entrySet()) {
                String normalised = ModuleManager.normalize(entry.getKey());
                String legacy = LEGACY_MODULE_NAMES.get(normalised);
                // A current spelling that merely normalises to a legacy key is not a migration.
                Module matched = legacy == null ? null : PhantomClient.MODULES.getModule(normalised);
                boolean isAlias = legacy != null
                        && (matched == null || !normalised.equals(ModuleManager.normalize(matched.getName())));
                if ((pass == 0) == isAlias) continue;
                if (isAlias) {
                    normalised = ModuleManager.normalize(legacy);
                    changed = true;
                }
                JsonElement value = entry.getValue();
                JsonElement existing = migrated.get(normalised);
                if (existing == null) {
                    migrated.add(normalised, value.deepCopy());
                } else if (existing.isJsonObject() && value.isJsonObject()) {
                    mergeMissing(existing.getAsJsonObject(), value.getAsJsonObject());
                }
            }
        }
        root.add("modules", migrated);
        if (oldVersion) root.addProperty("version", PROFILE_VERSION);
        return changed;
    }

    /** Fills in values missing from the primary entry without overwriting matches. */
    private static void mergeMissing(JsonObject target, JsonObject source) {
        for (Map.Entry<String, JsonElement> entry : source.entrySet()) {
            if (!target.has(entry.getKey())) {
                target.add(entry.getKey(), entry.getValue().deepCopy());
            } else if ("settings".equals(entry.getKey())
                    && target.get(entry.getKey()).isJsonObject() && entry.getValue().isJsonObject()) {
                JsonObject targetSettings = target.getAsJsonObject(entry.getKey());
                for (Map.Entry<String, JsonElement> setting : entry.getValue().getAsJsonObject().entrySet()) {
                    if (!targetSettings.has(setting.getKey())) {
                        targetSettings.add(setting.getKey(), setting.getValue().deepCopy());
                    }
                }
            }
        }
    }

    private Path profileFile(String profile) {
        return profilesDirectory.resolve(profile + ".json");
    }

    /** Returns true when the JSON was written; callers that need errors throw. */
    private static boolean writeJson(Path file, JsonObject json) {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp)) { GSON.toJson(json, writer); }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            // Some filesystems do not support atomic moves.
            try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            try (Writer writer = Files.newBufferedWriter(file)) { GSON.toJson(json, writer); return true; }
            catch (IOException ex) { PhantomClient.LOGGER.error("Could not write {}", file, ex); return false; }
        }
    }

    /** Writes a complete profile to an arbitrary location without switching profiles. */
    public void exportProfile(String profile, Path target) {
        if (target == null) throw new IllegalArgumentException("Export target must not be null");
        String clean = validate(profile);
        Path destination = target.toAbsolutePath().normalize();
        Path parent = destination.getParent();
        try {
            if (parent != null) Files.createDirectories(parent);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create export directory for " + destination, e);
        }

        JsonObject root;
        Path source = profileFile(clean);
        if (Files.isRegularFile(source)) {
            try (Reader reader = Files.newBufferedReader(source)) {
                root = GSON.fromJson(reader, JsonObject.class);
            } catch (Exception e) {
                throw new IllegalStateException("Could not read profile '" + clean + "' for export", e);
            }
            if (root == null) throw new IllegalStateException("Profile '" + clean + "' contains invalid JSON");
            migrate(root); // exported files always use the current schema
        } else {
            root = buildProfileJson();
        }
        if (!writeJson(destination, root)) {
            throw new IllegalStateException("Could not export profile '" + clean + "' to " + destination);
        }
    }

    /** Imports a profile under a new name without switching to it. */
    public String importProfile(Path source, String newName) {
        if (source == null) throw new IllegalArgumentException("Import source must not be null");
        String clean = validate(newName);
        if (!Files.isRegularFile(source)) throw new IllegalStateException("Profile file not found: " + source);

        JsonObject root;
        try (Reader reader = Files.newBufferedReader(source)) {
            root = GSON.fromJson(reader, JsonObject.class);
        } catch (Exception e) {
            throw new IllegalStateException("Could not read profile from " + source, e);
        }
        if (root == null) throw new IllegalStateException("Invalid profile JSON in " + source);

        Path destination = profileFile(clean);
        if (Files.exists(destination)) {
            JsonObject existing = null;
            try (Reader reader = Files.newBufferedReader(destination)) {
                existing = GSON.fromJson(reader, JsonObject.class);
            } catch (Exception ignored) { }
            if (existing == null || !existing.equals(root)) {
                throw new IllegalArgumentException("Profile already exists: " + clean);
            }
        }
        try { Files.createDirectories(profilesDirectory); }
        catch (IOException e) { throw new IllegalStateException("Could not create profile directory", e); }
        if (!writeJson(destination, root)) {
            throw new IllegalStateException("Could not import profile to " + destination);
        }
        return clean;
    }

    public List<String> getProfiles() {
        List<String> result = new ArrayList<>();
        try (var stream = Files.list(profilesDirectory)) {
            stream.filter(Files::isRegularFile)
                  .map(p -> p.getFileName().toString())
                  .filter(n -> n.endsWith(".json"))
                  .map(n -> n.substring(0, n.length() - 5))
                  .sorted(String.CASE_INSENSITIVE_ORDER)
                  .forEach(result::add);
        } catch (IOException e) {
            PhantomClient.LOGGER.error("Could not list profiles", e);
        }
        if (!result.contains(DEFAULT_PROFILE)) result.add(0, DEFAULT_PROFILE);
        return result;
    }

    public void createProfile(String name) {
        String clean = validate(name);
        if (profileExists(clean)) throw new IllegalArgumentException("Profile already exists: " + clean);
        saveProfile(clean);
    }

    public void deleteProfile(String name) {
        String clean = validate(name);
        if (DEFAULT_PROFILE.equals(clean)) throw new IllegalArgumentException("The default profile cannot be deleted");
        try { Files.deleteIfExists(profileFile(clean)); }
        catch (IOException e) { throw new IllegalStateException("Could not delete profile", e); }
        if (currentProfile.equals(clean)) setCurrentProfile(DEFAULT_PROFILE);
    }

    public void renameProfile(String from, String to) {
        String oldName = validate(from);
        String newName = validate(to);
        if (DEFAULT_PROFILE.equals(oldName)) throw new IllegalArgumentException("The default profile cannot be renamed");
        try {
            Files.move(profileFile(oldName), profileFile(newName));
            if (currentProfile.equals(oldName)) currentProfile = newName;
            saveClientConfig();
        } catch (IOException e) { throw new IllegalStateException("Could not rename profile", e); }
    }

    public void setCurrentProfile(String profile) {
        String clean = validate(profile);
        save();
        currentProfile = clean;
        loadProfile(clean);
        saveClientConfig();
    }

    private static String validate(String name) {
        if (name == null || !name.matches("[a-zA-Z0-9_-]+")) {
            throw new IllegalArgumentException("Profile names may only contain letters, digits, '_' and '-'");
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private boolean profileExists(String name) { return Files.isRegularFile(profileFile(name)); }

    public String getCurrentProfile() { return currentProfile; }
    public Path getDirectory() { return directory; }
    public int getThemeColor() { return themeColor; }
    public void setThemeColor(int themeColor) { this.themeColor = themeColor; saveSoon(); }
    public float getGuiScale() { return guiScale; }
    public void setGuiScale(float guiScale) { this.guiScale = Math.max(0.5f, Math.min(2.0f, guiScale)); saveSoon(); }
    public boolean isSoundsEnabled() { return soundsEnabled; }
    public void setSoundsEnabled(boolean soundsEnabled) { this.soundsEnabled = soundsEnabled; saveSoon(); }
    public int getClickGuiKey() { return clickGuiKey; }
    public void setClickGuiKey(int key) { this.clickGuiKey = key; PhantomClient.clickGuiKey = key; saveSoon(); }
    public int getHudEditorKey() { return hudEditorKey; }
    public void setHudEditorKey(int key) { this.hudEditorKey = key; PhantomClient.hudEditorKey = key; saveSoon(); }
    public int getPanicKey() { return panicKey; }
    public void setPanicKey(int key) { this.panicKey = key; PhantomClient.panicKey = key; saveSoon(); }

    private static String readString(JsonObject json, String key, String fallback) {
        try { return json != null && json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback; }
        catch (Exception e) { return fallback; }
    }
    private static int readInt(JsonObject json, String key, int fallback) {
        try { return json != null && json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : fallback; }
        catch (Exception e) { return fallback; }
    }
    private static double readDouble(JsonObject json, String key, double fallback) {
        try { return json != null && json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsDouble() : fallback; }
        catch (Exception e) { return fallback; }
    }
    private static boolean readBool(JsonObject json, String key, boolean fallback) {
        try { return json != null && json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : fallback; }
        catch (Exception e) { return fallback; }
    }
}
