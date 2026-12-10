package phantom.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/** Offline test for year-based Minecraft versions such as 26.3 and their Java 25 requirement. */
public class ModernVersionTest {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom modern test ");
        try {
            eq(List.of("1.21.1", "26.3", "1.8.9"), LauncherConfig.SUPPORTED_VERSIONS);
            MinecraftInstall install = new MinecraftInstall(root, message -> { });
            eq(LauncherConfig.SUPPORTED_VERSIONS,
                    install.detectVersions().stream().map(entry -> entry.id).limit(3).toList());

            // Minecraft 26.1+ uses the year-based scheme and needs Java 25, including loader profile ids.
            eq(25, JavaRuntime.minimumMajorForMinecraft("26.3"));
            eq(25, JavaRuntime.minimumMajorForMinecraft("26.1.2"));
            eq(25, JavaRuntime.minimumMajorForMinecraft("fabric-loader-0.20.1-26.3"));
            eq(25, JavaRuntime.minimumMajorForMinecraft("neoforge-26.3.0.119"));
            eq(25, JavaRuntime.minimumMajorForMinecraft("26.3-forge-66.1.9"));
            eq(25, JavaRuntime.minimumMajorForMinecraft("26.4"));
            eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.1"));
            // Loader versions (Forge 52.x, LWJGL 3.x, ...) are not Minecraft versions and must not force Java 25.
            eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.1-forge-52.1.2"));
            eq(21, JavaRuntime.minimumMajorForMinecraft("1.21.1-forge-52.1.26"));
            eq(17, JavaRuntime.minimumMajorForMinecraft("1.20.4"));

            // NeoForge appends a fourth component for two-part year versions.
            eq("26.3.0", ModLoaderInstaller.neoForgePrefix("26.3"));
            eq("26.1.0", ModLoaderInstaller.neoForgePrefix("26.1"));
            eq("26.1.2", ModLoaderInstaller.neoForgePrefix("26.1.2"));
            eq("21.1", ModLoaderInstaller.neoForgePrefix("1.21.1"));
            eq("20.0", ModLoaderInstaller.neoForgePrefix("1.20"));
            try {
                ModLoaderInstaller.neoForgePrefix("1.8.9");
                throw new AssertionError("NeoForge 1.8.9 should be rejected");
            } catch (IOException expected) {
                // Expected: NeoForge has no 1.8.9 build.
            }

            // Modern versions get their own sandbox, and Phantom only launches its mod on releases it
            // ships builds for (1.21-1.21.11 and 26.1-26.3); other versions run without it.
            eq("26.3", Instances.vanillaVersion("26.3"));
            eq("26.3-vanilla", Instances.dir(root, "26.3", Instances.VANILLA).getFileName().toString());
            eq("26.3-fabric", Instances.dir(root, "26.3", Instances.FABRIC).getFileName().toString());
            if (!PhantomMods.supports("1.21.1") || !PhantomMods.supports("26.3") || !PhantomMods.supports("1.21")
                    || PhantomMods.supports("26.4") || PhantomMods.supports("1.8.9") || PhantomMods.supports(null)) {
                throw new AssertionError("Phantom support detection is wrong");
            }

            testModernPrepare(install, root);

            System.out.println("ModernVersionTest PASS");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    /** Builds a 26.3 launch command offline using the real 26.3 JSON shape. */
    private static void testModernPrepare(MinecraftInstall install, Path root) throws Exception {
        String os = osName();          // windows | osx | linux (matches MinecraftInstall)
        String other = os.equals("windows") ? "linux" : "windows";
        Path versions = Files.createDirectories(root.resolve("versions"));
        Path dir = Files.createDirectories(versions.resolve("26.3"));
        String json = MODERN_JSON.replace("@OS@", os).replace("@OTHER@", other);
        Files.writeString(dir.resolve("26.3.json"), json, java.nio.charset.StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("26.3.jar"), "fake", java.nio.charset.StandardCharsets.UTF_8);
        // Pre-place every library (Maven layout) so prepare() stays offline; sha1 blank + non-empty = cached.
        Path libraries = Files.createDirectories(root.resolve("libraries"));
        Path normalDir = Files.createDirectories(libraries.resolve("com/example/normal/1.0"));
        Files.writeString(normalDir.resolve("normal-1.0.jar"), "x", java.nio.charset.StandardCharsets.UTF_8);
        Path lwjglDir = Files.createDirectories(libraries.resolve("org/lwjgl/lwjgl/3.4.3"));
        Files.writeString(lwjglDir.resolve("lwjgl-3.4.3-natives-" + os + ".jar"), "x", java.nio.charset.StandardCharsets.UTF_8);
        // Asset index: pre-created empty, Net.download returns immediately for a cached file.
        Path index = root.resolve("assets").resolve("indexes").resolve("34.json");
        Files.createDirectories(index.getParent());
        Files.writeString(index, "{\"objects\":{}}", java.nio.charset.StandardCharsets.UTF_8);

        MinecraftInstall.ResolvedVersion v = install.resolveVersion("26.3", null);
        eq("26.3", v.minecraftVersion);
        eq("net.minecraft.client.main.Main", v.mainClass);
        eq("34", v.assetId);

        AuthResult session = new AuthResult("tester", "00000000-0000-0000-0000-000000000000", "token", "", "", Long.MAX_VALUE);
        Path instance = Files.createDirectories(root.resolve("instances/26.3-vanilla"));
        MinecraftInstall.Preparation prep = install.prepare(v, session, 2048, "", null, null, null, List.of(), List.of(), instance);

        String command = String.join(" ", prep.command);
        require(command.contains("--enable-native-access=ALL-UNNAMED"), "missing native access: " + command);
        require(command.contains("-XX:StackShadowPages=32"), "missing stack shadow pages: " + command);
        int cp = prep.command.indexOf("-cp");
        require(cp >= 0, "no -cp in " + prep.command);
        String classpath = prep.command.get(cp + 1);
        require(classpath.contains("26.3.jar"), "client jar missing from classpath");
        require(classpath.contains("com" + java.io.File.separator + "example" + java.io.File.separator + "normal"), "normal library missing");
        require(classpath.contains("natives-" + os + ".jar"), "native classifier jar should be on the classpath");
        require(!classpath.contains("natives-" + other + ".jar"), "wrong-os native leaked");
        String nativesRoot = dir.resolve("natives-26.3").toAbsolutePath().toString();
        // The version JSON uses forward slashes; MinecraftInstall only substitutes ${natives_directory}.
        require(command.contains("-Djava.library.path=" + nativesRoot + "/java"), "natives dir not expanded: " + command);
        require(command.contains("-Djna.tmpdir=" + nativesRoot + "/jna"), "jna tmp not expanded");
        require(command.contains("net.minecraft.client.main.Main"), "main class missing");
    }

    private static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) return "windows";
        if (os.contains("mac") || os.contains("darwin")) return "osx";
        return "linux";
    }

    private static final String MODERN_JSON = """
            {
              "id": "26.3",
              "mainClass": "net.minecraft.client.main.Main",
              "javaVersion": { "component": "java-runtime-epsilon", "majorVersion": 25 },
              "assets": "34",
              "assetIndex": { "id": "34", "url": "https://example.invalid/34.json", "sha1": "", "size": 0 },
              "downloads": { "client": { "url": "https://example.invalid/26.3.jar", "sha1": "", "size": 4 } },
              "arguments": {
                "game": ["--username", "${auth_player_name}", "--version", "${version_name}", "--gameDir", "${game_directory}",
                         "--assetsDir", "${assets_root}", "--assetIndex", "${assets_index_name}"],
                "jvm": [
                  { "rules": [{ "action": "allow", "os": { "name": "osx" } }], "value": ["-XstartOnFirstThread"] },
                  { "rules": [{ "action": "allow", "os": { "name": "windows" } }], "value": "-XX:HeapDumpPath=x" },
                  { "rules": [{ "action": "allow", "os": { "arch": "x86" } }], "value": ["-Xss1M"] },
                  "-XX:StackShadowPages=32",
                  "--enable-native-access=ALL-UNNAMED",
                  "--add-exports", "java.base/jdk.internal.misc=ALL-UNNAMED",
                  "-Djava.library.path=${natives_directory}/java",
                  "-Djna.tmpdir=${natives_directory}/jna",
                  "-Dorg.lwjgl.system.SharedLibraryExtractPath=${natives_directory}/lwjgl",
                  "-Dio.netty.native.workdir=${natives_directory}/netty",
                  "-Dminecraft.launcher.brand=${launcher_name}",
                  "-Dminecraft.launcher.version=${launcher_version}",
                  "-cp", "${classpath}"
                ]
              },
              "libraries": [
                { "name": "com.example:normal:1.0", "downloads": { "artifact": { "path": "com/example/normal/1.0/normal-1.0.jar", "url": "https://example.invalid/normal-1.0.jar", "sha1": "", "size": 1 } } },
                { "name": "org.lwjgl:lwjgl:3.4.3:natives-@OS@", "rules": [{ "action": "allow", "os": { "name": "@OS@" } }], "downloads": { "artifact": { "path": "org/lwjgl/lwjgl/3.4.3/lwjgl-3.4.3-natives-@OS@.jar", "url": "https://example.invalid/lwjgl-natives.jar", "sha1": "", "size": 1 } } },
                { "name": "org.lwjgl:lwjgl:3.4.3:natives-@OTHER@", "rules": [{ "action": "allow", "os": { "name": "@OTHER@" } }], "downloads": { "artifact": { "path": "org/lwjgl/lwjgl/3.4.3/lwjgl-3.4.3-natives-@OTHER@.jar", "url": "https://example.invalid/other.jar", "sha1": "", "size": 1 } } }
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
