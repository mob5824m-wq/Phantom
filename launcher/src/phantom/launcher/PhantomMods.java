package phantom.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Turns the Phantom hacked client on or off for a sandbox instance.
 *
 * <p>The launcher's master switch has to work even when a Phantom jar was copied into the
 * instance's {@code mods/} folder by a previous launch or by <strong>Install / Update</strong>.
 * Rather than deleting the jar, it is parked with a {@code .phantom-off} suffix, which no loader
 * scans. Turning the switch back on restores exactly the jars the switch parked, so a jar the user
 * disabled with the Mods tab's own {@code .disabled} suffix is left alone.
 */
final class PhantomMods {
    /**
     * The Minecraft versions Phantom Client is built for (must match the build matrix in
     * {@code .github/workflows/build.yml} and the tables in the mod build scripts), newest first.
     */
    private static final List<String> SUPPORTED = List.of(
            "26.3", "26.2", "26.1",
            "1.21.11", "1.21.10", "1.21.9", "1.21.8", "1.21.7", "1.21.6", "1.21.5", "1.21.4",
            "1.21.3", "1.21.2", "1.21.1", "1.21");

    private static final Pattern PARKED = Pattern.compile("(?i)\\.phantom-off(?:-\\d+)?$");

    private PhantomMods() {}

    /** True when Phantom Client has a build for this Minecraft version. */
    static boolean supports(String minecraftVersion) {
        return minecraftVersion != null && SUPPORTED.contains(minecraftVersion);
    }

    /** The supported Minecraft versions, for user-facing messages. */
    static List<String> supportedVersions() {
        return SUPPORTED;
    }

    /**
     * Applies the master switch to an instance's {@code mods/} folder.
     *
     * @return {@code true} when at least one jar was moved
     */
    static boolean setEnabled(Path instanceDir, boolean enabled, Consumer<String> log) {
        if (instanceDir == null) return false;
        Path mods = instanceDir.resolve("mods");
        if (!Files.isDirectory(mods)) return false;

        List<Path> candidates = new ArrayList<>();
        try (var files = Files.list(mods)) {
            files.filter(Files::isRegularFile)
                    .filter(PhantomMods::couldBePhantom)
                    .filter(PhantomMods::isPhantom)
                    .sorted()
                    .forEach(candidates::add);
        } catch (IOException e) {
            log.accept("Could not inspect installed Phantom jars: " + e.getMessage());
            return false;
        }

        boolean changed = false;
        for (Path jar : candidates) {
            String name = jar.getFileName().toString();
            Matcher parkedMatcher = PARKED.matcher(name);
            boolean parked = parkedMatcher.find();
            try {
                if (enabled) {
                    if (!parked) continue;
                    String restored = name.substring(0, parkedMatcher.start());
                    Path target = jar.resolveSibling(restored);
                    if (Files.exists(target)) {
                        // An enabled copy already exists; leave the parked duplicate in place.
                        continue;
                    }
                    Files.move(jar, target);
                    log.accept("Re-enabled Phantom Client: " + target.getFileName());
                    changed = true;
                } else {
                    if (parked) continue; // Already off.
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".jar")) continue;
                    Path target = jar.resolveSibling(name + ".phantom-off");
                    int suffix = 1;
                    while (Files.exists(target)) {
                        target = jar.resolveSibling(name + ".phantom-off-" + suffix++);
                    }
                    Files.move(jar, target);
                    log.accept("Disabled Phantom Client for this launch: " + target.getFileName());
                    changed = true;
                }
            } catch (IOException e) {
                log.accept("Could not move " + name + ": " + e.getMessage());
            }
        }
        return changed;
    }

    /** Cheap filename check so unrelated mod jars are not opened. */
    private static boolean couldBePhantom(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".jar") || PARKED.matcher(name).find();
    }

    /** True when the archive is a Phantom Client build for any of the supported loaders. */
    private static boolean isPhantom(Path file) {
        if (file == null || !Files.isRegularFile(file)) return false;
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return zip.getEntry("com/phantom/client/PhantomClient.class") != null
                    || zip.getEntry("com/phantom/client/ForgeClient.class") != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
