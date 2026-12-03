package phantom.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.ZipFile;

/** Adds compatible JARs through Fabric Loader without copying them into the user's mods folder. */
final class FabricLaunchMods {
    private static final String MINECRAFT = PhantomMods.SUPPORTED_MINECRAFT;
    private static final String API_VERSION = "0.116.1+1.21.1";
    private static final String API_NAME = "fabric-api-" + API_VERSION + ".jar";
    private static final String API_URL = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/"
            + API_VERSION + "/" + API_NAME;
    private static final String PROPERTY = "-Dfabric.addMods=";

    private FabricLaunchMods() {}

    static List<String> prepare(Path gameDir, MinecraftInstall.ResolvedVersion version, String configuredJar,
                                String extraJvm, MinecraftInstall.Progress progress, BooleanSupplier cancelled,
                                boolean includePhantomHacks, Consumer<String> log) throws IOException {
        if (!version.mainClass.equals("net.fabricmc.loader.impl.launch.knot.KnotClient")
                || !MINECRAFT.equals(version.minecraftVersion)) {
            return List.of();
        }
        if (MinecraftInstall.splitArguments(extraJvm).stream().anyMatch(arg -> arg.startsWith(PROPERTY))) {
            return List.of(); // Respect explicitly configured Fabric launch mods.
        }

        Path mods = gameDir.resolve("mods");
        List<Path> installed = jars(mods);
        List<Path> additional = new ArrayList<>();
        // The master switch only controls Phantom itself. Fabric API is still supplied when it is
        // missing because other installed Fabric mods may depend on it.
        if (includePhantomHacks) {
            List<Path> phantom = installed.stream().filter(jar -> hasModId(jar, "phantom")).toList();
            if (phantom.size() > 1) {
                throw new IOException("Multiple Fabric Phantom jars are enabled in " + mods + ". Keep only one.");
            }
            if (phantom.isEmpty()) {
                if (hasDisabledPhantom(mods)) {
                    log.accept("Fabric Phantom is disabled in mods/. Leaving it disabled.");
                } else {
                    Path configured = configuredJar == null || configuredJar.isBlank() ? null : Path.of(configuredJar);
                    Path client = supportsPhantom(configured) ? configured : findLocalBuild();
                    if (client == null) {
                        log.accept("Fabric Phantom jar not found. Build it with gradlew -p fabric build or set the mod jar path.");
                    } else {
                        additional.add(client.toAbsolutePath().normalize());
                    }
                }
            } else if (!supportsPhantom(phantom.get(0))) {
                throw new IOException("The enabled Phantom Fabric jar does not target Minecraft " + MINECRAFT + ".");
            }
        }

        if (installed.stream().noneMatch(jar -> hasModId(jar, "fabric-api"))) {
            Path api = gameDir.resolve(".cache/phantom/loaders").resolve(API_NAME);
            if (!hasModId(api, "fabric-api")) {
                if (progress != null) progress.update(33, "Loader|Downloading Fabric API");
                String checksum = Net.get(API_URL + ".sha1").trim();
                if (!checksum.matches("[0-9a-fA-F]{40}")) {
                    throw new IOException("Fabric API Maven returned an invalid checksum.");
                }
                Net.download(API_URL, api, checksum, null, cancelled);
                if (!hasModId(api, "fabric-api")) throw new IOException("Downloaded Fabric API jar is invalid.");
            }
            additional.add(api.toAbsolutePath().normalize());
        }
        if (additional.isEmpty()) return List.of();
        log.accept("Adding to Fabric launch: " + additional.stream().map(Path::getFileName).toList());
        return List.of(PROPERTY + String.join(File.pathSeparator, additional.stream().map(Path::toString).toList()));
    }

    private static boolean hasDisabledPhantom(Path mods) throws IOException {
        if (!Files.isDirectory(mods)) return false;
        try (var entries = Files.list(mods)) {
            return entries.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                            .matches(".*\\.jar\\.disabled(?:-\\d+)?$"))
                    .anyMatch(path -> hasModId(path, "phantom"));
        }
    }

    private static Path findLocalBuild() throws IOException {
        for (Path dir : AppHome.withBundled("fabric/build/libs", "../fabric/build/libs")) {
            for (Path jar : jars(dir)) {
                if (jar.getFileName().toString().startsWith("phantom-fabric-" + MINECRAFT + "-")
                        && supportsPhantom(jar)) return jar;
            }
        }
        return null;
    }

    private static List<Path> jars(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (var stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(Path::getFileName).reversed()).toList();
        }
    }

    private static boolean supportsPhantom(Path jar) {
        Map<String, Object> metadata = metadata(jar);
        return "phantom".equals(metadata.get("id")) && metadata.get("depends") instanceof Map<?, ?> depends
                && MINECRAFT.equals(depends.get("minecraft"));
    }

    private static boolean hasModId(Path jar, String id) {
        return id.equals(metadata(jar).get("id"));
    }

    private static Map<String, Object> metadata(Path jar) {
        if (jar == null || !Files.isRegularFile(jar)) return Map.of();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null) return Map.of();
            try (var input = zip.getInputStream(entry)) {
                return Json.object(Json.parse(new String(input.readNBytes(64 * 1024), StandardCharsets.UTF_8)));
            }
        } catch (IOException | RuntimeException e) {
            return Map.of();
        }
    }
}
