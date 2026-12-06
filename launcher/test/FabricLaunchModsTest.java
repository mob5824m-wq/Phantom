package phantom.launcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Offline smoke test for launch argument selection, run by the launcher build job. */
public class FabricLaunchModsTest {
    private static final String KNOT = "net.fabricmc.loader.impl.launch.knot.KnotClient";

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom fabric test ");
        try {
            Path mods = Files.createDirectory(root.resolve("mods"));
            Path phantom = root.resolve("fabric artifact.jar");
            writeJar(phantom, "phantom", "1.21.1");
            Path existingApi = mods.resolve("existing-api.jar");
            writeJar(existingApi, "fabric-api", "1.21.1");
            expect(List.of("-Dfabric.addMods=" + phantom), prepare(root, phantom, KNOT, "1.21.1", ""));
            // Master switch off skips Phantom but still honours an already installed Fabric API.
            expect(List.of(), prepareHacks(root, phantom, KNOT, "1.21.1", "", false));
            expect(List.of(), prepare(root, phantom, KNOT, "1.21.2", ""));
            expect(List.of(), prepare(root, phantom, "net.minecraft.client.main.Main", "1.21.1", ""));
            expect(List.of(), prepare(root, phantom, KNOT, "1.21.1", "-Dfabric.addMods=manual.jar"));
            Path apiCache = Files.createDirectories(root.resolve(".cache/phantom/loaders"))
                    .resolve("fabric-api-0.116.1+1.21.1.jar");
            Files.move(existingApi, apiCache);
            expect(List.of("-Dfabric.addMods=" + phantom + java.io.File.pathSeparator + apiCache),
                    prepare(root, phantom, KNOT, "1.21.1", ""));
            // With hacks off, Fabric API is still added for other mods that need it.
            expect(List.of("-Dfabric.addMods=" + apiCache),
                    prepareHacks(root, phantom, KNOT, "1.21.1", "", false));
            Files.move(apiCache, existingApi);
            if (Files.exists(mods.resolve(phantom.getFileName()))) throw new AssertionError("mods folder was modified");
            Path installed = Files.copy(phantom, mods.resolve("already-installed.jar"));
            expect(List.of(), prepare(root, phantom, KNOT, "1.21.1", ""));
            Files.move(installed, mods.resolve("already-installed.jar.disabled"));
            expect(List.of(), prepare(root, phantom, KNOT, "1.21.1", ""));
            System.out.println("FabricLaunchModsTest PASS");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static List<String> prepare(Path root, Path phantom, String mainClass, String mc, String jvm) throws Exception {
        return prepareHacks(root, phantom, mainClass, mc, jvm, true);
    }

    private static List<String> prepareHacks(Path root, Path phantom, String mainClass, String mc, String jvm,
                                             boolean includeHacks) throws Exception {
        var version = new MinecraftInstall.ResolvedVersion("test", mc, Map.of(), mainClass, null, null, null);
        return FabricLaunchMods.prepare(root, version, phantom.toString(), jvm, null, () -> false,
                includeHacks, ignored -> {});
    }

    private static void writeJar(Path path, String id, String mc) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\",\"depends\":{\"minecraft\":\"" + mc + "\"}}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private static void expect(List<String> expected, List<String> actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
