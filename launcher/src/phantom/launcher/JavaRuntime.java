package phantom.launcher;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Detects a Java 21+ runtime by running {@code java -version}, without loading mod classes. */
public final class JavaRuntime {
    public static final int MINIMUM_MAJOR = 21;

    private static final Pattern QUOTED_VERSION = Pattern.compile("\"([^\"]+)\"");
    private static final Pattern VERSION_NUMBER = Pattern.compile("(\\d+)(?:\\.(\\d+))?");
    private static final Pattern MODERN_GAME_VERSION = Pattern.compile(
            "(?<![\\d.])2[6-9]\\.\\d+(?:\\.\\d+)?");
    /** Weekly snapshots such as 25w46a, 26w02a or 15w31a (also inside loader profile ids). */
    private static final Pattern WEEKLY_SNAPSHOT = Pattern.compile(
            "(?<![\\d.])(\\d{2})w\\d{2}[a-z]", Pattern.CASE_INSENSITIVE);
    private static final int MAX_CANDIDATES = 32;
    private static final int PROBE_SECONDS = 3;

    private JavaRuntime() {
    }

    /** Runs {@code <executable> -version} with a short timeout and parses the quoted version. */
    public static Probe probe(String executable) {
        return probe(executable, MINIMUM_MAJOR);
    }

    /** Runs {@code <executable> -version} and validates it against the requested major version. */
    public static Probe probe(String executable, int requiredMajor) {
        if (executable == null || executable.isBlank()) {
            return Probe.missing();
        }
        Process process;
        try {
            process = new ProcessBuilder(List.of(executable, "-version"))
                    .redirectErrorStream(true).start();
        } catch (IOException | RuntimeException e) {
            return new Probe(executable, null, e.getMessage(), false);
        }
        String output;
        try {
            if (!process.waitFor(PROBE_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(1, TimeUnit.SECONDS);
                return new Probe(executable, null, "java -version timed out", false);
            }
            byte[] bytes = process.getInputStream().readNBytes(4096);
            output = new String(bytes, StandardCharsets.UTF_8);
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            return new Probe(executable, null, "Java version check interrupted", false);
        } catch (IOException e) {
            return new Probe(executable, null, e.getMessage(), false);
        }
        // The first quoted token can come from a "Picked up _JAVA_OPTIONS" line; skip those
        // so a JAVA_OPTIONS value such as "-Xmx512m" is never parsed as a Java version.
        String version = null;
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("Picked up")) {
                continue;
            }
            Matcher lineQuoted = QUOTED_VERSION.matcher(trimmed);
            if (lineQuoted.find()) {
                version = lineQuoted.group(1);
                break;
            }
        }
        String firstLine = output.lines().findFirst().orElse("").trim();
        boolean valid = supports(version, requiredMajor);
        return new Probe(executable, version, firstLine, valid);
    }

    /**
     * Prefers an explicitly configured runtime, then JAVA_HOME, then the JVM the launcher itself is
     * running on (the bundled runtime of the installed app, so no separate Java install is needed),
     * then PATH, and finally lets ProcessBuilder resolve a bare "java". An invalid configured runtime
     * is returned (rather than silently replaced) so the UI can explain why the selection is unusable.
     */
    public static Probe detect(String configured) {
        return detect(configured, MINIMUM_MAJOR);
    }

    /**
     * Detects a runtime satisfying {@code requiredMajor}, with the same search order as {@link #detect(String)}.
     * An explicitly configured runtime still wins when it is valid. Among the automatic candidates an
     * exact major match is preferred over a newer one, so old games (e.g. 1.8.9 needing Java 8) run on a
     * real Java 8 when one is installed instead of on the launcher's bundled modern runtime.
     */
    public static Probe detect(String configured, int requiredMajor) {
        Set<String> candidates = new LinkedHashSet<>();
        String selected = configured == null ? "" : configured.trim();
        if (!selected.isBlank()) {
            candidates.add(selected);
        }
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) {
            Path home = pathOrNull(javaHome);
            if (home != null) {
                candidates.add(home.resolve("bin").resolve(executableName()).toString());
            }
        }
        Path own = pathOrNull(System.getProperty("java.home", ""));
        if (own != null) {
            candidates.add(own.resolve("bin").resolve(executableName()).toString());
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
                Path directory = entry.isBlank() ? null : pathOrNull(entry);
                if (directory != null) {
                    candidates.add(directory.resolve(executableName()).toString());
                }
            }
        }
        for (Path home : commonJavaHomes()) {
            if (home != null) {
                candidates.add(home.resolve("bin").resolve(executableName()).toString());
            }
        }
        candidates.add(executableName());

        Probe invalidSelection = null;
        Probe firstValid = null;
        Probe exactMajor = null;
        int checked = 0;
        for (String candidate : candidates) {
            if (checked++ >= MAX_CANDIDATES) {
                break;
            }
            boolean isConfigured = candidate.equals(selected) && !selected.isBlank();
            Probe probe = probe(candidate, requiredMajor);
            if (probe.executable() == null) {
                continue;
            }
            if (probe.valid()) {
                if (isConfigured) {
                    return probe; // The user's explicit choice wins whenever it satisfies the game.
                }
                if (firstValid == null) {
                    firstValid = probe;
                }
                if (exactMajor == null && majorOf(probe.version()) == requiredMajor) {
                    exactMajor = probe;
                    break; // Cannot do better than an exact runtime major.
                }
            } else if (invalidSelection == null && isConfigured) {
                invalidSelection = probe;
            }
        }
        if (exactMajor != null) {
            return exactMajor;
        }
        if (firstValid != null) {
            return firstValid;
        }
        return invalidSelection == null ? Probe.missing() : invalidSelection;
    }

    /** Total physical memory in whole GB, or 0 when the platform does not expose it. */
    public static int availableMemoryGb() {
        long bytes = 0;
        try {
            Object bean = ManagementFactory.getOperatingSystemMXBean();
            Object value = bean.getClass().getMethod("getTotalPhysicalMemorySize").invoke(bean);
            if (value instanceof Number number) {
                bytes = number.longValue();
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall back to /proc/meminfo below.
        }
        if (bytes <= 0) {
            Path memInfo = Path.of("/proc/meminfo");
            if (Files.isRegularFile(memInfo)) {
                try {
                    for (String line : Files.readAllLines(memInfo, StandardCharsets.UTF_8)) {
                        if (line.startsWith("MemTotal:")) {
                            String[] parts = line.trim().split("\\s+");
                            bytes = Long.parseLong(parts[1]) * 1024L;
                            break;
                        }
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Unknown memory is handled by the 16 GB fallback.
                }
            }
        }
        return bytes <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, bytes / (1024L * 1024L * 1024L));
    }

    /** 1..min(16 GB, physical GB - 1); assumes 16 GB when physical memory is unknown. */
    public static int maxRecommendedRamMb() {
        int totalGb = availableMemoryGb();
        int capGb = totalGb <= 0 ? 16 : Math.min(16, Math.max(1, totalGb - 1));
        return capGb * 1024;
    }

    /** Extra JDK homes used by common installers, IDEs and Gradle toolchains. */
    private static List<Path> commonJavaHomes() {
        List<Path> homes = new ArrayList<>();
        Path userHome = pathOrNull(System.getProperty("user.home", ""));
        if (userHome != null) {
            addJavaHomeChildren(homes, userHome.resolve(".gradle").resolve("jdks"), null);
            addJavaHomeChildren(homes, userHome.resolve(".jdks"), null);
            if (LauncherDirectories.isMac()) {
                addJavaHomeChildren(homes, userHome.resolve("Library/Java/JavaVirtualMachines"),
                        "Contents/Home");
            }
        }
        if (LauncherDirectories.isMac()) {
            addJavaHomeChildren(homes, Path.of("/Library/Java/JavaVirtualMachines"), "Contents/Home");
        } else if (LauncherDirectories.isWindows()) {
            for (String variable : List.of("ProgramFiles", "ProgramFiles(x86)")) {
                String value = System.getenv(variable);
                Path base = value == null || value.isBlank() ? null : pathOrNull(value);
                if (base == null) {
                    continue;
                }
                addJavaHomeChildren(homes, base.resolve("Java"), null);
                addJavaHomeChildren(homes, base.resolve("Eclipse Adoptium"), null);
                addJavaHomeChildren(homes, base.resolve("Microsoft"), null);
            }
        } else {
            addJavaHomeChildren(homes, Path.of("/usr/lib/jvm"), null);
            addJavaHomeChildren(homes, Path.of("/opt/java"), null);
        }
        return homes;
    }

    private static void addJavaHomeChildren(List<Path> homes, Path parent, String nested) {
        if (parent == null || !Files.isDirectory(parent)) {
            return;
        }
        try (var children = Files.list(parent)) {
            for (Path child : children.filter(Files::isDirectory).sorted().toList()) {
                homes.add(nested == null ? child : child.resolve(nested));
            }
        } catch (IOException | RuntimeException ignored) {
            // Runtime detection is best effort.
        }
    }

    private static Path pathOrNull(String value) {
        try {
            return Path.of(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String executableName() {
        return LauncherDirectories.isWindows() ? "java.exe" : "java";
    }

    /** Minimum Java major version needed by a Minecraft version id such as "1.8.9" or "26.3". */
    public static int minimumMajorForMinecraft(String minecraftVersion) {
        if (minecraftVersion == null) {
            return MINIMUM_MAJOR;
        }
        // Minecraft 26.1+ uses the year-based scheme (26.3, 26.4, ...) and requires Java 25.
        // Loader ids such as "neoforge-26.3.0.119" or "fabric-loader-0.20.1-26.3" contain it too.
        if (MODERN_GAME_VERSION.matcher(minecraftVersion).find()) {
            return 25;
        }
        // Weekly snapshots cannot be mapped from their id alone, so bracket by snapshot year:
        // 26w.. snapshots follow the year-based releases (Java 25), 21w-25w belong to the
        // 1.20.5+/1.21.x era (Java 21 runs them all), 17w-20w to 1.13-1.18 (Java 17 runs them),
        // and older weekly snapshots to the 1.8-1.12 era (Java 8). The resolved version JSON's
        // javaVersion field corrects this hint when it is available.
        Matcher weekly = WEEKLY_SNAPSHOT.matcher(minecraftVersion);
        if (weekly.find()) {
            try {
                int year = Integer.parseInt(weekly.group(1));
                if (year >= 26) {
                    return 25;
                }
                if (year >= 21) {
                    return 21;
                }
                if (year >= 17) {
                    return 17;
                }
                return 8;
            } catch (NumberFormatException e) {
                return MINIMUM_MAJOR;
            }
        }
        // Loader profile IDs such as "fabric-0.17.2+1.21.1-1.21.1" still contain the game version.
        Matcher gameVersion = Pattern.compile("1\\.(\\d+)(?:\\.(\\d+))?").matcher(minecraftVersion);
        if (!gameVersion.find()) {
            return MINIMUM_MAJOR;
        }
        try {
            int minor = Integer.parseInt(gameVersion.group(1));
            String patchGroup = gameVersion.group(2);
            int patch = patchGroup == null ? 0 : Integer.parseInt(patchGroup);
            if (minor >= 21) {
                return 21;
            }
            if (minor == 20 && patch >= 5) {
                return 21;
            }
            if (minor >= 18) {
                return 17;
            }
            if (minor == 17) {
                return 16;
            }
            return 8;
        } catch (NumberFormatException e) {
            return MINIMUM_MAJOR;
        }
    }

    /**
     * Java major version required by a resolved version JSON. The {@code javaVersion} field present
     * since 1.13 is authoritative; older JSONs fall back to the id-based heuristic.
     */
    public static int minimumMajorForVersionJson(Map<String, Object> versionJson, String versionId) {
        if (versionJson != null) {
            Map<String, Object> javaVersion = Json.object(versionJson, "javaVersion");
            if (javaVersion != null) {
                long major = Json.longValue(javaVersion, "majorVersion", -1);
                if (major > 0) {
                    return (int) Math.min(Integer.MAX_VALUE, major);
                }
            }
        }
        return minimumMajorForMinecraft(versionId);
    }

    /** Major version of a Java version string such as "1.8.0_301" (8) or "21.0.5" (21); 0 when unknown. */
    public static int majorOf(String version) {
        return majorVersion(version);
    }

    /** True when a reported Java version string satisfies the requested major version. */
    public static boolean supports(String version, int requiredMajor) {
        return majorVersion(version) >= requiredMajor;
    }

    private static int majorVersion(String version) {
        if (version == null) {
            return 0;
        }
        Matcher matcher = VERSION_NUMBER.matcher(version);
        if (!matcher.find()) {
            return 0;
        }
        int first;
        try {
            first = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return 0;
        }
        if (first != 1) {
            return first;
        }
        // Legacy versions are named "1.8.0_301"; the major version is the second field.
        try {
            return Integer.parseInt(matcher.group(2));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Result of a {@code java -version} probe. */
    public record Probe(String executable, String version, String details, boolean valid) {
        public static Probe missing() {
            return new Probe(null, null, null, false);
        }

        public String display() {
            return display(MINIMUM_MAJOR);
        }

        public String display(int requiredMajor) {
            if (executable == null) {
                return "No Java " + requiredMajor + "+ runtime detected (set JAVA_HOME or use Find Java…)";
            }
            String shown = version == null ? "unknown version" : version;
            return "Java " + shown + (supports(version, requiredMajor) ? "" : " (requires " + requiredMajor + "+)")
                    + " — " + executable;
        }

        @Override
        public String toString() {
            return display();
        }
    }
}
