package phantom.launcher;

import java.nio.file.Path;

/** Platform-aware default locations for Minecraft and launcher configuration. */
public final class LauncherDirectories {
    private LauncherDirectories() {
    }

    public static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(java.util.Locale.ROOT).contains("win");
    }

    public static boolean isMac() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        return os.contains("mac") || os.contains("darwin");
    }

    public static Path defaultGameDir() {
        if (isWindows()) {
            String appData = System.getenv("APPDATA");
            if (appData != null && !appData.isBlank()) {
                return Path.of(appData, ".minecraft");
            }
        }
        if (isMac()) {
            return Path.of(System.getProperty("user.home", "."), "Library", "Application Support", "minecraft");
        }
        return Path.of(System.getProperty("user.home", "."), ".minecraft");
    }

    public static Path defaultConfigDir() {
        if (isWindows()) {
            String appData = System.getenv("APPDATA");
            if (appData != null && !appData.isBlank()) {
                return Path.of(appData, "phantom-launcher");
            }
        }
        if (isMac()) {
            return Path.of(System.getProperty("user.home", "."), "Library", "Application Support", "phantom-launcher");
        }
        return Path.of(System.getProperty("user.home", "."), ".phantom-launcher");
    }

    public static Path resolve(String path) {
        if (path == null || path.isBlank()) {
            return defaultGameDir();
        }
        Path result = Path.of(path).toAbsolutePath().normalize();
        String home = System.getProperty("user.home");
        if (home != null && path.startsWith("~")) {
            String rest = path.substring(1);
            if (rest.isEmpty() || rest.startsWith("/") || rest.startsWith("\\")) {
                result = Path.of(home, rest.substring(1)).toAbsolutePath().normalize();
            }
        }
        return result;
    }
}
