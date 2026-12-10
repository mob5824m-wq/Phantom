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
    /** Fabric API builds per supported Minecraft version (matches PhantomMods.SUPPORTED). */
    private static final Map<String, String> API_VERSIONS = Map.ofEntries(
            Map.entry("1.21", "0.102.0+1.21"),
            Map.entry("1.21.1", "0.116.1+1.21.1"),
            Map.entry("1.21.2", "0.106.1+1.21.2"),
            Map.entry("1.21.3", "0.114.1+1.21.3"),
            Map.entry("1.21.4", "0.119.4+1.21.4"),
            Map.entry("1.21.5", "0.128.2+1.21.5"),
            Map.entry("1.21.6", "0.128.2+1.21.6"),
            Map.entry("1.21.7", "0.129.0+1.21.7"),
            Map.entry("1.21.8", "0.136.1+1.21.8"),
            Map.entry("1.21.9", "0.134.1+1.21.9"),
            Map.entry("1.21.10", "0.138.4+1.21.10"),
            Map.entry("1.21.11", "0.141.7+1.21.11"),
            Map.entry("26.1", "0.145.1+26.1"),
            Map.entry("26.2", "0.161.1+26.2"),
            Map.entry("26.3", "0.169.0+26.3"));

    private static final String PROPERTY = "-Dfabric.addMods=";

    private FabricLaunchMods() {}

    static List<String> prepare(Path gameDir, MinecraftInstall.ResolvedVersion version, String configuredJar,
                                String extraJvm, MinecraftInstall.Progress progress, BooleanSupplier cancelled,
                                boolean includePhantomHacks, Consumer<String> log) throws IOException {
        String minecraft = version.minecraftVersion;
        if (!version.mainClass.equals("net.fabricmc.loader.impl.launch.knot.KnotClient")
                || !PhantomMods.supports(minecraft)) {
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
                    Path client = supportsPhantom(configured, minecraft) ? configured : findLocalBuild(minecraft);
                    if (client == null) {
                        log.accept("No Fabric Phantom jar for Minecraft " + minecraft
                                + ". Build it with gradlew -p fabric -Pmc=" + minecraft
                                + " build or set the mod jar path.");
                    } else {
                        additional.add(client.toAbsolutePath().normalize());
                    }
                }
            } else if (!supportsPhantom(phantom.get(0), minecraft)) {
                throw new IOException("The enabled Phantom Fabric jar does not target Minecraft " + minecraft + ".");
            }
        }

        if (installed.stream().noneMatch(jar -> hasModId(jar, "fabric-api"))) {
            Path api = gameDir.resolve(".cache/phantom/loaders").resolve(apiName(minecraft));
            if (!hasModId(api, "fabric-api")) {
                if (progress != null) progress.update(33, "Loader|Downloading Fabric API");
                String url = apiUrl(minecraft);
                String checksum = Net.get(url + ".sha1").trim();
                if (!checksum.matches("[0-9a-fA-F]{40}")) {
                    throw new IOException("Fabric API Maven returned an invalid checksum.");
                }
                Net.download(url, api, checksum, null, cancelled);
                if (!hasModId(api, "fabric-api")) throw new IOException("Downloaded Fabric API jar is invalid.");
            }
            additional.add(api.toAbsolutePath().normalize());
        }
        if (additional.isEmpty()) return List.of();
        log.accept("Adding to Fabric launch: " + additional.stream().map(Path::getFileName).toList());
        return List.of(PROPERTY + String.join(File.pathSeparator, additional.stream().map(Path::toString).toList()));
    }

    /** The Fabric API build matching a Minecraft version (guaranteed present for supported versions). */
    private static String apiVersion(String minecraft) {
        String api = API_VERSIONS.get(minecraft);
        if (api == null) {
            throw new IllegalArgumentException("No Fabric API mapping for Minecraft " + minecraft);
        }
        return api;
    }

    private static String apiName(String minecraft) {
        return "fabric-api-" + apiVersion(minecraft) + ".jar";
    }

    private static String apiUrl(String minecraft) {
        return "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/"
                + apiVersion(minecraft) + "/" + apiName(minecraft);
    }

    private static boolean hasDisabledPhantom(Path mods) throws IOException {
        if (!Files.isDirectory(mods)) return false;
        try (var entries = Files.list(mods)) {
            return entries.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)
                            .matches(".*\\.jar\\.disabled(?:-\\d+)?$"))
                    .anyMatch(path -> hasModId(path, "phantom"));
        }
    }

    private static Path findLocalBuild(String minecraft) throws IOException {
        for (Path dir : AppHome.withBundled("fabric/build/libs", "../fabric/build/libs")) {
            for (Path jar : jars(dir)) {
                if (jar.getFileName().toString().startsWith("phantom-fabric-" + minecraft + "-")
                        && supportsPhantom(jar, minecraft)) return jar;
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

    private static boolean supportsPhantom(Path jar, String minecraft) {
        Map<String, Object> metadata = metadata(jar);
        return "phantom".equals(metadata.get("id")) && metadata.get("depends") instanceof Map<?, ?> depends
                && minecraft.equals(depends.get("minecraft"));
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
