package phantom.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.zip.ZipFile;

/**
 * Auto-injects the Phantom Client NeoForge jar into a sandbox instance at launch.
 *
 * <p>Unlike Fabric ({@code -Dfabric.addMods}) and Forge (classpath mod locator), production NeoForge
 * only discovers mods from its mods folder and Maven locators, so the jar is copied into the
 * instance's {@code mods/} directory. The copy is idempotent and never duplicates an existing install
 * or re-enables a jar the user disabled in the Mods tab.
 */
final class NeoForgeLaunchMods {
    private NeoForgeLaunchMods() {}

    static List<Path> prepare(Path instanceDir, MinecraftInstall.ResolvedVersion version,
                              String configuredJar, boolean includePhantomHacks,
                              Consumer<String> log) throws IOException {
        if (!includePhantomHacks) {
            return List.of();  // Hacks disabled — skip Phantom injection, keep loader intact.
        }
        if (!PhantomMods.supports(version.minecraftVersion)
                || !Instances.NEOFORGE.equals(Instances.loaderFamily(version.id, version.mainClass))) {
            return List.of();
        }

        Path mods = instanceDir.resolve("mods");

        // Detect the currently installed Phantom jar (if any). A jar disabled in the Mods tab is
        // deliberately left disabled instead of being replaced with an enabled copy.
        Path existing = findPhantom(mods);
        if (existing == null && hasDisabledPhantom(mods)) {
            log.accept("NeoForge Phantom is disabled in mods/. Leaving it disabled.");
            return List.of();
        }

        // Locate the jar to inject: configured path first, then the build-dir jar.
        Path jar = (configuredJar != null && !configuredJar.isBlank())
                ? Path.of(configuredJar) : null;
        if (!isPhantom(jar)) {
            jar = findBuild(version.minecraftVersion);
        }
        if (jar == null) {
            log.accept("No NeoForge Phantom jar for Minecraft " + version.minecraftVersion
                    + ". Build it with gradlew -Pmc=" + version.minecraftVersion
                    + " jar or set the Built jar path.");
            return List.of();
        }

        Files.createDirectories(mods);
        Path destination = mods.resolve(jar.getFileName().toString()).toAbsolutePath().normalize();
        if (!destination.startsWith(mods.toAbsolutePath().normalize())) {
            throw new IOException("Refusing to inject a jar with an unsafe file name: " + jar.getFileName());
        }

        // Remove any stale Phantom jars with a different file name so only the current
        // build is present (a version bump changes the file name; an old jar would linger).
        if (existing != null && !existing.getFileName().equals(jar.getFileName())) {
            try {
                Files.deleteIfExists(existing);
                log.accept("Removed stale Phantom jar: " + existing.getFileName());
            } catch (IOException e) {
                log.accept("Could not remove stale Phantom jar " + existing.getFileName() + ": " + e);
            }
        }

        // Refresh when content changed (size or checksum differs) — a rebuild with the
        // same version number and file name must still replace the installed jar.
        if (!Files.isRegularFile(destination)
                || !destination.getFileName().equals(jar.getFileName())
                || Files.size(destination) != Files.size(jar)
                || !Objects.equals(checksum(destination), checksum(jar))) {
            Files.copy(jar, destination, StandardCopyOption.REPLACE_EXISTING);
            log.accept("Auto-injected NeoForge Phantom: " + destination.getFileName());
        }
        return List.of();
    }

    /** Scans a mods directory for a Phantom jar and returns its path, or null if not found. */
    private static Path findPhantom(Path modsDir) {
        if (!Files.isDirectory(modsDir)) {
            return null;
        }
        try (var files = Files.list(modsDir)) {
            // Sorted so that with several Phantom jars present, the newest name wins deterministically.
            return files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                            .matches(".*\\.jar"))
                    .filter(NeoForgeLaunchMods::isPhantom)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .reduce((first, second) -> second)
                    .orElse(null);
        } catch (IOException ignored) {
            return null;
        }
    }

    /** True when a Phantom jar was deliberately disabled in the Mods tab. */
    private static boolean hasDisabledPhantom(Path modsDir) {
        if (!Files.isDirectory(modsDir)) {
            return false;
        }
        try (var files = Files.list(modsDir)) {
            return files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                            .matches(".*\\.jar\\.disabled(?:-\\d+)?"))
                    .anyMatch(NeoForgeLaunchMods::isPhantom);
        } catch (IOException ignored) {
            return false;
        }
    }

    private static Path findBuild(String minecraft) throws IOException {
        for (Path dir : AppHome.withBundled("build/libs", "../build/libs")) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (var files = Files.list(dir)) {
                Path jar = files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                                .matches("phantom-neoforge-" + java.util.regex.Pattern.quote(minecraft) + "-.*\\.jar"))
                        .sorted(Comparator.comparing(Path::getFileName).reversed())
                        .filter(NeoForgeLaunchMods::isPhantom)
                        .findFirst()
                        .orElse(null);
                if (jar != null) {
                    return jar;
                }
            }
        }
        return null;
    }

    private static boolean isPhantom(Path jar) {
        if (jar == null || !Files.isRegularFile(jar)) {
            return false;
        }
        try (var zip = new ZipFile(jar.toFile())) {
            return zip.getEntry("META-INF/neoforge.mods.toml") != null
                    && zip.getEntry("com/phantom/client/PhantomClient.class") != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** Returns a lowercase hex checksum of a file's bytes, or null if the file cannot be read. */
    private static String checksum(Path file) {
        if (file == null || !Files.isRegularFile(file)) return null;
        try (var in = Files.newInputStream(file)) {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
