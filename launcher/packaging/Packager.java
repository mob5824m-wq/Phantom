import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Builds the installable Phantom launcher with {@code jpackage} (JDK 21+; bundle JDK 25+ to launch Minecraft 26.3): a self-contained
 * application image that bundles a Java runtime and the built mod jars, the platform installer(s),
 * and the portable folder - the image, a cross-platform portable jar ({@code java -jar}), the mod
 * jars beside it and {@code run.sh} / {@code run.bat}, which start whichever form is present - plus
 * an archive of that folder. Run from the {@code launcher/} directory via {@code package.sh} /
 * {@code package.bat}, which compile this file into {@code build/tools}.
 *
 * <pre>
 *   java -cp build/tools Packager [--version 1.2.0] [--types deb,rpm | --portable]
 *       [--mod-jars DIR] [--no-mod-jars] [--require-mod-jars] [--dest dist]
 *       [--name Phantom] [--maintainer "Name &lt;email&gt;"]
 * </pre>
 *
 * Default version: {@code PHANTOM_VERSION}, else a {@code v1.2.3}-style {@code GITHUB_REF_NAME}, else
 * {@code mod_version} from {@code ../gradle.properties}. Default types: this platform's installers
 * (skipped with a warning when their build tool - WiX, rpmbuild - is missing; {@code --portable}
 * builds none); the app image, the portable folder and its archive are always produced. The packaged
 * image and the portable jar are smoke-tested by running them with {@code --version}, which verifies
 * the classpath and every dependency jar (and, for the image, the bundled runtime).
 */
public final class Packager {
    private static final String MAIN_CLASS = "phantom.launcher.LauncherApp";
    private static final String LAUNCHER_JAR = "phantom-launcher.jar";
    private static final Pattern NUMERIC_VERSION = Pattern.compile("^(\\d+(?:\\.\\d+){0,3})");
    private static final Pattern MOD_VERSION = Pattern.compile("^\\s*mod_version\\s*=\\s*(.+?)\\s*$", Pattern.MULTILINE);
    private static final Instant FIXED_TIME = Instant.parse("2024-01-01T00:00:00Z");
    /** Stable id Windows needs to recognise upgrades of the same application. */
    private static final String WIN_UPGRADE_UUID = "7f1d5a2e-3b4c-4d8e-9a6b-2c3d4e5f6a7b";

    private static final String OS = osName();
    private static final boolean WINDOWS = OS.equals("windows");
    private static final boolean MAC = OS.equals("macos");

    private final Path base = Path.of("").toAbsolutePath().normalize();
    private final Path classes = base.resolve("build/classes");
    private final Path staging = base.resolve("build/package");
    private final Path iconDir = base.resolve("packaging/icon");
    private final Path javaHome = Path.of(System.getProperty("java.home", ""));

    private String name = "Phantom";
    private String version;
    private String maintainer = "Phantom Client <phantom@localhost>";
    private String arch = archName();
    private Path dest = base.resolve("dist");
    private final List<String> types = new ArrayList<>();
    private final List<Path> modJarDirs = new ArrayList<>();
    private boolean bundleModJars = true;
    private boolean requireModJars = false;

    public static void main(String[] args) {
        int code;
        try {
            code = new Packager().run(args);
        } catch (Exception e) {
            StringBuilder trace = new StringBuilder();
            for (StackTraceElement element : e.getStackTrace()) {
                if (element.getClassName().startsWith("Packager")) {
                    trace.append("    at ").append(element).append(System.lineSeparator());
                }
            }
            report("Packager failed: " + e, trace.toString());
            code = 1;
        }
        if (code != 0) {
            System.exit(code);
        }
    }

    private int run(String[] args) throws Exception {
        parse(args);
        Path jpackage = javaHome.resolve("bin").resolve(WINDOWS ? "jpackage.exe" : "jpackage");
        if (!Files.isRegularFile(jpackage)) {
            return fail("jpackage was not found in " + javaHome + ". Packaging needs a JDK 21+; set JAVA_HOME to it "
                    + "(a JRE cannot package).");
        }
        if (majorVersion(System.getProperty("java.version", "")) < 21) {
            return fail("Packaging needs JDK 21+ (running on Java " + System.getProperty("java.version") + ").");
        }
        if (!Files.isRegularFile(classes.resolve("phantom/launcher/LauncherApp.class"))) {
            return fail("Launcher classes are missing in " + classes + ". Run build.sh --launcher-only first.");
        }
        if (types.isEmpty()) {
            for (String type : defaultTypes()) {
                types.add(type);
            }
        }
        String requested = version != null ? version : resolveVersion();
        version = numericVersion(requested);
        if (version == null) {
            return fail("The app version '" + requested + "' must start with a number such as 1.2.0.");
        }
        System.out.println("Packaging " + name + " " + version + " for " + OS + "-" + arch
                + (bundleModJars ? "" : " (without mod jars)"));

        Path input = staging.resolve("input");
        Path modJars = staging.resolve("mod-jars");
        deleteRecursively(staging);
        Files.createDirectories(input);
        Files.createDirectories(modJars);

        buildLauncherJar(input.resolve(LAUNCHER_JAR));
        try (Stream<Path> libs = Files.list(base.resolve("lib"))) {
            for (Path jar : libs.filter(p -> p.toString().endsWith(".jar")).sorted().toList()) {
                Files.copy(jar, input.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Map<String, List<Path>> bundled = bundleModJars ? collectModJars(modJars) : Map.of();
        if (requireModJars && (bundled.size() < 3)) {
            return fail("Not every mod jar was found to bundle (found " + (bundled.isEmpty() ? "none" : bundled.keySet())
                    + "). Build the NeoForge, Fabric and Forge jars or point --mod-jars at them.");
        }

        // Only our own outputs are removed: the whole dist/ when it is the default, otherwise just the
        // image and archive this run is about to write (jpackage itself replaces existing installers).
        Path image = imageDir();
        if (dest.equals(base.resolve("dist"))) {
            deleteRecursively(dest);
        } else {
            deleteRecursively(image);
        }
        Files.createDirectories(dest);
        List<String> imageArgs = imageArgs(jpackage, input, bundled.isEmpty() ? null : modJars);
        List<String> extras = installerExtras();

        // 1. The unpacked image: what the installers ship and what the portable archive contains.
        run(jpackage, "app-image", imageArgs, extras);
        if (!Files.isDirectory(image)) {
            return fail("jpackage did not produce the application image at " + image);
        }
        smokeTest(image);

        // 2. Platform installers, each independent (a missing tool only costs that installer).
        int failures = 0;
        for (String type : types) {
            if (type.equals("app-image")) {
                continue;
            }
            String missing = missingToolFor(type);
            if (missing != null) {
                System.out.println("WARNING: skipping " + type + " installer: " + missing
                        + " is not installed. The app image and portable archive are still built.");
                continue;
            }
            try {
                run(jpackage, type, imageArgs, extras);
            } catch (IOException | InterruptedException e) {
                failures++;
                report(type + " installer failed: " + e.getMessage().lines().findFirst().orElse(""), e.getMessage());
            }
        }

        // 3. Cross-platform portable jar: launcher classes plus every dependency, merged into one file
        //    that runs with `java -jar` wherever a Java 21+ is installed (any OS and CPU).
        buildPortableJar();

        // 4. The portable folder: the image, the jar, the mod jars beside it (the launcher looks for a
        //    mod-jars/ folder next to its own jar) and run.sh / run.bat, which start whichever is present.
        if (!bundled.isEmpty()) {
            Path modJarsOut = dest.resolve("mod-jars");
            Files.createDirectories(modJarsOut);
            try (Stream<Path> jars = Files.list(modJars)) {
                for (Path jar : jars.sorted().toList()) {
                    Files.copy(jar, modJarsOut.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        List<Path> portable = new ArrayList<>();
        portable.add(image);
        portable.add(dest.resolve("phantom-launcher-" + version + ".jar"));
        if (Files.isDirectory(dest.resolve("mod-jars"))) {
            portable.add(dest.resolve("mod-jars"));
        }
        portable.addAll(writeRunScripts());

        // 5. One archive of the whole portable folder (no installer needed: unpack and run.sh / run.bat).
        writePortableArchive(portable);
        summarize(image);
        return failures == 0 ? 0 : 1;
    }

    /** Copies packaging/run.sh and run.bat (with {@code @NAME@} filled in) beside the image; returns them. */
    private List<Path> writeRunScripts() throws IOException {
        List<Path> written = new ArrayList<>();
        for (String script : List.of("run.sh", "run.bat")) {
            Path source = base.resolve("packaging").resolve(script);
            if (!Files.isRegularFile(source)) {
                System.out.println("WARNING: " + source + " is missing; the portable folder will have no " + script + ".");
                continue;
            }
            Path target = dest.resolve(script);
            Files.writeString(target, Files.readString(source, StandardCharsets.UTF_8).replace("@NAME@", name), StandardCharsets.UTF_8);
            if (script.endsWith(".sh")) {
                target.toFile().setExecutable(true, false);
            }
            written.add(target);
        }
        return written;
    }

    private void parse(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--version" -> version = require(args, ++i, arg);
                case "--name" -> name = require(args, ++i, arg);
                case "--maintainer" -> maintainer = require(args, ++i, arg);
                case "--arch" -> arch = require(args, ++i, arg);
                case "--dest" -> dest = resolvePath(require(args, ++i, arg));
                case "--types" -> {
                    types.clear();
                    for (String type : require(args, ++i, arg).split(",")) {
                        String trimmed = type.trim().toLowerCase(Locale.ROOT);
                        if (!trimmed.isEmpty()) {
                            types.add(trimmed);
                        }
                    }
                }
                case "--mod-jars" -> modJarDirs.add(resolvePath(require(args, ++i, arg)));
                case "--portable" -> {
                    types.clear();
                    types.add("app-image");
                }
                case "--no-mod-jars" -> bundleModJars = false;
                case "--require-mod-jars" -> requireModJars = true;
                case "-h", "--help" -> {
                    System.out.println("Usage: Packager [--version X] [--types a,b | --portable] [--mod-jars DIR]");
                    System.out.println("                [--no-mod-jars] [--require-mod-jars] [--dest DIR] [--name NAME]");
                    System.out.println("                [--maintainer M] [--arch A]");
                    System.out.println("  --portable: no installers, only the portable folder (image, jar, mod-jars, run.sh/run.bat) and its archive");
                    System.out.println("Default types on " + OS + ": " + String.join(", ", defaultTypes())
                            + " (plus app-image, which is always built)");
                    System.exit(0);
                }
                default -> {
                    System.err.println("Unknown option: " + arg);
                    System.exit(2);
                }
            }
        }
    }

    /**
     * Relative paths are taken from the directory the packaging script was started in (the scripts
     * export it as {@code PHANTOM_INVOCATION_DIR} before changing into {@code launcher/}), so
     * {@code bash package.sh --mod-jars mods-dist} means the same thing wherever the script lives.
     */
    private static Path resolvePath(String value) {
        Path path = Path.of(value);
        if (!path.isAbsolute()) {
            String invocationDir = System.getenv("PHANTOM_INVOCATION_DIR");
            if (invocationDir != null && !invocationDir.isBlank()) {
                path = Path.of(invocationDir, value);
            }
        }
        return path.toAbsolutePath().normalize();
    }

    private static String require(String[] args, int index, String option) {
        if (index >= args.length) {
            System.err.println(option + " needs a value");
            System.exit(2);
        }
        return args[index];
    }

    /** The installers jpackage can build on this OS; each is skipped later when its tool is missing. */
    private static List<String> defaultTypes() {
        if (WINDOWS) {
            return List.of("exe", "msi");
        }
        if (MAC) {
            return List.of("dmg", "pkg");
        }
        return List.of("deb", "rpm");
    }

    private static String missingToolFor(String type) {
        return switch (type) {
            case "exe", "msi" -> WINDOWS && !wixFound()
                    ? "WiX 3 (choco install wixtoolset --version 3.14.1, or set the WIX toolset dir on PATH)" : null;
            case "rpm" -> !MAC && !onPath("rpmbuild") ? "rpmbuild (apt install rpm / dnf install rpm-build)" : null;
            case "deb" -> !MAC && !onPath("dpkg-deb") ? "dpkg-deb"
                    : !MAC && !onPath("fakeroot") ? "fakeroot"
                    : !MAC && !onPath("dpkg") ? "dpkg" : null;
            default -> null;
        };
    }

    private static boolean wixFound() {
        if (onPath("candle.exe")) {
            return true;
        }
        for (String variable : List.of("ProgramFiles(x86)", "ProgramFiles")) {
            String root = System.getenv(variable);
            if (root == null || root.isBlank()) {
                continue;
            }
            Path programs = Path.of(root);
            if (!Files.isDirectory(programs)) {
                continue;
            }
            try (Stream<Path> dirs = Files.list(programs)) {
                if (dirs.anyMatch(dir -> dir.getFileName().toString().startsWith("WiX Toolset v")
                        && Files.isRegularFile(dir.resolve("bin/candle.exe")))) {
                    return true;
                }
            } catch (IOException ignored) {
                // Unreadable Program Files: fall through to "not found".
            }
        }
        return false;
    }

    private static boolean onPath(String tool) {
        String path = System.getenv("PATH");
        if (path == null) {
            return false;
        }
        for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
            if (!entry.isBlank() && Files.isExecutable(Path.of(entry.isBlank() ? "." : entry, tool))) {
                return true;
            }
        }
        return false;
    }

    private String resolveVersion() throws IOException {
        String candidate = System.getenv("PHANTOM_VERSION");
        if (numericVersion(candidate) == null) {
            // A ref name is a version only for tags (v1.2.3); on branch and pull-request refs it is a name.
            String ref = System.getenv("GITHUB_REF_NAME");
            candidate = ref != null && ref.trim().matches("^[vV]\\d+(?:\\.\\d+){0,3}$") ? ref.trim() : null;
        }
        if (numericVersion(candidate) == null && Files.isRegularFile(base.resolve("../gradle.properties"))) {
            Matcher matcher = MOD_VERSION.matcher(Files.readString(base.resolve("../gradle.properties"), StandardCharsets.UTF_8));
            candidate = matcher.find() ? matcher.group(1) : null;
        }
        if (numericVersion(candidate) == null) {
            System.out.println("WARNING: could not determine an app version from '" + candidate + "'; using 1.0.0");
            return "1.0.0";
        }
        return candidate;
    }

    /** The leading dotted-number part of {@code raw} ("v1.2.0-beta" becomes "1.2.0"), or null. */
    private static String numericVersion(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher matcher = NUMERIC_VERSION.matcher(raw.trim().replaceFirst("^[vV]", ""));
        return matcher.find() ? matcher.group(1) : null;
    }

    private static int majorVersion(String version) {
        String[] parts = version.split("[.\\-+]");
        try {
            return Integer.parseInt(parts[0]);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private void buildLauncherJar(Path target) throws IOException {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.put(Attributes.Name.MAIN_CLASS, MAIN_CLASS);
        attributes.put(Attributes.Name.IMPLEMENTATION_TITLE, "Phantom Client Launcher");
        attributes.put(Attributes.Name.IMPLEMENTATION_VERSION, version);
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(target), manifest);
             Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                JarEntry entry = new JarEntry(classes.relativize(file).toString().replace(File.separatorChar, '/'));
                entry.setTime(FIXED_TIME.toEpochMilli());
                jar.putNextEntry(entry);
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        System.out.println("Built " + target.getFileName() + " (" + Files.size(target) / 1024 + " KB) from " + classes);
    }

    /** One jar per loader (any depth under the given folders), chosen like the launchers choose: by the metadata and classes inside it. */
    private Map<String, List<Path>> collectModJars(Path into) throws IOException {
        List<Path> dirs = modJarDirs.isEmpty()
                ? List.of(base.resolve("../build/libs"), base.resolve("../fabric/build/libs"), base.resolve("../forge/build/libs"))
                : modJarDirs;
        Map<String, List<Path>> candidates = new LinkedHashMap<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> jars = Files.walk(dir)) { // recursive: sub-folders are fine too
                for (Path jar : jars.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                        .sorted(Comparator.comparing(Path::getFileName).reversed()).toList()) {
                    String loader = loaderOf(jar);
                    if (loader != null) {
                        candidates.computeIfAbsent(loader, key -> new ArrayList<>()).add(jar);
                    }
                }
            }
        }
        Map<String, List<Path>> bundled = new LinkedHashMap<>();
        for (String loader : List.of("neoforge", "fabric", "forge")) {
            List<Path> found = candidates.get(loader);
            if (found == null || found.isEmpty()) {
                System.out.println("WARNING: no " + loader + " Phantom jar found in " + describe(dirs)
                        + "; the installed launcher will report it missing until the Built jar is set.");
                continue;
            }
            List<Path> copied = new ArrayList<>();
            Set<String> seenNames = new HashSet<>();
            for (Path jar : found) {
                String fileName = jar.getFileName().toString();
                if (!seenNames.add(fileName)) {
                    continue;
                }
                Files.copy(jar, into.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
                copied.add(jar);
                System.out.println("Bundling " + loader + " jar: " + jar);
            }
            bundled.put(loader, copied);
        }
        return bundled;
    }

    private static String describe(List<Path> dirs) {
        StringBuilder text = new StringBuilder();
        for (Path dir : dirs) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(dir).append(Files.isDirectory(dir) ? "" : " (missing)");
        }
        return text.toString();
    }

    /** The loader whose metadata the jar carries, provided it also holds Phantom's client classes. */
    private static String loaderOf(Path jar) {
        String fileName = jar.getFileName().toString();
        if (fileName.contains("-sources") || fileName.contains("-javadoc")) {
            return null;
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            boolean phantomClasses = zip.stream().anyMatch(entry -> entry.getName().startsWith("com/phantom/client/")
                    && entry.getName().endsWith(".class"));
            if (!phantomClasses) {
                return null;
            }
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) {
                return "neoforge";
            }
            if (zip.getEntry("fabric.mod.json") != null) {
                return "fabric";
            }
            if (zip.getEntry("META-INF/mods.toml") != null) {
                return "forge";
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Options valid for every bundle type, including {@code app-image}: jpackage rejects installer-only
     * options (shortcuts, menu groups, maintainers, upgrade ids) when building the bare image.
     */
    private List<String> imageArgs(Path jpackage, Path input, Path modJars) {
        List<String> args = new ArrayList<>(List.of(
                jpackage.toString(),
                "--name", name,
                "--app-version", version,
                "--vendor", "Phantom Client",
                "--description", "Phantom Client launcher: Minecraft 1.21-1.21.11 and 26.1-26.3 with NeoForge, Fabric or Forge and the Phantom mod",
                "--input", input.toString(),
                "--main-jar", LAUNCHER_JAR,
                "--main-class", MAIN_CLASS,
                "--dest", dest.toString()));
        if (modJars != null) {
            // Copied into the image next to the launcher jar, off its classpath (JDK 21+).
            args.addAll(List.of("--app-content", modJars.toString()));
        }
        Path icon = iconDir.resolve(WINDOWS ? "phantom.ico" : MAC ? "phantom.icns" : "phantom.png");
        if (Files.isRegularFile(icon)) {
            args.addAll(List.of("--icon", icon.toString()));
        } else {
            System.out.println("WARNING: no " + icon.getFileName() + " in " + iconDir + "; using the default Java icon.");
        }
        if (MAC) {
            args.addAll(List.of(
                    "--mac-package-identifier", "com.phantom.client.launcher",
                    "--mac-package-name", name,
                    "--mac-app-category", "games"));
        }
        return args;
    }

    /** Installer-only options for this platform (shortcuts, menu entries, package metadata). */
    private List<String> installerExtras() {
        if (WINDOWS) {
            return List.of(
                    "--win-shortcut",
                    "--win-menu",
                    "--win-menu-group", "Games",
                    "--win-per-user-install",
                    "--win-upgrade-uuid", WIN_UPGRADE_UUID);
        }
        if (MAC) {
            return List.of();
        }
        return List.of(
                "--linux-shortcut",
                "--linux-menu-group", "Games",
                "--linux-deb-maintainer", maintainer);
    }

    private void run(Path jpackage, String type, List<String> imageArgs, List<String> extras) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(imageArgs);
        command.addAll(List.of("--type", type));
        if (!type.equals("app-image")) {
            command.addAll(extras);
        }
        System.out.println("==> jpackage --type " + type);
        Result result = exec(command, 15, true);
        if (result.exit() != 0) {
            throw new IOException("jpackage --type " + type + " exited with status " + result.exit()
                    + (result.output().isBlank() ? "" : ":" + System.lineSeparator() + tail(result.output(), 20)));
        }
    }

    private Path imageDir() {
        return dest.resolve(MAC ? name + ".app" : name);
    }

    private Path launcherExecutable(Path image) {
        if (MAC) {
            return image.resolve("Contents/MacOS/" + name);
        }
        return WINDOWS ? image.resolve(name + ".exe") : image.resolve("bin/" + name);
    }

    /** Starts the packaged launcher headlessly ({@code --version}); its exit code is 2 when a dependency is missing. */
    private void smokeTest(Path image) throws IOException, InterruptedException {
        Path launcher = launcherExecutable(image);
        if (!Files.isExecutable(launcher)) {
            throw new IOException("packaged launcher executable not found at " + launcher);
        }
        System.out.println("==> " + launcher + " --version");
        Result result = exec(List.of(launcher.toString(), "--version"), 2, true);
        if (result.exit() != 0) {
            throw new IOException("packaged launcher --version exited with status " + result.exit()
                    + (result.output().isBlank() ? "" : ":" + System.lineSeparator() + tail(result.output(), 20)));
        }
        if (!result.output().contains("Phantom Client Launcher")) {
            System.out.println("WARNING: the packaged launcher printed no banner (GUI-subsystem launchers may not "
                    + "write to a pipe on Windows); relying on its exit code.");
        }
    }

    private void writePortableArchive(List<Path> items) {
        String archive = "phantom-launcher-" + version + "-" + OS + "-" + arch + (WINDOWS ? ".zip" : ".tar.gz");
        Path target = dest.resolve(archive);
        List<String> names = items.stream().filter(Files::exists).map(path -> path.getFileName().toString()).toList();
        List<String> command;
        if (WINDOWS) {
            String quoted = names.stream().map(n -> "'" + dest.resolve(n) + "'").collect(Collectors.joining(","));
            command = List.of("powershell", "-NoProfile", "-Command",
                    "Compress-Archive -Path " + quoted + " -DestinationPath '" + target + "' -Force");
        } else {
            List<String> tar = new ArrayList<>(List.of("tar", "-czf", target.toString(), "-C", dest.toString()));
            tar.addAll(names);
            command = tar;
        }
        try {
            Result result = exec(command, 10, false);
            if (result.exit() != 0) {
                System.out.println("WARNING: could not write the portable archive: " + tail(result.output(), 5));
                return;
            }
            System.out.println("Portable archive: " + target);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            System.out.println("WARNING: could not write the portable archive: " + e.getMessage());
        }
    }

    /**
     * One self-contained jar for {@code java -jar}: the launcher classes with the contents of every
     * {@code lib/} jar merged in (signatures and module descriptors dropped, service files concatenated).
     */
    private void buildPortableJar() throws IOException, InterruptedException {
        Path target = dest.resolve("phantom-launcher-" + version + ".jar");
        Map<String, byte[]> services = new LinkedHashMap<>();
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.put(Attributes.Name.MAIN_CLASS, MAIN_CLASS);
        attributes.put(Attributes.Name.IMPLEMENTATION_TITLE, "Phantom Client Launcher");
        attributes.put(Attributes.Name.IMPLEMENTATION_VERSION, version);
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(target), manifest)) {
            Set<String> written = new HashSet<>();
            List<Path> sources = new ArrayList<>();
            sources.add(classes);
            try (Stream<Path> libs = Files.list(base.resolve("lib"))) {
                sources.addAll(libs.filter(p -> p.toString().endsWith(".jar")).sorted().toList());
            }
            for (Path source : sources) {
                if (Files.isDirectory(source)) {
                    try (Stream<Path> files = Files.walk(source)) {
                        for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                            String entry = source.relativize(file).toString().replace(File.separatorChar, '/');
                            writeJarEntry(jar, entry, Files.readAllBytes(file), written, services);
                        }
                    }
                    continue;
                }
                try (ZipFile zip = new ZipFile(source.toFile())) {
                    for (ZipEntry entry : zip.stream().sorted(Comparator.comparing(ZipEntry::getName)).toList()) {
                        if (entry.isDirectory()) {
                            continue;
                        }
                        try (InputStream stream = zip.getInputStream(entry)) {
                            writeJarEntry(jar, entry.getName(), stream.readAllBytes(), written, services);
                        }
                    }
                }
            }
            for (Map.Entry<String, byte[]> service : services.entrySet()) {
                putEntry(jar, service.getKey(), service.getValue());
            }
        }
        System.out.println("Portable jar: " + target + " (" + Files.size(target) / 1024 + " KB)");

        // Verify it the same way as the image: java -jar <portable> --version must exit 0.
        Path java = javaHome.resolve("bin").resolve(WINDOWS ? "java.exe" : "java");
        System.out.println("==> " + java + " -jar " + target.getFileName() + " --version");
        Result result = exec(List.of(java.toString(), "-jar", target.toString(), "--version"), 2, true);
        if (result.exit() != 0) {
            throw new IOException("portable jar --version exited with status " + result.exit()
                    + (result.output().isBlank() ? "" : ":" + System.lineSeparator() + tail(result.output(), 20)));
        }
    }

    private static void writeJarEntry(JarOutputStream jar, String entry, byte[] content, Set<String> written,
                                      Map<String, byte[]> services) throws IOException {
        String lower = entry.toLowerCase(Locale.ROOT);
        if (lower.equals("meta-inf/manifest.mf") || lower.endsWith("module-info.class")
                || (lower.startsWith("meta-inf/") && (lower.endsWith(".sf") || lower.endsWith(".dsa")
                        || lower.endsWith(".rsa") || lower.endsWith(".ec")))) {
            return;
        }
        // Service registrations from several jars are concatenated (not last-wins), so they are collected
        // first and written once at the end.
        if (lower.startsWith("meta-inf/services/") && !lower.substring("meta-inf/services/".length()).contains("/")) {
            byte[] existing = services.get(entry);
            if (existing != null && existing.length > 0) {
                ByteArrayOutputStream merged = new ByteArrayOutputStream();
                merged.write(existing);
                if (existing[existing.length - 1] != '\n') {
                    merged.write('\n');
                }
                merged.write(content);
                content = merged.toByteArray();
            }
            services.put(entry, content);
            return;
        }
        if (written.contains(entry)) {
            return;
        }
        written.add(entry);
        putEntry(jar, entry, content);
    }

    private static void putEntry(JarOutputStream jar, String entry, byte[] content) throws IOException {
        JarEntry je = new JarEntry(entry);
        je.setTime(FIXED_TIME.toEpochMilli());
        jar.putNextEntry(je);
        jar.write(content);
        jar.closeEntry();
    }

    private void summarize(Path image) throws IOException {
        System.out.println();
        System.out.println("Artifacts in " + dest + ":");
        List<Path> outputs;
        try (Stream<Path> files = Files.list(dest)) {
            outputs = files.sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT))).toList();
        }
        for (Path output : outputs) {
            String label = output.equals(image) ? "  (application image)" : "";
            System.out.printf("  %-48s %8s KB%s%n", output.getFileName(), Files.isRegularFile(output) ? Files.size(output) / 1024 : "-",
                    label);
        }
        System.out.println();
        System.out.println("Launcher entry point: " + launcherExecutable(image));
        System.out.println("Bundled mod jars: " + (bundleModJars ? staging.resolve("mod-jars") : "none"));
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    private static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return "windows";
        }
        return os.contains("mac") || os.contains("darwin") ? "macos" : "linux";
    }

    private static String archName() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return arch.contains("aarch64") || arch.contains("arm64") ? "arm64" : "x64";
    }

    private static int fail(String message) {
        report(message, null);
        return 1;
    }

    /** Prints an error, and in GitHub Actions also turns it (and the detail's first lines) into annotations. */
    private static void report(String summary, String detail) {
        System.err.println("ERROR: " + summary);
        if (detail != null && !detail.isBlank()) {
            System.err.println(detail.strip());
        }
        if (System.getenv("GITHUB_ACTIONS") == null) {
            return;
        }
        annotate(summary);
        if (detail == null) {
            return;
        }
        String[] lines = detail.strip().split("\\R");
        for (int i = 0; i < lines.length && i < 8; i++) {
            annotate(lines[i]);
        }
    }

    private static void annotate(String message) {
        String clean = message.replace("%", "%25").replace("\r", " ").replace("\n", " ").strip();
        if (clean.length() > 3000) {
            clean = clean.substring(0, 3000) + "…";
        }
        if (!clean.isEmpty()) {
            System.out.println("::error title=Phantom Packager::" + clean);
        }
    }

    /** The last {@code lines} of {@code text}, for error messages. */
    private static String tail(String text, int lines) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String[] all = text.strip().split("\\R");
        StringBuilder result = new StringBuilder();
        for (int i = Math.max(0, all.length - lines); i < all.length; i++) {
            result.append(all[i]).append(System.lineSeparator());
        }
        return result.toString().stripTrailing();
    }

    private record Result(int exit, String output) {
    }

    /**
     * Runs {@code command} with its combined output captured (so failures can be reported), echoing
     * the output, and returns the exit code with the output. Throws when the process does not finish
     * within {@code timeoutMinutes}.
     */
    private static Result exec(List<String> command, long timeoutMinutes, boolean echo) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Thread drain = new Thread(() -> {
            try (InputStream stream = process.getInputStream()) {
                stream.transferTo(buffer);
            } catch (IOException ignored) {
                // The process died; whatever was captured is still reported.
            }
        }, "output-drain");
        drain.setDaemon(true);
        drain.start();
        if (!process.waitFor(timeoutMinutes, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            process.waitFor();
            throw new IOException(command.get(0) + " did not finish within " + timeoutMinutes + " minutes");
        }
        drain.join(TimeUnit.SECONDS.toMillis(10));
        String output = buffer.toString(StandardCharsets.UTF_8);
        if (echo && !output.isBlank()) {
            System.out.println(output.stripTrailing());
        }
        return new Result(process.exitValue(), output);
    }
}
