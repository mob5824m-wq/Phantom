package phantom.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
    private NeoForgeLaunchMods() {
    }

    static List<Path> prepare(Path instanceDir, MinecraftInstall.ResolvedVersion version, String configuredJar,
                              Consumer<String> log) throws IOException {
        if (!"1.21.1".equals(version.minecraftVersion)
                || !Instances.NEOFORGE.equals(Instances.loaderFamily(version.id, version.mainClass))) {
            return List.of();
        }

        Path mods = instanceDir.resolve("mods");
        // Do not duplicate an existing install or undo an explicit disable in the Mods tab.
        if (Files.isDirectory(mods)) {
            try (var files = Files.list(mods)) {
                if (files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                        .matches(".*\\.jar(?:\\.disabled(?:-\\d+)?)?")).anyMatch(NeoForgeLaunchMods::isPhantom)) {
                    return List.of();
                }
            }
        }

        Path jar = configuredJar == null || configuredJar.isBlank() ? null : Path.of(configuredJar);
        if (!isPhantom(jar)) {
            jar = findBuild();
        }
        if (jar == null) {
            log.accept("NeoForge Phantom jar not found. Build it with gradlew build or set the Built jar path.");
            return List.of();
        }

        Files.createDirectories(mods);
        Path destination = mods.resolve(jar.getFileName().toString()).toAbsolutePath().normalize();
        if (!destination.startsWith(mods.toAbsolutePath().normalize())) {
            throw new IOException("Refusing to inject a jar with an unsafe file name: " + jar.getFileName());
        }
        if (!Files.isRegularFile(destination) || Files.size(destination) != Files.size(jar)) {
            Files.copy(jar, destination, StandardCopyOption.REPLACE_EXISTING);
        }
        log.accept("Auto-injected NeoForge Phantom: " + destination.getFileName());
        return List.of();
    }

    private static Path findBuild() throws IOException {
        for (Path dir : List.of(Path.of("build/libs"), Path.of("../build/libs"))) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (var files = Files.list(dir)) {
                Path jar = files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                                .matches("phantom-.*\\.jar"))
                        .sorted(Comparator.comparing(Path::getFileName).reversed())
                        .filter(NeoForgeLaunchMods::isPhantom).findFirst().orElse(null);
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
}
