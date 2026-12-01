package phantom.launcher;

import java.nio.file.Path;

/** Offline test for the per-(version, loader) sandbox layout and loader detection. */
public class InstancesTest {
    public static void main(String[] args) {
        // Loader family is detected from the id first (Forge and NeoForge share BootstrapLauncher).
        eq(Instances.NEOFORGE, Instances.loaderFamily("neoforge-21.1.268", "cpw.mods.bootstraplauncher.BootstrapLauncher"));
        eq(Instances.FORGE, Instances.loaderFamily("1.20.1-forge-47.2.0", "cpw.mods.bootstraplauncher.BootstrapLauncher"));
        eq(Instances.FORGE, Instances.loaderFamily("1.21.1-forge-52.1.0", "net.minecraftforge.bootstrap.ForgeBootstrap"));
        eq(Instances.FABRIC, Instances.loaderFamily("fabric-loader-0.16.10-1.21.1", "net.fabricmc.loader.impl.launch.knot.KnotClient"));
        eq(Instances.VANILLA, Instances.loaderFamily("1.21.1", "net.minecraft.client.main.Main"));
        eq(Instances.VANILLA, Instances.loaderFamily("1.8.9", "net.minecraft.client.main.Main"));
        // Main-class fallbacks when the id is generic.
        eq(Instances.NEOFORGE, Instances.loaderFamily("custom", "cpw.mods.bootstraplauncher.BootstrapLauncher"));
        eq(Instances.FABRIC, Instances.loaderFamily("custom", "net.fabricmc.loader.impl.launch.knot.KnotClient"));

        // Distinct sandboxes per version and per loader; shared base directory.
        // The base must be absolute: on Windows, Path.of("/game") is drive-relative and
        // Instances.dir's toAbsolutePath() anchors it to the current drive, so the expectation
        // would otherwise depend on which drive the test runs from.
        Path base = Path.of(System.getProperty("user.dir"), "game");
        Path neo = Instances.dir(base, "1.21.1", Instances.NEOFORGE);
        Path fab = Instances.dir(base, "1.21.1", Instances.FABRIC);
        Path vanilla = Instances.dir(base, "1.21.1", Instances.VANILLA);
        Path legacy = Instances.dir(base, "1.8.9", Instances.VANILLA);
        eq(base.resolve("instances").resolve("1.21.1-neoforge"), neo);
        if (neo.equals(fab) || neo.equals(vanilla) || vanilla.equals(legacy)) {
            throw new AssertionError("sandboxes must differ across versions and loaders");
        }

        // Loader-specific Phantom config sub-directories.
        eq("phantom", Instances.configDirName(Instances.NEOFORGE));
        eq("phantom-fabric", Instances.configDirName(Instances.FABRIC));
        eq("phantom-forge", Instances.configDirName(Instances.FORGE));
        eq("phantom", Instances.configDirName(Instances.VANILLA));

        // Vanilla version detection and path-segment sanitization.
        eq("1.21.1", Instances.vanillaVersion("1.21.1"));
        eq("1.8.9", Instances.vanillaVersion("1.8.9"));
        if (Instances.vanillaVersion("neoforge-21.1.268") != null) {
            throw new AssertionError("loader id is not a vanilla version");
        }
        eq("1.21.1-neoforge", Instances.dir(base, "1.21.1", Instances.NEOFORGE).getFileName().toString());
        eq("a_b_c", Instances.safe("a/b c"));
        eq("unknown", Instances.safe("  "));

        System.out.println("InstancesTest PASS");
    }

    private static void eq(Object expected, Object actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
