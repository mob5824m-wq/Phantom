package phantom.launcher;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Detects, installs and version-checks the Phantom Client NeoForge jar. */
public final class ModManager {
    public static final String VERSION_URL =
            "https://raw.githubusercontent.com/phantom-client/phantom/main/version.json";

    private static final Pattern MOD_JAR = Pattern.compile(
            "(?i)^phantom-([0-9][A-Za-z0-9._+\\-]*)\\.jar$");

    private final Path gameDir;

    public ModManager(Path gameDir) {
        this.gameDir = gameDir.toAbsolutePath().normalize();
    }

    public Path modsDir() {
        return gameDir.resolve("mods");
    }

    public Path clientConfigDir() {
        return gameDir.resolve("phantom");
    }

    /** Highest installed phantom-*.jar version, or null when absent. */
    public String installedVersion() {
        Path dir = modsDir();
        if (!Files.isDirectory(dir)) {
            return null;
        }
        String best = null;
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path path : stream.filter(Files::isRegularFile).toList()) {
                Matcher matcher = MOD_JAR.matcher(path.getFileName().toString());
                if (matcher.matches()) {
                    String version = matcher.group(1);
                    if (best == null || compareVersions(version, best) > 0) {
                        best = version;
                    }
                }
            }
        } catch (IOException ignored) {
            return null;
        }
        return best;
    }

    public List<Path> installedJars() {
        List<Path> jars = new ArrayList<>();
        Path dir = modsDir();
        if (!Files.isDirectory(dir)) {
            return jars;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("phantom-"))
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(jars::add);
        } catch (IOException ignored) {
            // Return whatever was collected.
        }
        return jars;
    }

    /** Reads the remote version.json; returns null when offline or malformed. */
    public String remoteVersion() {
        try {
            String body = Net.get(VERSION_URL);
            Map<String, Object> root;
            try {
                root = Json.object(Json.parse(body));
            } catch (RuntimeException e) {
                return normalizeVersion(body.trim());
            }
            for (String key : List.of("version", "latest", "current", "client", "phantom", "tag_name")) {
                String value = Json.string(root, key, "");
                if (!value.isBlank()) {
                    return normalizeVersion(value);
                }
            }
            return null;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    public ModState state() {
        String local = installedVersion();
        String remote = remoteVersion();
        if (local == null) {
            return new ModState(Status.NOT_INSTALLED, null, remote,
                    remote == null ? "Offline: cannot check the latest version."
                            : "Phantom Client is not installed in mods/.");
        }
        if (remote != null && compareVersions(remote, local) > 0) {
            return new ModState(Status.UPDATE_AVAILABLE, local, remote,
                    "Update available: " + local + " -> " + remote);
        }
        return new ModState(Status.INSTALLED, local, remote,
                remote == null ? "Installed " + local + ". Offline: cannot check for updates."
                        : "Installed and up to date: " + local);
    }

    /** Copies the chosen built jar into mods/ and removes older phantom jars. */
    public InstallResult install(Path source) throws IOException {
        if (source == null || !Files.isRegularFile(source)) {
            throw new IOException("Choose an existing Phantom Client jar file.");
        }
        String original = source.getFileName().toString();
        if (!original.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            throw new IOException("The selected file is not a .jar: " + original);
        }
        Files.createDirectories(modsDir());
        String name = original;
        if (!name.toLowerCase(Locale.ROOT).startsWith("phantom-")) {
            name = "phantom-" + name;
        }
        Path destination = modsDir().resolve(name).toAbsolutePath().normalize();
        Path sourcePath = source.toAbsolutePath().normalize();
        if (!sourcePath.equals(destination)) {
            Files.copy(sourcePath, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        for (Path jar : installedJars()) {
            if (!jar.toAbsolutePath().normalize().equals(destination)) {
                Files.deleteIfExists(jar);
            }
        }
        return new InstallResult(destination, installedVersion());
    }

    /** Opens a folder in the platform file manager, creating it when needed. */
    public static void openFolder(Path path) throws IOException {
        open(path, true);
    }

    /** Opens a file or folder with the platform's default handler. */
    public static void open(Path path, boolean createDirectory) throws IOException {
        if (path == null) {
            throw new IOException("Path is not configured.");
        }
        if (createDirectory) {
            Files.createDirectories(path);
        }
        if (!Files.exists(path)) {
            throw new IOException("Path does not exist: " + path);
        }
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.OPEN)) {
                desktop.open(path.toFile());
                return;
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> command;
        if (os.contains("win")) {
            command = List.of("explorer.exe", path.toString());
        } else if (os.contains("mac") || os.contains("darwin")) {
            command = List.of("open", path.toString());
        } else {
            command = List.of("xdg-open", path.toString());
        }
        Process process = new ProcessBuilder(command).start();
        if (os.contains("win")) {
            return; // explorer may return non-zero for already-open folders.
        }
        try {
            if (process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() != 0) {
                throw new IOException(command.get(0) + " exited with code " + process.exitValue());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while opening " + path, e);
        }
    }

    /** Opens a URL in the platform browser. */
    public static void openUrl(String url) throws IOException {
        if (url == null || url.isBlank()) {
            throw new IOException("URL is empty.");
        }
        if (Desktop.isDesktopSupported()) {
            Desktop desktop = Desktop.getDesktop();
            if (desktop.isSupported(Desktop.Action.BROWSE)) {
                try {
                    desktop.browse(java.net.URI.create(url));
                    return;
                } catch (RuntimeException e) {
                    throw new IOException("Could not open browser: " + e.getMessage(), e);
                }
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> command;
        if (os.contains("win")) {
            command = List.of("rundll32", "url.dll,FileProtocolHandler", url);
        } else if (os.contains("mac") || os.contains("darwin")) {
            command = List.of("open", url);
        } else {
            command = List.of("xdg-open", url);
        }
        new ProcessBuilder(command).start();
    }

    public static int compareVersions(String left, String right) {
        if (left == null || right == null) {
            return left == null ? (right == null ? 0 : -1) : 1;
        }
        String[] a = left.split("[^0-9A-Za-z]+");
        String[] b = right.split("[^0-9A-Za-z]+");
        int count = Math.max(a.length, b.length);
        for (int i = 0; i < count; i++) {
            String x = i < a.length ? a[i] : "0";
            String y = i < b.length ? b[i] : "0";
            boolean xNumeric = !x.isEmpty() && Character.isDigit(x.charAt(0));
            boolean yNumeric = !y.isEmpty() && Character.isDigit(y.charAt(0));
            int comparison;
            if (xNumeric && yNumeric) {
                try {
                    comparison = Long.compare(Long.parseLong(x), Long.parseLong(y));
                } catch (NumberFormatException e) {
                    comparison = x.compareTo(y);
                }
            } else {
                comparison = x.compareToIgnoreCase(y);
            }
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

    private static String normalizeVersion(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1);
        }
        int newline = trimmed.indexOf('\n');
        return newline < 0 ? trimmed : trimmed.substring(0, newline);
    }

    public enum Status {
        NOT_INSTALLED,
        INSTALLED,
        UPDATE_AVAILABLE
    }

    public static final class ModState {
        public final Status status;
        public final String localVersion;
        public final String remoteVersion;
        public final String message;

        public ModState(Status status, String localVersion, String remoteVersion, String message) {
            this.status = status;
            this.localVersion = localVersion;
            this.remoteVersion = remoteVersion;
            this.message = message == null ? "" : message;
        }
    }

    public static final class InstallResult {
        public final Path destination;
        public final String installedVersion;

        public InstallResult(Path destination, String installedVersion) {
            this.destination = destination;
            this.installedVersion = installedVersion;
        }
    }
}
