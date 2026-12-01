package phantom.launcher;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * Offline regression test for the NeoForge/Forge client-jar naming fix.
 *
 * <p>BootstrapLauncher-era profiles (NeoForge up to 21.1.x, Forge 1.17-1.20.x) keep the raw vanilla
 * client jar out of the module layer with {@code -DignoreList=...,${version_name}.jar}. The jar must
 * therefore be staged as {@code versions/<id>/<id>.jar}; leaving it as {@code 1.21.1.jar} makes
 * BootstrapLauncher load it as the automatic module {@code _1._21._1}, which clashes with the patched
 * {@code minecraft} module and crashes with a {@code ResolutionException} ("Modules _1._21._1 and
 * minecraft export package net.minecraft.client.main to module neoforge").
 */
public class MinecraftInstallTest {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom install test ");
        try {
            Path versions = Files.createDirectories(root.resolve("versions"));
            Path vanillaDir = Files.createDirectory(versions.resolve("1.21.1"));
            write(vanillaDir.resolve("1.21.1.json"), VANILLA_JSON);
            Path vanillaJar = vanillaDir.resolve("1.21.1.jar");
            Files.write(vanillaJar, "fake vanilla client".getBytes(StandardCharsets.UTF_8));

            MinecraftInstall install = new MinecraftInstall(root, message -> { });

            // NeoForge 21.1.x names its version jar -> resolve to the version-local path and stage.
            Path neoDir = Files.createDirectory(versions.resolve("neoforge-21.1.268"));
            write(neoDir.resolve("neoforge-21.1.268.json"), NEOFORGE_JSON);
            MinecraftInstall.ResolvedVersion neo = install.resolveVersion("neoforge-21.1.268", null);
            Path staged = neoDir.resolve("neoforge-21.1.268.jar");
            expect(staged, neo.clientJar);
            expect(vanillaJar, neo.inheritedClientJar);
            if (neo.clientJar.getFileName().toString().equals("1.21.1.jar")) {
                throw new AssertionError("raw vanilla jar name leaked onto the classpath");
            }

            // Staging copies the vanilla jar to the version-local path with identical content.
            install.stageInheritedClientJar(neo, null, null);
            if (!Files.isRegularFile(staged)) throw new AssertionError("client jar was not staged");
            if (!Files.readString(staged, StandardCharsets.UTF_8).equals("fake vanilla client")) {
                throw new AssertionError("staged client jar content mismatch");
            }
            // The staged file name is exactly what the expanded ignore list matches, so
            // BootstrapLauncher skips it instead of turning it into module _1._21._1.
            String ignoreEntry = neo.id + ".jar"; // ${version_name}.jar after expansion
            if (!staged.getFileName().toString().startsWith(ignoreEntry)) {
                throw new AssertionError("expanded ignore list would not match the staged jar");
            }
            // Re-staging is idempotent and leaves the verified copy in place.
            install.stageInheritedClientJar(neo, null, null);
            if (!Files.readString(staged, StandardCharsets.UTF_8).equals("fake vanilla client")) {
                throw new AssertionError("re-staging corrupted the client jar");
            }

            // Vanilla is unchanged: its own jar, nothing to inherit.
            MinecraftInstall.ResolvedVersion vanilla = install.resolveVersion("1.21.1", null);
            expect(vanillaJar, vanilla.clientJar);
            if (vanilla.inheritedClientJar != null) throw new AssertionError("vanilla must not inherit a jar");

            // Profiles that do not name their jar (Fabric, Forge 52.x, NeoForge 21.11+) keep using the
            // parent jar directly and do not stage a copy.
            Path plainDir = Files.createDirectory(versions.resolve("plain-loader"));
            write(plainDir.resolve("plain-loader.json"), PLAIN_LOADER_JSON);
            MinecraftInstall.ResolvedVersion plain = install.resolveVersion("plain-loader", null);
            expect(vanillaJar, plain.clientJar);
            if (plain.inheritedClientJar != null) throw new AssertionError("plain loader must not stage a jar");

            // Local-only resolution never downloads: present chains resolve, absent ones return null.
            MinecraftInstall.ResolvedVersion localNeo = install.resolveVersionLocal("neoforge-21.1.268");
            if (localNeo == null || !"1.21.1".equals(localNeo.minecraftVersion)) {
                throw new AssertionError("local resolution of an installed chain failed");
            }
            if (install.resolveVersionLocal("not-installed") != null) {
                throw new AssertionError("local resolution must return null for a missing profile");
            }
            Path orphanDir = Files.createDirectory(versions.resolve("orphan-loader"));
            write(orphanDir.resolve("orphan-loader.json"), ORPHAN_JSON);
            if (install.resolveVersionLocal("orphan-loader") != null) {
                throw new AssertionError("local resolution must not download a missing parent");
            }

            testPrepareSandbox(root, install);

            System.out.println("MinecraftInstallTest PASS");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void write(Path file, String text) throws Exception {
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static void expect(Path expected, Path actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    /** prepare() must run the game in the sandbox while keeping shared game data in the base dir. */
    private static void testPrepareSandbox(Path root, MinecraftInstall install) throws Exception {
        // Pre-create the asset index so prepare() runs fully offline (no libraries, no assets).
        Path index = root.resolve("assets").resolve("indexes").resolve("17.json");
        Files.createDirectories(index.getParent());
        Files.writeString(index, "{\"objects\":{}}", StandardCharsets.UTF_8);

        AuthResult session = new AuthResult("tester", "00000000-0000-0000-0000-000000000000",
                "access-token", "", "", Long.MAX_VALUE);
        MinecraftInstall.ResolvedVersion vanilla = install.resolveVersion("1.21.1", null);
        Path instance = Instances.dir(root, "1.21.1", Instances.VANILLA);
        Files.createDirectories(instance);

        MinecraftInstall.Preparation prep = install.prepare(vanilla, session, 2048, "", null, null,
                null, List.of(), List.of(), instance);

        // The process runs in the sandbox...
        expect(instance, prep.workingDirectory);
        int gameDirFlag = prep.command.indexOf("--gameDir");
        if (gameDirFlag < 0 || !prep.command.get(gameDirFlag + 1).equals(instance.toString())) {
            throw new AssertionError("--gameDir does not point at the sandbox: " + prep.command);
        }
        // ...while the client jar (shared game data) still comes from the base directory.
        int cpFlag = prep.command.indexOf("-cp");
        String baseJar = root.resolve("versions").resolve("1.21.1").resolve("1.21.1.jar")
                .toAbsolutePath().normalize().toString();
        if (cpFlag < 0 || !prep.command.get(cpFlag + 1).contains(baseJar)) {
            throw new AssertionError("classpath does not use the shared base client jar: " + prep.command);
        }
        if (prep.command.get(cpFlag + 1).contains(instance.toString())) {
            throw new AssertionError("shared game data leaked into the sandbox classpath");
        }
    }

    private static final String VANILLA_JSON = """
            {
              "id": "1.21.1",
              "mainClass": "net.minecraft.client.main.Main",
              "assets": "17",
              "assetIndex": { "id": "17", "url": "https://example.invalid/17.json", "sha1": "", "size": 0 },
              "downloads": { "client": { "url": "https://example.invalid/client.jar", "sha1": "", "size": 19 } },
              "arguments": {
                "game": ["--username", "${auth_player_name}", "--version", "${version_name}"],
                "jvm": ["-Djava.library.path=${natives_directory}", "-cp", "${classpath}"]
              },
              "libraries": []
            }
            """;

    private static final String NEOFORGE_JSON = """
            {
              "id": "neoforge-21.1.268",
              "inheritsFrom": "1.21.1",
              "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
              "arguments": {
                "game": ["--fml.neoForgeVersion", "21.1.268", "--launchTarget", "forgeclient"],
                "jvm": [
                  "-Djava.net.preferIPv6Addresses=system",
                  "-DignoreList=securejarhandler-3.0.8.jar,client-extra,neoforge-,${version_name}.jar",
                  "-DlibraryDirectory=${library_directory}",
                  "-p", "${library_directory}/cpw/mods/bootstraplauncher/2.0.2/bootstraplauncher-2.0.2.jar",
                  "--add-modules", "ALL-MODULE-PATH"
                ]
              },
              "libraries": []
            }
            """;

    private static final String PLAIN_LOADER_JSON = """
            {
              "id": "plain-loader",
              "inheritsFrom": "1.21.1",
              "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
              "arguments": {
                "game": [],
                "jvm": ["-cp", "${classpath}"]
              },
              "libraries": []
            }
            """;

    private static final String ORPHAN_JSON = """
            {
              "id": "orphan-loader",
              "inheritsFrom": "1.20.1",
              "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
              "arguments": { "game": [], "jvm": ["-cp", "${classpath}"] },
              "libraries": []
            }
            """;
}
