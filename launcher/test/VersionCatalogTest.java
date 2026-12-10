package phantom.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Offline tests for the version catalog (releases from 1.8.9 up plus snapshots), the per-version
 * Java requirements (including weekly snapshot ids and the authoritative javaVersion field), the
 * custom version picker list, and a full legacy 1.8.9-shaped launch command.
 */
public class VersionCatalogTest {
    public static void main(String[] args) throws Exception {
        testCatalogParse();
        testLoadFromCache();
        testJavaMapping();
        testDetectVersionsExtras();
        testLegacyPrepare();
        testSnapshotJavaVersion();

        System.out.println("VersionCatalogTest PASS");
    }

    private static void testCatalogParse() throws Exception {
        MinecraftVersions.Catalog catalog = MinecraftVersions.parse(MANIFEST);
        // Newest first; ties keep manifest order.
        eq(List.of("26w05a", "1.21.13", "1.21.5-pre1", "1.8.9", "1.8.8", "15w31a", "b1.7.3", "rd-132211"),
                catalog.entries().stream().map(MinecraftVersions.Entry::id).toList());
        // Supported range: releases from 1.8.9 up plus every snapshot; betas/alphas stay out.
        eq(List.of("26w05a", "1.21.13", "1.21.5-pre1", "1.8.9", "15w31a"),
                catalog.entries().stream().filter(MinecraftVersions.Entry::isSupported)
                        .map(MinecraftVersions.Entry::id).toList());
        eq(List.of("1.21.13", "1.8.9"),
                ids(catalog.select(MinecraftVersions.Kind.RELEASE)));
        eq(List.of("26w05a", "15w31a"),
                ids(catalog.select(MinecraftVersions.Kind.SNAPSHOT)));
        eq(List.of("1.21.5-pre1"),
                ids(catalog.select(MinecraftVersions.Kind.PRE_RELEASE)));
        eq("https://example.invalid/1.8.9.json", catalog.urlFor("1.8.9"));
        eq("c5", catalog.byId("1.8.9").sha1());
        eq("release", catalog.byId("1.8.9").typeLabel());
        eq("pre-release", catalog.byId("1.21.5-pre1").typeLabel());
        eq("snapshot", catalog.byId("26w05a").typeLabel());
        try {
            catalog.urlFor("no-such-version");
            throw new AssertionError("urlFor must fail for versions outside the manifest");
        } catch (IOException expected) {
            // Expected.
        }
        for (String malformed : List.of("not json at all", "{\"versions\":[]}", "null")) {
            try {
                MinecraftVersions.parse(malformed);
                throw new AssertionError("parse must reject malformed manifest: " + malformed);
            } catch (IOException expected) {
                // Expected.
            }
        }
    }

    /** A cached manifest younger than the stale window is used without network access. */
    private static void testLoadFromCache() throws Exception {
        Path root = Files.createTempDirectory("phantom catalog cache ");
        try {
            Path cache = root.resolve("versions").resolve("version_manifest_v2.json");
            Files.createDirectories(cache.getParent());
            Files.writeString(cache, MANIFEST, StandardCharsets.UTF_8);
            MinecraftVersions.Catalog loaded = MinecraftVersions.load(root);
            eq("26w05a", loaded.entries().get(0).id());
        } finally {
            delete(root);
        }
    }

    private static void testJavaMapping() {
        // Weekly snapshot ids are bracketed by snapshot year; the resolved JSON corrects precisely.
        eq(25, JavaRuntime.minimumMajorForMinecraft("26w02a"));
        eq(25, JavaRuntime.minimumMajorForMinecraft("26w05a"));
        eq(21, JavaRuntime.minimumMajorForMinecraft("25w46a"));
        eq(21, JavaRuntime.minimumMajorForMinecraft("21w03a"));
        eq(17, JavaRuntime.minimumMajorForMinecraft("20w45a"));
        eq(8, JavaRuntime.minimumMajorForMinecraft("15w31a"));
        // Pre-releases and RCs of ordinary releases carry the game version in their id.
        eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.5-pre1"));
        eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.5-rc3"));
        eq(8, JavaRuntime.minimumMajorForMinecraft("1.8.9-rc1"));
        eq(8, JavaRuntime.minimumMajorForMinecraft("1.12-pre2"));
        // Established release mapping still holds.
        eq(8, JavaRuntime.minimumMajorForMinecraft("1.8.9"));
        eq(8, JavaRuntime.minimumMajorForMinecraft("1.12.2"));
        eq(16, JavaRuntime.minimumMajorForMinecraft("1.17"));
        eq(17, JavaRuntime.minimumMajorForMinecraft("1.18"));
        eq(21, JavaRuntime.minimumMajorForMinecraft("1.20.5"));
        eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.1"));
        eq(25, JavaRuntime.minimumMajorForMinecraft("26.3"));
        // Loader profile ids around snapshots and releases.
        eq(21, JavaRuntime.minimumMajorForMinecraft("fabric-loader-0.16.9+25w46a-25w46a"));
        eq(25, JavaRuntime.minimumMajorForMinecraft("26.3-forge-66.1.9"));

        // The version JSON's javaVersion field is authoritative when present.
        eq(16, JavaRuntime.minimumMajorForVersionJson(
                Map.of("javaVersion", Map.of("majorVersion", 16)), "1.8.9"));
        eq(25, JavaRuntime.minimumMajorForVersionJson(
                Map.of("javaVersion", Map.of("component", "java-runtime-epsilon", "majorVersion", 25)),
                "1.8.9"));
        // Absent (pre-1.13 JSONs) or malformed falls back to the id heuristic.
        eq(8, JavaRuntime.minimumMajorForVersionJson(Map.of(), "1.8.9"));
        eq(21, JavaRuntime.minimumMajorForVersionJson(null, "1.21.1"));
        eq(21, JavaRuntime.minimumMajorForVersionJson(
                Map.of("javaVersion", Map.of("majorVersion", -5)), "1.21.1"));

        // Java version string parsing, including the legacy 1.8.0_301 scheme.
        eq(8, JavaRuntime.majorOf("1.8.0_301"));
        eq(17, JavaRuntime.majorOf("17.0.2"));
        eq(21, JavaRuntime.majorOf("21.0.5"));
        eq(25, JavaRuntime.majorOf("25"));
        eq(0, JavaRuntime.majorOf(null));
        eq(0, JavaRuntime.majorOf("unknown"));
    }

    /** Custom catalog picks appear in the Version box; folder names may differ from the version id. */
    private static void testDetectVersionsExtras() throws Exception {
        Path root = Files.createTempDirectory("phantom catalog extras ");
        try {
            MinecraftInstall install = new MinecraftInstall(root, message -> { });
            // An installed profile whose folder name does not match its JSON id (bug: was listed
            // but could never resolve).
            Path odd = Files.createDirectories(root.resolve("versions").resolve("odd-folder"));
            write(odd.resolve("odd-folder.json"), """
                    {
                      "id": "1.21.5-rc1",
                      "mainClass": "net.minecraft.client.main.Main",
                      "assets": "17"
                    }
                    """);

            List<MinecraftInstall.VersionEntry> entries =
                    install.detectVersions(List.of("25w46a", "bogus id", "1.21.5-rc1"));
            eq(List.of("1.21.1", "26.3", "1.8.9", "1.21.5-rc1", "25w46a"),
                    entries.stream().map(entry -> entry.id).toList());
            MinecraftInstall.VersionEntry rc = entries.get(3);
            if (!rc.installed) {
                throw new AssertionError("the odd-folder profile must be listed as installed");
            }
            if (install.resolveVersionLocal("1.21.5-rc1") == null) {
                throw new AssertionError("a mismatched folder name must still resolve locally");
            }
            if (install.resolveVersionLocal("25w46a") != null) {
                throw new AssertionError("a catalog-only version must not resolve without files");
            }
            // The no-arg overload stays compatible with older callers: supported + installed only.
            List<MinecraftInstall.VersionEntry> plain = install.detectVersions();
            eq(List.of("1.21.1", "26.3", "1.8.9", "1.21.5-rc1"),
                    plain.stream().map(entry -> entry.id).toList());
        } finally {
            delete(root);
        }
    }

    /** Builds a 1.8.9 launch command offline using the real 1.8.9 JSON shape (no arguments object). */
    private static void testLegacyPrepare() throws Exception {
        Path root = Files.createTempDirectory("phantom legacy 1.8.9 ");
        try {
            String os = osName();
            String other = os.equals("windows") ? "linux" : "windows";
            Path dir = Files.createDirectories(root.resolve("versions").resolve("1.8.9"));
            write(dir.resolve("1.8.9.json"), LEGACY_JSON.replace("@OS@", os).replace("@OTHER@", other));
            Files.writeString(dir.resolve("1.8.9.jar"), "fake", StandardCharsets.UTF_8);
            Path libraries = root.resolve("libraries");
            write(libraries.resolve("com/example/legacy/1.0/legacy-1.0.jar"), "x");
            write(libraries.resolve("org/example/lwjgl/2.9.4/lwjgl-2.9.4.jar"), "x");
            write(libraries.resolve(
                    "org/example/lwjgl/2.9.4/lwjgl-2.9.4-natives-" + os + ".jar"), "x");
            Path index = root.resolve("assets").resolve("indexes").resolve("1.8.json");
            Files.createDirectories(index.getParent());
            Files.writeString(index, "{\"objects\":{}}", StandardCharsets.UTF_8);

            MinecraftInstall install = new MinecraftInstall(root, message -> { });
            MinecraftInstall.ResolvedVersion v = install.resolveVersion("1.8.9", null);
            eq("1.8.9", v.minecraftVersion);
            eq("net.minecraft.client.main.Main", v.mainClass);
            eq("1.8", v.assetId);
            eq(8, v.requiredJavaMajor); // Pre-1.13 JSON: no javaVersion, id-based fallback.

            AuthResult session = new AuthResult("tester", "00000000-0000-0000-0000-000000000000",
                    "token", "", "", Long.MAX_VALUE);
            Path instance = Files.createDirectories(root.resolve("instances/1.8.9-vanilla"));
            MinecraftInstall.Preparation prep = install.prepare(v, session, 2048, "", null, null,
                    null, List.of(), List.of(), instance);

            String command = String.join(" ", prep.command);
            // Legacy minecraftArguments expanded with the modern auth placeholders.
            require(command.contains("--username tester"), "username missing: " + command);
            require(command.contains("--accessToken token"), "token missing: " + command);
            require(command.contains("--userType msa"), "userType missing: " + command);
            require(command.contains("--versionType release"), "versionType missing: " + command);
            require(command.contains("--assetIndex 1.8"), "asset index missing: " + command);
            require(command.contains("net.minecraft.client.main.Main"), "main class missing");
            // No arguments.jvm in the JSON: the launcher synthesizes -cp and -Djava.library.path.
            int cp = prep.command.indexOf("-cp");
            require(cp >= 0, "no -cp synthesized for the legacy version");
            String classpath = prep.command.get(cp + 1);
            require(classpath.contains("1.8.9.jar"), "client jar missing from classpath");
            require(classpath.contains("legacy-1.0.jar"), "legacy library missing");
            require(classpath.contains("lwjgl-2.9.4.jar"), "lwjgl artifact missing from classpath");
            // Natives classifier jars are extracted to the natives directory, never classpath entries.
            require(!classpath.contains("natives-" + os + ".jar"), "natives classifier leaked onto classpath");
            require(!classpath.contains("natives-" + other + ".jar"), "wrong-os native leaked");
            Path nativesDir = dir.resolve("natives-1.8.9").toAbsolutePath();
            require(prep.command.contains("-Djava.library.path=" + nativesDir),
                    "java.library.path missing: " + command);
            if (!Files.isDirectory(nativesDir)) {
                throw new AssertionError("natives directory was not created for the legacy version");
            }
        } finally {
            delete(root);
        }
    }

    /** A snapshot JSON's javaVersion.majorVersion decides the required runtime. */
    private static void testSnapshotJavaVersion() throws Exception {
        Path root = Files.createTempDirectory("phantom snapshot java ");
        try {
            MinecraftInstall install = new MinecraftInstall(root, message -> { });
            write(root.resolve("versions").resolve("25w46a").resolve("25w46a.json"), """
                    {
                      "id": "25w46a",
                      "mainClass": "net.minecraft.client.main.Main",
                      "javaVersion": { "component": "java-runtime-delta", "majorVersion": 21 },
                      "assets": "40",
                      "assetIndex": { "id": "40", "url": "https://example.invalid/40.json", "sha1": "", "size": 0 },
                      "downloads": { "client": { "url": "https://example.invalid/25w46a.jar", "sha1": "", "size": 4 } },
                      "arguments": { "game": ["--username", "${auth_player_name}"], "jvm": ["-cp", "${classpath}"] },
                      "libraries": []
                    }
                    """);
            MinecraftInstall.ResolvedVersion snapshot = install.resolveVersionLocal("25w46a");
            if (snapshot == null) {
                throw new AssertionError("the 25w46a fixture must resolve locally");
            }
            eq("25w46a", snapshot.minecraftVersion);
            eq(21, snapshot.requiredJavaMajor);
        } finally {
            delete(root);
        }
    }

    private static List<String> ids(List<MinecraftVersions.Entry> entries) {
        return entries.stream().map(MinecraftVersions.Entry::id).toList();
    }

    private static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) return "windows";
        if (os.contains("mac") || os.contains("darwin")) return "osx";
        return "linux";
    }

    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static void delete(Path root) throws Exception {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    /** The real manifest shape, trimmed to one entry per version kind. */
    private static final String MANIFEST = """
            {
              "latest": { "release": "1.21.13", "snapshot": "26w05a" },
              "versions": [
                { "id": "26w05a", "type": "snapshot", "url": "https://example.invalid/26w05a.json",
                  "sha1": "c1", "time": "2026-02-04T10:00:00+00:00", "releaseTime": "2026-02-04T10:00:00+00:00" },
                { "id": "1.21.13", "type": "release", "url": "https://example.invalid/1.21.13.json",
                  "sha1": "c2", "time": "2026-01-20T10:00:00+00:00", "releaseTime": "2026-01-20T10:00:00+00:00" },
                { "id": "1.21.5-pre1", "type": "snapshot", "url": "https://example.invalid/1.21.5-pre1.json",
                  "sha1": "c3", "time": "2025-03-18T12:00:00+00:00", "releaseTime": "2025-03-18T12:00:00+00:00" },
                { "id": "1.8.9", "type": "release", "url": "https://example.invalid/1.8.9.json",
                  "sha1": "c5", "time": "2015-12-09T10:15:16+00:00", "releaseTime": "2015-12-09T10:15:16+00:00" },
                { "id": "15w31a", "type": "snapshot", "url": "https://example.invalid/15w31a.json",
                  "sha1": "c4", "time": "2015-07-29T12:00:00+00:00", "releaseTime": "2015-07-29T12:00:00+00:00" },
                { "id": "1.8.8", "type": "release", "url": "https://example.invalid/1.8.8.json",
                  "sha1": "c6", "time": "2015-12-07T10:00:00+00:00", "releaseTime": "2015-12-07T10:00:00+00:00" },
                { "id": "b1.7.3", "type": "old_beta", "url": "https://example.invalid/b173.json",
                  "sha1": "c7", "time": "2011-07-07T10:00:00+00:00", "releaseTime": "2011-07-07T10:00:00+00:00" },
                { "id": "rd-132211", "type": "old_alpha", "url": "https://example.invalid/rd.json",
                  "sha1": "c8", "time": "2009-05-13T10:00:00+00:00", "releaseTime": "2009-05-13T10:00:00+00:00" }
              ]
            }
            """;

    /** The real 1.8.9 shape: minecraftArguments instead of an arguments object, natives classifiers. */
    private static final String LEGACY_JSON = """
            {
              "id": "1.8.9",
              "mainClass": "net.minecraft.client.main.Main",
              "assets": "1.8",
              "assetIndex": { "id": "1.8", "url": "https://example.invalid/1.8.json", "sha1": "", "size": 0 },
              "downloads": { "client": { "url": "https://example.invalid/1.8.9.jar", "sha1": "", "size": 4 } },
              "minecraftArguments": "--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userType ${user_type} --versionType ${version_type}",
              "libraries": [
                { "name": "com.example:legacy:1.0", "downloads": { "artifact": { "path": "com/example/legacy/1.0/legacy-1.0.jar", "url": "https://example.invalid/legacy.jar", "sha1": "", "size": 1 } } },
                { "name": "org.example:lwjgl:2.9.4:natives-@OS@", "rules": [{ "action": "allow", "os": { "name": "@OS@" } }],
                  "natives": { "@OS@": "natives-@OS@" },
                  "downloads": {
                    "artifact": { "path": "org/example/lwjgl/2.9.4/lwjgl-2.9.4.jar", "url": "https://example.invalid/lwjgl.jar", "sha1": "", "size": 1 },
                    "classifiers": { "natives-@OS@": { "path": "org/example/lwjgl/2.9.4/lwjgl-2.9.4-natives-@OS@.jar", "url": "https://example.invalid/natives.jar", "sha1": "", "size": 1 } }
                  } }
              ]
            }
            """;

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void eq(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
