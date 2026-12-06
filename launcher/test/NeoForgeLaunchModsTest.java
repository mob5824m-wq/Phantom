package phantom.launcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Offline test for NeoForge Phantom auto-injection into a sandbox instance. */
public class NeoForgeLaunchModsTest {
    private static final String BOOTSTRAP = "cpw.mods.bootstraplauncher.BootstrapLauncher";

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("phantom neoforge test ");
        try {
            Path jar = root.resolve("phantom-1.0.0.jar");
            writeNeoForgeJar(jar);

            var neo = version("neoforge-21.1.268", "1.21.1", BOOTSTRAP);
            var vanilla = version("1.21.1", "1.21.1", "net.minecraft.client.main.Main");
            var forge = version("1.21.1-forge-52.1.0", "1.21.1", "net.minecraftforge.bootstrap.ForgeBootstrap");
            var oldMc = version("neoforge-20.4.1", "1.20.4", BOOTSTRAP);

            Path instance = root.resolve("instances").resolve("1.21.1-neoforge");
            // Non-NeoForge loaders and other Minecraft versions are left untouched.
            expect(List.of(), NeoForgeLaunchMods.prepare(instance, vanilla, jar.toString(), true, ignored -> { }));
            expect(List.of(), NeoForgeLaunchMods.prepare(instance, forge, jar.toString(), true, ignored -> { }));
            expect(List.of(), NeoForgeLaunchMods.prepare(instance, oldMc, jar.toString(), true, ignored -> { }));
            if (Files.exists(instance.resolve("mods"))) {
                throw new AssertionError("mods folder created for a non-NeoForge launch");
            }

            // NeoForge 1.21.1 auto-injects the jar into the instance mods folder.
            expect(List.of(), NeoForgeLaunchMods.prepare(instance, neo, jar.toString(), true, ignored -> { }));
            Path injected = instance.resolve("mods").resolve("phantom-1.0.0.jar");
            if (!Files.isRegularFile(injected)) throw new AssertionError("Phantom jar was not injected");
            if (Files.size(injected) != Files.size(jar)) throw new AssertionError("injected jar content mismatch");

            // Idempotent: a second launch does not duplicate the install.
            NeoForgeLaunchMods.prepare(instance, neo, jar.toString(), true, ignored -> { });
            if (countPhantom(instance.resolve("mods")) != 1) throw new AssertionError("duplicate injection");

            // An explicit disable in the Mods tab is respected, not undone.
            Files.move(injected, injected.resolveSibling("phantom-1.0.0.jar.disabled"));
            NeoForgeLaunchMods.prepare(instance, neo, jar.toString(), true, ignored -> { });
            if (Files.exists(injected)) throw new AssertionError("a disabled jar was re-enabled");
            if (countPhantom(instance.resolve("mods")) != 1) throw new AssertionError("disabled jar was duplicated");

            System.out.println("NeoForgeLaunchModsTest PASS");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static MinecraftInstall.ResolvedVersion version(String id, String mc, String mainClass) {
        return new MinecraftInstall.ResolvedVersion(id, mc, Map.of(), mainClass, null, null, null);
    }

    private static long countPhantom(Path mods) throws Exception {
        try (var files = Files.list(mods)) {
            return files.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)
                    .matches("phantom-.*\\.jar(?:\\.disabled(?:-\\d+)?)?")).count();
        }
    }

    private static void writeNeoForgeJar(Path jar) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String entry : List.of("META-INF/neoforge.mods.toml", "com/phantom/client/PhantomClient.class")) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.closeEntry();
            }
        }
    }

    private static void expect(List<Path> expected, List<Path> actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
