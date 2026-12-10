package phantom.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.zip.ZipFile;

/** Makes Phantom visible to Forge's normal classpath mod locator at startup. */
final class ForgeLaunchMods {
    private ForgeLaunchMods() {}

    static List<Path> prepare(Path gameDir, MinecraftInstall.ResolvedVersion version, String configuredJar,
                              boolean includePhantomHacks, Consumer<String> log) throws IOException {
        if (!includePhantomHacks) {
            return List.of();  // Hacks disabled — skip Phantom injection, keep loader intact.
        }
        if (!PhantomMods.supports(version.minecraftVersion)
                || !"net.minecraftforge.bootstrap.ForgeBootstrap".equals(version.mainClass)) return List.of();

        // Do not duplicate an existing install or undo an explicit disable in the Mods tab.
        Path mods = gameDir.resolve("mods");
        if (Files.isDirectory(mods)) {
            try (var files = Files.list(mods)) {
                if (files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                        .matches(".*\\.jar(?:\\.disabled(?:-\\d+)?)?")).anyMatch(ForgeLaunchMods::isPhantom)) {
                    return List.of();
                }
            }
        }

        Path jar = configuredJar == null || configuredJar.isBlank() ? null : Path.of(configuredJar);
        if (!isPhantom(jar)) jar = findBuild(version.minecraftVersion);
        if (jar == null) {
            log.accept("No Forge Phantom jar for Minecraft " + version.minecraftVersion
                    + ". Build it with forge/gradlew -p forge build or set the Built jar path.");
            return List.of();
        }
        log.accept("Adding to Forge launch: " + jar.getFileName());
        return List.of(jar.toAbsolutePath().normalize());
    }

    private static Path findBuild(String minecraft) throws IOException {
        for (Path dir : AppHome.withBundled("forge/build/libs", "../forge/build/libs")) {
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                Path jar = files.filter(path -> path.getFileName().toString().matches(
                                "phantom-forge-" + java.util.regex.Pattern.quote(minecraft) + "-.*\\.jar"))
                        .sorted(Comparator.reverseOrder()).filter(ForgeLaunchMods::isPhantom).findFirst().orElse(null);
                if (jar != null) return jar;
            }
        }
        return null;
    }

    private static boolean isPhantom(Path jar) {
        if (jar == null || !Files.isRegularFile(jar)) return false;
        try (var zip = new ZipFile(jar.toFile())) {
            return zip.getEntry("META-INF/mods.toml") != null
                    && zip.getEntry("com/phantom/client/ForgeClient.class") != null;
        } catch (IOException e) {
            return false;
        }
    }
}
