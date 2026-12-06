package phantom.launcher;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Per-(Minecraft version, mod loader) sandbox layout.
 *
 * <p>Each combination runs in its own instance directory under {@code <gameDir>/instances/}, so the
 * mods folder, Phantom config, saves, options and resource packs of one version/loader never leak
 * into another (for example NeoForge 1.21.1 vs Fabric 1.21.1 vs vanilla 1.8.9). Shared, read-only
 * game data — versions, libraries, assets and natives — stays in the base game directory; only the
 * runtime {@code --gameDir} (and the process working directory) points at the instance.
 */
public final class Instances {
    public static final String VANILLA = "vanilla";
    public static final String FABRIC = "fabric";
    public static final String NEOFORGE = "neoforge";
    public static final String FORGE = "forge";

    /** Folder under the base game directory that holds every sandbox. */
    public static final String ROOT = "instances";

    private static final Pattern VANILLA_VERSION = Pattern.compile("\\d+\\.\\d+(\\.\\d+)?");
    private static final Pattern UNSAFE = Pattern.compile("[^A-Za-z0-9._+-]");

    private Instances() {
    }

    /**
     * The loader family a resolved profile actually launches. The id is checked first because Forge
     * 1.17-1.20.x and NeoForge share the {@code BootstrapLauncher} main class; the id tells them apart.
     */
    public static String loaderFamily(String id, String mainClass) {
        String text = ((id == null ? "" : id) + " " + (mainClass == null ? "" : mainClass))
                .toLowerCase(Locale.ROOT);
        if (text.contains("neoforge") || text.contains("neo-forge")) {
            return NEOFORGE;
        }
        if (text.contains("fabric")) {
            return FABRIC;
        }
        if (text.contains("forge")) {
            return FORGE;
        }
        if ("cpw.mods.bootstraplauncher.BootstrapLauncher".equals(mainClass)) {
            return NEOFORGE;
        }
        if ("net.minecraftforge.bootstrap.ForgeBootstrap".equals(mainClass)) {
            return FORGE;
        }
        if ("net.fabricmc.loader.impl.launch.knot.KnotClient".equals(mainClass)) {
            return FABRIC;
        }
        return VANILLA;
    }

    /** The sandbox directory for a Minecraft version and loader family. */
    public static Path dir(Path gameDir, String minecraftVersion, String family) {
        String name = safe(minecraftVersion) + "-" + safe(family);
        return gameDir.toAbsolutePath().normalize().resolve(ROOT).resolve(name);
    }

    /** The Phantom config sub-directory a loader family writes inside its instance. */
    public static String configDirName(String family) {
        return switch (family == null ? VANILLA : family) {
            case FABRIC -> "phantom-fabric";
            case FORGE -> "phantom-forge";
            default -> "phantom";
        };
    }

    /** Returns the id when it is a plain vanilla Minecraft version (e.g. {@code 1.21.1}), else null. */
    public static String vanillaVersion(String id) {
        return id != null && VANILLA_VERSION.matcher(id).matches() ? id : null;
    }

    /**
     * The version the launcher's Version box should show after the Mod loader box changes, so the two
     * boxes agree about what will launch. {@code wantedFamily} is {@link #VANILLA} for "None".
     * <ul>
     *   <li>Vanilla: a loader profile is replaced by its Minecraft version; a plain version is kept.</li>
     *   <li>A loader: a version on another loader is replaced by that loader's installed profile for the
     *       same Minecraft version when one is listed, otherwise by the plain Minecraft version, which the
     *       launcher upgrades at launch. A version already on that loader is kept.</li>
     * </ul>
     *
     * @param available ids listed in the Version box
     * @param minecraftVersionOf the base Minecraft version of an id (plain id or a profile's parent), or null
     * @return the id to select, or null when the current selection should stay
     */
    public static String versionForLoader(String wantedFamily, String currentId, List<String> available,
                                          Function<String, String> minecraftVersionOf) {
        if (wantedFamily == null || currentId == null || available == null) {
            return null;
        }
        if (wantedFamily.equals(loaderFamily(currentId, null))) {
            return null;
        }
        String minecraft = minecraftVersionOf.apply(currentId);
        if (minecraft == null) {
            return null;
        }
        if (VANILLA.equals(wantedFamily)) {
            return available.contains(minecraft) ? minecraft : null;
        }
        for (String id : available) {
            if (wantedFamily.equals(loaderFamily(id, null)) && minecraft.equals(minecraftVersionOf.apply(id))) {
                return id;
            }
        }
        return available.contains(minecraft) && !minecraft.equals(currentId) ? minecraft : null;
    }

    /** A safe single path segment for instance names built from version/loader tokens. */
    public static String safe(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        String cleaned = UNSAFE.matcher(value.trim()).replaceAll("_");
        // Windows reserves device names even with extensions (CON, NUL, CON.txt, ...).
        String stem = cleaned.contains(".") ? cleaned.substring(0, cleaned.indexOf('.'))
                : cleaned;
        if (RESERVED_WINDOWS_NAMES.contains(stem.toUpperCase(Locale.ROOT))) {
            cleaned = "_" + cleaned;
        }
        while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1); // Windows strips these silently.
        }
        return cleaned.isBlank() ? "unknown" : cleaned;
    }

    private static final List<String> RESERVED_WINDOWS_NAMES = List.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");
}
