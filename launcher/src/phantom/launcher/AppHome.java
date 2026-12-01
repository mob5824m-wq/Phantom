package phantom.launcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the launcher's own code lives: the {@code build/classes} directory when run from a checkout,
 * or the jar inside an installed app image ({@code lib/app} on Linux and Windows, {@code Contents/app}
 * on macOS) when packaged. Lets the launcher find resources shipped next to itself, such as the mod
 * jars the installer bundles in {@code mod-jars/}.
 */
public final class AppHome {
    /** Name of the folder, next to the launcher jar, that the installer fills with the built mod jars. */
    public static final String MOD_JARS = "mod-jars";

    private static final Path DIR = locate();

    private AppHome() {
    }

    /** The directory holding the launcher jar (or, from a checkout, its classes), or null if unknown. */
    public static Path dir() {
        return DIR;
    }

    /** {@code <dir>/mod-jars} when the installer bundled mod jars there, else null. */
    public static Path bundledModJars() {
        Path dir = DIR;
        if (dir == null) {
            return null;
        }
        Path modJars = dir.resolve(MOD_JARS);
        return Files.isDirectory(modJars) ? modJars : null;
    }

    /** The bundled {@code mod-jars} folder (when present) followed by the checkout-relative {@code dirs}. */
    public static List<Path> withBundled(String... dirs) {
        List<Path> result = new ArrayList<>();
        Path bundled = bundledModJars();
        if (bundled != null) {
            result.add(bundled);
        }
        for (String dir : dirs) {
            result.add(Path.of(dir));
        }
        return result;
    }

    /** Human-readable location for diagnostics and the {@code --version} self-check. */
    public static String describe() {
        Path dir = DIR;
        if (dir == null) {
            return "unknown location";
        }
        return Files.isDirectory(dir.resolve("phantom/launcher"))
                ? "classes directory " + dir
                : "application directory " + dir;
    }

    private static Path locate() {
        try {
            Path location = Path.of(AppHome.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(location) ? location.getParent() : location;
        } catch (RuntimeException | java.net.URISyntaxException e) {
            return null;
        }
    }
}
