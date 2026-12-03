package phantom.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Installs Fabric, NeoForge and Forge client profiles using the official installer jars.
 * Profiles are written into the configured Minecraft directory and can be launched by
 * {@link MinecraftInstall} through the normal inheritance mechanism.
 */
public final class ModLoaderInstaller {
    private static final String FABRIC_META = "https://meta.fabricmc.net/v2/versions/loader/";
    private static final String FABRIC_INSTALLER_META =
            "https://maven.fabricmc.net/net/fabricmc/fabric-installer/maven-metadata.xml";
    private static final String FABRIC_MAVEN = "https://maven.fabricmc.net/net/fabricmc/fabric-installer/";
    private static final String FORGE_META =
            "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml";
    private static final String FORGE_MAVEN = "https://maven.minecraftforge.net/net/minecraftforge/forge/";
    private static final String NEOFORGE_META =
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml";
    private static final String NEOFORGE_MAVEN =
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/";

    private static final Pattern VERSION_TAG = Pattern.compile("<version>([^<]+)</version>", Pattern.CASE_INSENSITIVE);
    private static final Pattern RELEASE_TAG = Pattern.compile("<release>([^<]+)</release>", Pattern.CASE_INSENSITIVE);
    private static final Pattern LATEST_TAG = Pattern.compile("<latest>([^<]+)</latest>", Pattern.CASE_INSENSITIVE);

    private final Path gameDir;
    private final Consumer<String> log;

    public ModLoaderInstaller(Path gameDir, Consumer<String> log) {
        this.gameDir = gameDir.toAbsolutePath().normalize();
        this.log = log == null ? message -> { } : log;
    }

    public enum Type {
        NONE("None"),
        FABRIC("Fabric"),
        NEOFORGE("NeoForge"),
        FORGE("Forge");

        private final String display;

        Type(String display) {
            this.display = display;
        }

        public String display() {
            return display;
        }

        public static Type parse(String value) {
            if (value == null || value.isBlank()) {
                return NONE;
            }
            for (Type type : values()) {
                if (type.name().equalsIgnoreCase(value.trim())
                        || type.display.equalsIgnoreCase(value.trim())) {
                    return type;
                }
            }
            return NONE;
        }
    }

    public record Result(String versionId, String loaderVersion, boolean alreadyInstalled) {
    }

    /** Returns a short, newest-first list of loader versions that support the given Minecraft version. */
    public List<String> availableVersions(Type type, String minecraftVersion) throws IOException {
        if (type == null || type == Type.NONE) {
            return List.of();
        }
        if (minecraftVersion == null || minecraftVersion.isBlank()) {
            throw new IOException("Select a Minecraft version first.");
        }
        switch (type) {
            case FABRIC:
                return fabricLoaderVersions(minecraftVersion);
            case FORGE:
                return mavenVersions(FORGE_META,
                        version -> version.startsWith(minecraftVersion + "-") && isStable(version));
            case NEOFORGE:
                String prefix = neoForgePrefix(minecraftVersion);
                return mavenVersions(NEOFORGE_META,
                        version -> version.startsWith(prefix + ".") && isStable(version));
            case NONE:
                return List.of();
            default:
                return List.of();
        }
    }

    /** Installed loader profile IDs already present in this game directory. */
    public List<String> installedVersions(Type type, String minecraftVersion) {
        List<String> result = new ArrayList<>();
        Path versions = gameDir.resolve("versions");
        if (type == null || type == Type.NONE || !Files.isDirectory(versions)) {
            return result;
        }
        try (var stream = Files.list(versions)) {
            stream.filter(Files::isDirectory).forEach(dir -> {
                String folder = dir.getFileName().toString();
                String id = folder;
                Path file = dir.resolve(folder + ".json");
                if (Files.isRegularFile(file)) {
                    try {
                        Map<String, Object> json = Json.object(Json.parse(Files.readString(file, StandardCharsets.UTF_8)));
                        id = Json.string(json, "id", folder);
                        if (matches(type, minecraftVersion, null, id, json)) {
                            result.add(id);
                        }
                    } catch (IOException | RuntimeException ignored) {
                        // A broken unrelated profile must not break detection.
                    }
                }
            });
        } catch (IOException ignored) {
            // Detection is best effort.
        }
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    /**
     * Ensures a loader profile exists for the selected Minecraft version. Blank or "latest"
     * loader versions are resolved from the loader's official metadata.
     */
    public Result ensureInstalled(Type type, String minecraftVersion, String requestedVersion,
                                  MinecraftInstall.Progress progress, BooleanSupplier cancelled,
                                  String javaExecutable) throws IOException {
        if (type == null || type == Type.NONE) {
            return new Result(minecraftVersion, "", true);
        }
        throwIfCancelled(cancelled);
        String loaderVersion = resolveVersion(type, minecraftVersion, requestedVersion, progress);
        String existing = findInstalled(type, minecraftVersion, loaderVersion);
        if (existing != null) {
            report(progress, 10, "Loader|" + type.display() + " " + loaderVersion + " already installed");
            return new Result(existing, loaderVersion, true);
        }

        Path installer = downloadInstaller(type, loaderVersion, progress, cancelled);
        report(progress, 18, "Loader|Installing " + type.display() + " " + loaderVersion);
        log.accept("Installing " + type.display() + " " + loaderVersion + " for Minecraft " + minecraftVersion + "…");
        runInstaller(type, installer, minecraftVersion, loaderVersion, javaExecutable, cancelled);
        throwIfCancelled(cancelled);

        String versionId = findInstalled(type, minecraftVersion, loaderVersion);
        if (versionId == null) {
            throw new IOException(type.display() + " installer completed, but no client profile was found in "
                    + gameDir.resolve("versions"));
        }
        report(progress, 32, "Loader|" + type.display() + " ready");
        log.accept(type.display() + " ready: " + versionId);
        return new Result(versionId, loaderVersion, false);
    }

    private String resolveVersion(Type type, String minecraftVersion, String requested,
                                  MinecraftInstall.Progress progress) throws IOException {
        String value = requested == null ? "" : requested.trim();
        if (!value.isBlank() && !value.equalsIgnoreCase("latest")) {
            if (type == Type.FORGE && value.matches("\\d+\\.\\d+\\.\\d+")) {
                return minecraftVersion + "-" + value;
            }
            return value;
        }
        report(progress, 6, "Loader|Resolving " + type.display() + " version");
        List<String> versions = availableVersions(type, minecraftVersion);
        if (versions.isEmpty()) {
            throw new IOException(type.display() + " does not support Minecraft " + minecraftVersion + ".");
        }
        return versions.get(0);
    }

    private Path downloadInstaller(Type type, String loaderVersion, MinecraftInstall.Progress progress,
                                   BooleanSupplier cancelled) throws IOException {
        String url;
        String fileName;
        switch (type) {
            case FABRIC -> {
                String installerVersion = releaseTag(FABRIC_INSTALLER_META);
                url = FABRIC_MAVEN + installerVersion + "/fabric-installer-" + installerVersion + ".jar";
                fileName = "fabric-installer-" + installerVersion + ".jar";
            }
            case FORGE -> {
                url = FORGE_MAVEN + loaderVersion + "/forge-" + loaderVersion + "-installer.jar";
                fileName = "forge-" + loaderVersion + "-installer.jar";
            }
            case NEOFORGE -> {
                url = NEOFORGE_MAVEN + loaderVersion + "/neoforge-" + loaderVersion + "-installer.jar";
                fileName = "neoforge-" + loaderVersion + "-installer.jar";
            }
            default -> throw new IOException("No installer is available for " + type.display() + ".");
        }
        Path dir = gameDir.resolve(".cache").resolve("phantom").resolve("loaders");
        Path destination = dir.resolve(safeFileName(fileName));
        report(progress, 12, "Loader|Downloading " + type.display() + " installer");
        Net.download(url, destination, null, null, cancelled);
        return destination;
    }

    private void runInstaller(Type type, Path installer, String minecraftVersion, String loaderVersion,
                              String javaExecutable, BooleanSupplier cancelled) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable(javaExecutable));
        command.add("-jar");
        command.add(installer.toAbsolutePath().toString());
        switch (type) {
            case FABRIC -> command.addAll(List.of("client", "-dir", gameDir.toString(),
                    "-mcversion", minecraftVersion, "-loader", loaderVersion, "-noprofile"));
            case FORGE -> command.addAll(List.of("--installClient", gameDir.toString()));
            case NEOFORGE -> command.addAll(List.of("--install-client", gameDir.toString()));
            default -> throw new IOException("No installer command for " + type.display() + ".");
        }

        throwIfCancelled(cancelled);
        if (type == Type.FORGE || type == Type.NEOFORGE) {
            ensureLauncherProfiles();
        }

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(installer.getParent().toFile());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        List<String> tail = Collections.synchronizedList(new ArrayList<>());
        Thread pump = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (tail.size() >= 24) {
                        tail.remove(0);
                    }
                    tail.add(line);
                    log.accept("[" + type.display() + "] " + line);
                }
            } catch (IOException e) {
                log.accept("[" + type.display() + "] Output stream closed: " + e.getMessage());
            }
        }, "phantom-loader-installer");
        pump.setDaemon(true);
        pump.start();

        long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10);
        try {
            while (process.isAlive()) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    process.destroyForcibly();
                    throw new IOException(type.display() + " installation cancelled");
                }
                if (System.nanoTime() >= deadline) {
                    process.destroyForcibly();
                    throw new IOException(type.display() + " installer timed out");
                }
                if (process.waitFor(250, TimeUnit.MILLISECONDS)) {
                    break;
                }
            }
            int exit = process.exitValue();
            if (exit != 0) {
                throw new IOException(type.display() + " installer exited with code " + exit
                        + (tail.isEmpty() ? "" : ": " + String.join(" | ", tail)));
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException(type.display() + " installation interrupted", e);
        } finally {
            try {
                pump.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void ensureLauncherProfiles() throws IOException {
        // Forge-family client installers expect Mojang's profile file, even when
        // Phantom is the only launcher that has used this Minecraft directory.
        Path profiles = gameDir.resolve("launcher_profiles.json");
        try {
            Files.writeString(profiles, "{\"profiles\":{},\"version\":3}\n", StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE);
        } catch (FileAlreadyExistsException e) {
            if (!Files.isRegularFile(profiles)) {
                throw new IOException("Expected a launcher profiles file at " + profiles, e);
            }
        }
    }

    private String findInstalled(Type type, String minecraftVersion, String loaderVersion) {
        Path versions = gameDir.resolve("versions");
        if (!Files.isDirectory(versions)) {
            return null;
        }
        String best = null;
        long bestTime = Long.MIN_VALUE;
        try (var stream = Files.list(versions)) {
            for (Path dir : stream.filter(Files::isDirectory).toList()) {
                String folder = dir.getFileName().toString();
                Path file = dir.resolve(folder + ".json");
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                try {
                    Map<String, Object> json = Json.object(Json.parse(Files.readString(file, StandardCharsets.UTF_8)));
                    String id = Json.string(json, "id", folder);
                    if (!matches(type, minecraftVersion, loaderVersion, id, json)) {
                        continue;
                    }
                    long modified = Files.getLastModifiedTime(file).toMillis();
                    if (modified > bestTime) {
                        bestTime = modified;
                        best = id;
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Ignore malformed or unrelated profiles.
                }
            }
        } catch (IOException ignored) {
            // Detection is best effort.
        }
        return best;
    }

    private static boolean matches(Type type, String minecraftVersion, String loaderVersion,
                                   String id, Map<String, Object> json) {
        String text = (id + " " + Json.string(json, "mainClass", "")
                + " " + Json.string(json, "inheritsFrom", "")).toLowerCase(Locale.ROOT);
        String mc = minecraftVersion == null ? "" : minecraftVersion.toLowerCase(Locale.ROOT);
        String loader = loaderVersion == null ? "" : loaderVersion.toLowerCase(Locale.ROOT);
        return switch (type) {
            case FABRIC -> text.contains("fabric") && (mc.isBlank() || text.contains(mc))
                    && (loader.isBlank() || text.contains(loader));
            case NEOFORGE -> (text.contains("neoforge") || text.contains("neo-forge"))
                    && (mc.isBlank() || text.contains(mc))
                    && (loader.isBlank() || text.contains(loader));
            case FORGE -> text.contains("forge") && !text.contains("neoforge") && !text.contains("neo-forge")
                    && (mc.isBlank() || text.contains(mc)) && matchesForgeVersion(json, id, mc, loader);
            case NONE -> false;
        };
    }

    private static boolean matchesForgeVersion(Map<String, Object> json, String id, String minecraft, String loader) {
        if (loader.isBlank()) return true;
        String shortVersion = loader.startsWith(minecraft + "-") ? loader.substring(minecraft.length() + 1) : loader;
        if (id.equalsIgnoreCase(minecraft + "-forge-" + shortVersion)) return true;
        String coordinate = "net.minecraftforge:forge:" + loader;
        for (Object item : Json.array(json, "libraries")) {
            if (item instanceof Map<?, ?> library && library.get("name") instanceof String name) {
                if (name.equals(coordinate) || name.startsWith(coordinate + ":") || name.startsWith(coordinate + "@")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> fabricLoaderVersions(String minecraftVersion) throws IOException {
        String body = Net.get(FABRIC_META + minecraftVersion);
        List<String> stable = new ArrayList<>();
        List<String> other = new ArrayList<>();
        for (Object item : Json.array(Json.parse(body))) {
            Map<String, Object> entry = Json.object(item);
            Map<String, Object> loader = Json.object(entry, "loader");
            String version = Json.string(loader, "version", "");
            if (version.isBlank()) {
                continue;
            }
            if (Json.bool(loader, "stable", false)) {
                stable.add(version);
            } else {
                other.add(version);
            }
        }
        stable.addAll(other);
        return limited(stable, 12);
    }

    private static List<String> mavenVersions(String metadataUrl, java.util.function.Predicate<String> filter)
            throws IOException {
        String body = Net.get(metadataUrl);
        List<String> versions = new ArrayList<>();
        Matcher matcher = VERSION_TAG.matcher(body);
        while (matcher.find()) {
            String version = matcher.group(1).trim();
            if (!version.isBlank() && filter.test(version)) {
                versions.add(version);
            }
        }
        Collections.reverse(versions);
        return limited(versions, 12);
    }

    private static String releaseTag(String metadataUrl) throws IOException {
        String body = Net.get(metadataUrl);
        Matcher release = RELEASE_TAG.matcher(body);
        if (release.find() && !release.group(1).isBlank()) {
            return release.group(1).trim();
        }
        Matcher latest = LATEST_TAG.matcher(body);
        if (latest.find() && !latest.group(1).isBlank()) {
            return latest.group(1).trim();
        }
        throw new IOException("No release version found in " + metadataUrl);
    }

    static String neoForgePrefix(String minecraftVersion) throws IOException {
        String[] parts = minecraftVersion == null ? new String[0] : minecraftVersion.split("\\.");
        try {
            if (parts.length >= 3 && "1".equals(parts[0])) {
                int minor = Integer.parseInt(parts[1]);
                int patch = Integer.parseInt(parts[2]);
                if (minor >= 20) {
                    return minor + "." + patch;
                }
            }
            if (parts.length == 2 && "1".equals(parts[0])) {
                int minor = Integer.parseInt(parts[1]);
                if (minor >= 20) {
                    return minor + ".0";
                }
            }
            // Year-based Minecraft versions (26.1, 26.1.2, 26.3, ...). NeoForge adds a
            // fourth component for the two-part releases: 26.3 -> 26.3.0.*.
            if ((parts.length == 2 || parts.length == 3) && parts[0].matches("\\d+")) {
                int year = Integer.parseInt(parts[0]);
                if (year >= 26) {
                    return parts.length == 2 ? minecraftVersion + ".0" : minecraftVersion;
                }
            }
        } catch (NumberFormatException ignored) {
            // Fall through with the clear unsupported-version error.
        }
        throw new IOException("NeoForge does not support Minecraft " + minecraftVersion
                + ". Use Fabric or Forge instead.");
    }

    private static boolean isStable(String version) {
        String lower = version.toLowerCase(Locale.ROOT);
        return !lower.contains("alpha") && !lower.contains("beta") && !lower.contains("snapshot")
                && !lower.contains("pre") && !lower.contains("rc");
    }

    private static List<String> limited(List<String> values, int limit) {
        return values.size() <= limit ? values : new ArrayList<>(values.subList(0, limit));
    }

    private static String javaExecutable(String configured) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        String executable = LauncherDirectories.isWindows() ? "java.exe" : "java";
        Path candidate = Path.of(System.getProperty("java.home", ""), "bin", executable);
        return Files.isExecutable(candidate) ? candidate.toString() : executable;
    }

    private static String safeFileName(String value) {
        return value.replaceAll("[^A-Za-z0-9._+-]", "_");
    }

    private static void throwIfCancelled(BooleanSupplier cancelled) throws IOException {
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new IOException("Mod loader installation cancelled");
        }
    }

    private static void report(MinecraftInstall.Progress progress, int percent, String message) {
        if (progress != null) {
            progress.update(percent, message);
        }
    }
}
