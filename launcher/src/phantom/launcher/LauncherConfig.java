package phantom.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Persistent launcher settings. Only a Microsoft refresh token is ever stored. */
public final class LauncherConfig {
    /** RAM is clamped to 1..min(16 GB, physical GB - 1) when memory is detectable. */
    public static final int MIN_RAM = 1024;
    public static final int MAX_RAM = 32768;
    public static final int WARN_RAM_MB = 8192;
    public static final String DEFAULT_VERSION = "1.21.1";
    /** Latest Minecraft release using the year-based version scheme (requires Java 25). */
    public static final String MODERN_VERSION = "26.3";
    public static final String LEGACY_VERSION = "1.8.9";
    /** Always offered in the Version box; installed profiles are added on top. */
    public static final List<String> SUPPORTED_VERSIONS =
            List.of(DEFAULT_VERSION, MODERN_VERSION, LEGACY_VERSION);
    public static final String DEFAULT_JVM_ARGS = "-XX:+UseG1GC";

    public String gameDir;
    public String selectedVersion = DEFAULT_VERSION;
    public int ramMb = 4096;
    public String jvmArgs = DEFAULT_JVM_ARGS;
    public String modJarPath = "";
    public String javaPath = "";
    public String modLoader = "NONE";
    public String loaderVersion = "";
    public boolean autoInstallLoader = false;
    public boolean includePhantomHacks = true;
    public String msClientId = AuthService.DEFAULT_CLIENT_ID;
    public String refreshToken = "";
    public String activeProfile = "";
    public final List<Profile> profiles = new ArrayList<>();
    /** Version ids the user picked from the version catalog (snapshots, old releases); kept in the Version box. */
    public final List<String> customVersions = new ArrayList<>();
    /** customVersions is capped so a corrupted config cannot balloon the Version box. */
    private static final int MAX_CUSTOM_VERSIONS = 128;

    private final Path configDir;
    private final Path configFile;

    private LauncherConfig(Path configDir) {
        this.configDir = configDir;
        this.configFile = configDir.resolve("launcher.json");
        this.gameDir = LauncherDirectories.defaultGameDir().toString();
    }

    public static LauncherConfig load() {
        Path dir = LauncherDirectories.defaultConfigDir();
        LauncherConfig config = new LauncherConfig(dir);
        try {
            if (Files.isRegularFile(config.configFile)) {
                String text = Files.readString(config.configFile, StandardCharsets.UTF_8);
                Map<String, Object> root = Json.object(Json.parse(text));
                String dirValue = Json.string(root, "gameDir", config.gameDir);
                config.gameDir = dirValue == null || dirValue.isBlank()
                        ? LauncherDirectories.defaultGameDir().toString() : dirValue;
                config.selectedVersion = nonBlank(Json.string(root, "selectedVersion", DEFAULT_VERSION), DEFAULT_VERSION);
                config.ramMb = clampRam(Json.integer(root, "ramMb", 4096));
                config.jvmArgs = Json.string(root, "jvmArgs", DEFAULT_JVM_ARGS);
                config.modJarPath = Json.string(root, "modJarPath", "");
                config.javaPath = Json.string(root, "javaPath", "");
                config.modLoader = nonBlank(Json.string(root, "modLoader", "NONE"), "NONE");
                config.loaderVersion = Json.string(root, "loaderVersion", "");
                config.autoInstallLoader = Json.bool(root, "autoInstallLoader", false);
                config.includePhantomHacks = Json.bool(root, "includePhantomHacks", true);
                config.msClientId = nonBlank(Json.string(root, "msClientId", AuthService.DEFAULT_CLIENT_ID),
                        AuthService.DEFAULT_CLIENT_ID);
                config.refreshToken = Json.string(root, "refreshToken", "");
                config.activeProfile = Json.string(root, "activeProfile", "");
                for (Object item : Json.array(root, "customVersions")) {
                    if (item instanceof String id && !id.isBlank()
                            && id.matches("[A-Za-z0-9._+-]+")
                            && config.customVersions.size() < MAX_CUSTOM_VERSIONS
                            && !config.customVersions.contains(id)) {
                        config.customVersions.add(id);
                    }
                }
                for (Object item : Json.array(root, "profiles")) {
                    try {
                        Profile profile = Profile.fromJson(Json.object(item));
                        if (!profile.name.isBlank()) {
                            config.profiles.add(profile);
                        }
                    } catch (RuntimeException ignored) {
                        // Skip malformed profiles instead of failing the whole config.
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // A missing or malformed config falls back to safe defaults; warn so the user knows
            // why previous settings (and which file) were not restored.
            System.err.println("Could not read launcher settings from " + LauncherDirectories.defaultConfigDir()
                    .resolve("launcher.json") + ": " + e.getMessage());
        }
        return config;
    }

    public Path configDir() {
        return configDir;
    }

    public Path configFile() {
        return configFile;
    }

    public Path gameDirPath() {
        return LauncherDirectories.resolve(gameDir);
    }

    public void setRamMb(int value) {
        this.ramMb = clampRam(value);
    }

    public static int clampRam(int value) {
        return Math.max(MIN_RAM, Math.min(maxRecommendedRamMb(), value));
    }

    /** Highest slider/launch value: 1 GB minimum, 16 GB or physical GB - 1 maximum. */
    public static int maxRecommendedRamMb() {
        return Math.min(MAX_RAM, Math.max(MIN_RAM, JavaRuntime.maxRecommendedRamMb()));
    }

    /** The same settings written to disk, but safe to share in crash diagnostics. */
    public String diagnosticsJson() {
        return Json.write(toJson(true));
    }

    public void save() {
        try {
            Files.createDirectories(configDir);
            Path temp = configFile.resolveSibling("launcher.json.tmp");
            Files.writeString(temp, Json.write(toJson(false)), StandardCharsets.UTF_8);
            try {
                Files.move(temp, configFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            // Settings are best-effort; the launcher remains usable if disk is read-only.
        }
    }

    private Map<String, Object> toJson(boolean redactToken) {
        Map<String, Object> root = new java.util.LinkedHashMap<>();
        root.put("gameDir", gameDir == null ? "" : gameDir);
        root.put("selectedVersion", selectedVersion == null ? DEFAULT_VERSION : selectedVersion);
        root.put("ramMb", ramMb);
        root.put("jvmArgs", jvmArgs == null ? "" : jvmArgs);
        root.put("modJarPath", modJarPath == null ? "" : modJarPath);
        root.put("javaPath", javaPath == null ? "" : javaPath);
        root.put("modLoader", modLoader == null || modLoader.isBlank() ? "NONE" : modLoader);
        root.put("loaderVersion", loaderVersion == null ? "" : loaderVersion);
        root.put("autoInstallLoader", autoInstallLoader);
        root.put("includePhantomHacks", includePhantomHacks);
        root.put("msClientId", msClientId == null || msClientId.isBlank()
                ? AuthService.DEFAULT_CLIENT_ID : msClientId);
        root.put("refreshToken", redactToken ? "<redacted>" : refreshToken == null ? "" : refreshToken);
        root.put("activeProfile", activeProfile == null ? "" : activeProfile);
        root.put("customVersions", new ArrayList<>(customVersions));
        List<Object> profileValues = new ArrayList<>();
        for (Profile profile : profiles) {
            profileValues.add(profile.toJson());
        }
        root.put("profiles", profileValues);
        return root;
    }

    public Profile findProfile(String name) {
        if (name == null) {
            return null;
        }
        for (Profile profile : profiles) {
            if (profile.name.equals(name)) {
                return profile;
            }
        }
        return null;
    }

    public void upsertProfile(Profile profile) {
        if (profile == null || profile.name.isBlank()) {
            return;
        }
        Profile existing = findProfile(profile.name);
        if (existing != null) {
            profiles.set(profiles.indexOf(existing), profile);
        } else {
            profiles.add(profile);
        }
        activeProfile = profile.name;
    }

    public void deleteProfile(String name) {
        profiles.removeIf(profile -> profile.name.equals(name));
        if (name != null && name.equals(activeProfile)) {
            activeProfile = "";
        }
    }

    /** Remembers a version picked from the catalog so it stays in the Version box across restarts. */
    public void addCustomVersion(String id) {
        if (id == null || id.isBlank() || !id.matches("[A-Za-z0-9._+-]+")
                || customVersions.contains(id) || customVersions.size() >= MAX_CUSTOM_VERSIONS) {
            return;
        }
        customVersions.add(id);
    }

    private static String nonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    /** A named, user-created launch configuration. */
    public static final class Profile {
        public String name;
        public String version;
        public int ramMb;
        public String jvmArgs;
        public String gameDir;
        public String modLoader;
        public String loaderVersion;
        public boolean autoInstallLoader;
        public boolean includePhantomHacks;

        public Profile(String name, String version, int ramMb, String jvmArgs, String gameDir) {
            this(name, version, ramMb, jvmArgs, gameDir, "NONE", "", false, true);
        }

        public Profile(String name, String version, int ramMb, String jvmArgs, String gameDir,
                       String modLoader, String loaderVersion, boolean autoInstallLoader) {
            this(name, version, ramMb, jvmArgs, gameDir, modLoader, loaderVersion, autoInstallLoader, true);
        }

        public Profile(String name, String version, int ramMb, String jvmArgs, String gameDir,
                       String modLoader, String loaderVersion, boolean autoInstallLoader, boolean includePhantomHacks) {
            this.name = name == null ? "" : name.trim();
            this.version = nonBlank(version, DEFAULT_VERSION);
            this.ramMb = clampRam(ramMb);
            this.jvmArgs = jvmArgs == null ? "" : jvmArgs;
            this.gameDir = nonBlank(gameDir, LauncherDirectories.defaultGameDir().toString());
            this.modLoader = nonBlank(modLoader, "NONE");
            this.loaderVersion = loaderVersion == null ? "" : loaderVersion;
            this.autoInstallLoader = autoInstallLoader;
            this.includePhantomHacks = includePhantomHacks;
        }

        Map<String, Object> toJson() {
            Map<String, Object> map = new java.util.LinkedHashMap<>();
            map.put("name", name);
            map.put("version", version);
            map.put("ramMb", ramMb);
            map.put("jvmArgs", jvmArgs);
            map.put("gameDir", gameDir);
            map.put("modLoader", modLoader);
            map.put("loaderVersion", loaderVersion);
            map.put("autoInstallLoader", autoInstallLoader);
            map.put("includePhantomHacks", includePhantomHacks);
            return map;
        }

        static Profile fromJson(Map<String, Object> map) {
            return new Profile(
                    Json.string(map, "name", ""),
                    Json.string(map, "version", DEFAULT_VERSION),
                    Json.integer(map, "ramMb", 4096),
                    Json.string(map, "jvmArgs", DEFAULT_JVM_ARGS),
                    Json.string(map, "gameDir", LauncherDirectories.defaultGameDir().toString()),
                    Json.string(map, "modLoader", "NONE"),
                    Json.string(map, "loaderVersion", ""),
                    Json.bool(map, "autoInstallLoader", false),
                    Json.bool(map, "includePhantomHacks", true));
        }
    }
}
