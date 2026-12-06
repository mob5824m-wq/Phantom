package phantom.launcher;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads Mojang/NeoForge version JSON, downloads missing game data and builds
 * the real Minecraft command line.
 */
public final class MinecraftInstall {
    public static final String LIBRARY_BASE = "https://libraries.minecraft.net/";
    public static final String RESOURCE_BASE = "https://resources.download.minecraft.net/";

    // Loader profiles use '+' (notably Fabric's "fabric-<loader>+<game>-<game>" ids).
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final Set<String> FEATURES = Set.of("has_custom_resolution");

    private final Path gameDir;
    private final Consumer<String> log;

    public MinecraftInstall(Path gameDir, Consumer<String> log) {
        this.gameDir = gameDir.toAbsolutePath().normalize();
        this.log = log == null ? message -> { } : log;
    }

    public Path gameDir() {
        return gameDir;
    }

    /** The supported vanilla versions are always shown; locally installed versions are added too. */
    public List<VersionEntry> detectVersions() {
        return detectVersions(List.of());
    }

    /** Also lists extra version ids the user picked from the version catalog (snapshots, old releases). */
    public List<VersionEntry> detectVersions(List<String> extraVersions) {
        Map<String, VersionEntry> byId = new LinkedHashMap<>();
        for (String id : LauncherConfig.SUPPORTED_VERSIONS) {
            byId.put(id, new VersionEntry(id, versionJsonPath(id), false));
        }
        if (extraVersions != null) {
            for (String id : extraVersions) {
                if (id == null || id.isBlank() || !SAFE_ID.matcher(id).matches()) {
                    continue;
                }
                byId.putIfAbsent(id, new VersionEntry(id, versionJsonPath(id), false));
            }
        }

        Path versions = gameDir.resolve("versions");
        if (Files.isDirectory(versions)) {
            try (var stream = Files.list(versions)) {
                stream.filter(Files::isDirectory)
                        .forEach(dir -> {
                            String id = dir.getFileName().toString();
                            Path json = dir.resolve(id + ".json");
                            if (Files.isRegularFile(json)) {
                                String parsedId = Json.string(readObjectOrEmpty(json), "id", id);
                                if (SAFE_ID.matcher(parsedId).matches()) {
                                    byId.put(parsedId, new VersionEntry(parsedId, json, true));
                                }
                            } else if (SAFE_ID.matcher(id).matches()) {
                                byId.put(id, new VersionEntry(id, json, false));
                            }
                        });
            } catch (IOException ignored) {
                // Detection is best effort.
            }
        }
        List<VersionEntry> entries = new ArrayList<>(byId.values());
        entries.sort(Comparator.comparingInt(this::versionOrder)
                .thenComparing(entry -> entry.id, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    private int versionOrder(VersionEntry entry) {
        if (entry.id.equals(LauncherConfig.DEFAULT_VERSION)) {
            return 0;
        }
        if (entry.id.equals(LauncherConfig.MODERN_VERSION)) {
            return 1;
        }
        if (entry.id.equals(LauncherConfig.LEGACY_VERSION)) {
            return 2;
        }
        return entry.installed ? 3 : 4;
    }

    /** Scans version folders and Mojang launcher_profiles.json for NeoForge installs. */
    public NeoForgeInfo detectNeoForge() {
        List<String> versions = new ArrayList<>();
        List<String> profiles = new ArrayList<>();
        Path versionsDir = gameDir.resolve("versions");
        if (Files.isDirectory(versionsDir)) {
            try (var stream = Files.list(versionsDir)) {
                stream.filter(Files::isDirectory).forEach(dir -> {
                    String id = dir.getFileName().toString();
                    Map<String, Object> json = readObjectOrEmpty(dir.resolve(id + ".json"));
                    String mainClass = Json.string(json, "mainClass", "");
                    String jsonId = Json.string(json, "id", id);
                    if (containsNeoForge(id) || containsNeoForge(jsonId) || containsNeoForge(mainClass)) {
                        versions.add(jsonId.isBlank() ? id : jsonId);
                    }
                });
            } catch (IOException ignored) {
                // Detection is best effort.
            }
        }
        Path profileFile = gameDir.resolve("launcher_profiles.json");
        Map<String, Object> profileRoot = readObjectOrEmpty(profileFile);
        Map<String, Object> profileMap = Json.object(profileRoot, "profiles");
        if (profileMap != null) {
            for (Map.Entry<String, Object> entry : profileMap.entrySet()) {
                Map<String, Object> profile = tryObject(entry.getValue());
                String lastVersion = Json.string(profile, "lastVersionId", "");
                String name = Json.string(profile, "name", entry.getKey());
                if (containsNeoForge(lastVersion) || containsNeoForge(name)) {
                    profiles.add(name + (lastVersion.isBlank() ? "" : " -> " + lastVersion));
                }
            }
        }
        return new NeoForgeInfo(versions, profiles);
    }

    /** Loads a version (and its inheritsFrom chain) with merged libraries and arguments. */
    public ResolvedVersion resolveVersion(String id, Progress progress) throws IOException {
        return resolveVersion(id, progress, new HashSet<>(), true);
    }

    /**
     * Resolves a version using only files already present in the game directory, never downloading.
     * Returns null when the profile (or any parent it inherits from) is not installed locally yet.
     * Used by the UI to preview the active sandbox without triggering network access.
     */
    public ResolvedVersion resolveVersionLocal(String id) {
        if (id == null || id.isBlank() || !SAFE_ID.matcher(id).matches()) {
            return null;
        }
        try {
            if (findLocalVersionJson(id) == null) {
                return null;
            }
            return resolveVersion(id, null, new HashSet<>(), false);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private ResolvedVersion resolveVersion(String id, Progress progress, Set<String> visiting,
                                           boolean allowDownload) throws IOException {
        if (id == null || id.isBlank() || !SAFE_ID.matcher(id).matches()) {
            throw new IOException("Invalid version id: " + id);
        }
        if (!visiting.add(id)) {
            throw new IOException("Circular version inheritance at " + id);
        }
        try {
            Map<String, Object> json = loadVersionJson(id, progress, allowDownload);
            String parentId = Json.string(json, "inheritsFrom", "");
            ResolvedVersion parent = null;
            if (!parentId.isBlank()) {
                parent = resolveVersion(parentId, progress, visiting, allowDownload);
            }
            Map<String, Object> merged = merge(parent == null ? null : parent.json, json);
            String mainClass = Json.string(merged, "mainClass", "");
            if (mainClass.isBlank()) {
                throw new IOException("Version " + id + " has no mainClass. The installation is incomplete.");
            }
            if (mainClass.contains("MinecraftApplet")) {
                throw new IOException("Minecraft versions older than 1.6 (browser applet era) are not supported."
                        + " Use 1.8.9 or newer.");
            }
            Map<String, Object> downloads = Json.object(merged, "downloads");
            Map<String, Object> client = Json.object(downloads, "client");
            Path clientJar = versionJsonPath(id).resolveSibling(id + ".jar");
            Path inheritedClientJar = null;
            if (parent != null) {
                // Loader profiles inherit the vanilla client instead of shipping their own.
                Map<String, Object> childDownloads = Json.object(json, "downloads");
                if (Json.object(childDownloads, "client") == null) {
                    if (namesVersionJar(merged)) {
                        // BootstrapLauncher-era profiles (NeoForge up to 21.1.x, Forge 1.17-1.20.x)
                        // keep the raw vanilla jar out of the module layer with
                        // -DignoreList=...,${version_name}.jar. That only matches when the jar on the
                        // classpath is named after the launched version, like the official launcher
                        // does. Keep the version-local path and stage the vanilla jar into it.
                        inheritedClientJar = parent.clientJar;
                    } else if (Files.isRegularFile(parent.clientJar)) {
                        clientJar = parent.clientJar;
                    }
                }
            }
            Map<String, Object> assetIndex = Json.object(merged, "assetIndex");
            String assetId = Json.string(assetIndex, "id", Json.string(merged, "assets", "1.21"));
            return new ResolvedVersion(id, parent == null ? id : parent.minecraftVersion, merged, mainClass,
                    clientJar, client, assetId, inheritedClientJar);
        } finally {
            visiting.remove(id);
        }
    }

    /** Downloads all missing jars and assets, then assembles the launch command. */
    public Preparation prepare(ResolvedVersion version, AuthResult session, int ramMb, String extraJvmArgs,
                               Progress progress, BooleanSupplier cancelled) throws IOException {
        return prepare(version, session, ramMb, extraJvmArgs, progress, cancelled, null);
    }

    /** Same as {@link #prepare(ResolvedVersion, AuthResult, int, String, Progress, BooleanSupplier)},
     * but launches with the Java runtime selected in the launcher. */
    public Preparation prepare(ResolvedVersion version, AuthResult session, int ramMb, String extraJvmArgs,
                               Progress progress, BooleanSupplier cancelled, String selectedJava) throws IOException {
        return prepare(version, session, ramMb, extraJvmArgs, progress, cancelled, selectedJava, List.of(), List.of());
    }

    public Preparation prepare(ResolvedVersion version, AuthResult session, int ramMb, String extraJvmArgs,
                               Progress progress, BooleanSupplier cancelled, String selectedJava,
                               List<String> managedJvmArgs, List<Path> launchMods) throws IOException {
        return prepare(version, session, ramMb, extraJvmArgs, progress, cancelled, selectedJava,
                managedJvmArgs, launchMods, null);
    }

    /**
     * Same as the nine-argument {@code prepare}, but runs the game in {@code runDir} (a per-version,
     * per-loader sandbox) instead of the base game directory. Versions, libraries, assets and natives
     * are still resolved from the base directory; only {@code --gameDir} and the working directory
     * move, which isolates mods, config, saves and options between instances.
     */
    public Preparation prepare(ResolvedVersion version, AuthResult session, int ramMb, String extraJvmArgs,
                               Progress progress, BooleanSupplier cancelled, String selectedJava,
                               List<String> managedJvmArgs, List<Path> launchMods, Path runDir) throws IOException {
        if (session == null || session.accessToken.isBlank()) {
            throw new IOException("Not signed in. Use Account -> Sign in with Microsoft.");
        }
        Path run = runDir == null ? gameDir : runDir.toAbsolutePath().normalize();
        Path clientJar = version.clientJar;
        LinkedHashMap<Path, DownloadCoordinator.Task> downloads = new LinkedHashMap<>();
        LinkedHashSet<Path> classpath = new LinkedHashSet<>();
        classpath.add(clientJar.toAbsolutePath().normalize());
        Path nativesDir = gameDir.resolve("versions").resolve(version.id).resolve("natives-" + version.id);
        List<Path> nativeJars = new ArrayList<>();

        if (version.inheritedClientJar != null) {
            stageInheritedClientJar(version, progress, cancelled);
        }

        if (!Files.isRegularFile(clientJar)) {
            if (version.clientDownload == null || Json.string(version.clientDownload, "url", "").isBlank()) {
                throw new IOException("Minecraft client jar is missing for " + version.id
                        + " and the version JSON has no download URL. Reinstall this version.");
            }
            report(progress, 4, "Resolving|Minecraft client jar");
            addDownload(downloads, new DownloadCoordinator.Task(
                    Json.string(version.clientDownload, "url", ""), clientJar,
                    Json.string(version.clientDownload, "sha1", ""), sizeOf(version.clientDownload),
                    "Minecraft client jar"));
        }

        report(progress, 12, "Checking|Libraries");
        List<Map<String, Object>> libraries = allowedLibraries(version.json);
        for (Map<String, Object> library : libraries) {
            throwIfCancelled(cancelled);
            String name = Json.string(library, "name", "");
            String libraryUrl = Json.string(library, "url", "");
            Map<String, Object> artifact = Json.object(Json.object(library, "downloads"), "artifact");
            Map<String, Object> natives = Json.object(library, "natives");
            // A library with only natives must not be treated as a normal classpath jar.
            if (artifact != null || (natives == null && !name.isBlank())) {
                Map<String, Object> spec = artifact == null ? new LinkedHashMap<>() : artifact;
                Path destination = libraryPath(spec, name, null);
                addDownload(downloads, new DownloadCoordinator.Task(
                        artifactUrl(spec, name, null, libraryUrl), destination,
                        Json.string(spec, "sha1", ""), sizeOf(spec), name));
                classpath.add(destination.toAbsolutePath().normalize());
            }

            String classifier = nativeClassifier(natives);
            if (classifier != null) {
                Map<String, Object> classifiers = Json.object(Json.object(library, "downloads"), "classifiers");
                Map<String, Object> nativeSpec = Json.object(classifiers, classifier);
                if (nativeSpec == null) {
                    nativeSpec = new LinkedHashMap<>();
                }
                Path nativeJar = libraryPath(nativeSpec, name, classifier).toAbsolutePath().normalize();
                addDownload(downloads, new DownloadCoordinator.Task(
                        artifactUrl(nativeSpec, name, classifier, libraryUrl), nativeJar,
                        Json.string(nativeSpec, "sha1", ""), sizeOf(nativeSpec), name + " natives"));
                nativeJars.add(nativeJar);
            }
        }

        report(progress, 25, "Checking|Assets");
        Path assetsDir = gameDir.resolve("assets");
        Map<String, Object> assetIndex = Json.object(version.json, "assetIndex");
        if (assetIndex == null || Json.string(assetIndex, "url", "").isBlank()) {
            throw new IOException("Version " + version.id + " has no asset index. Reinstall this version.");
        }
        String assetId = version.assetId;
        Path indexPath = assetsDir.resolve("indexes").resolve(safeFileName(assetId) + ".json");
        Net.download(Json.string(assetIndex, "url", ""), indexPath,
                Json.string(assetIndex, "sha1", ""), null, cancelled);
        Map<String, Object> index = readObject(indexPath);
        Map<String, Object> objects = Json.object(index, "objects");
        if (objects == null) {
            throw new IOException("Asset index " + assetId + " is malformed (no objects).");
        }
        for (Map.Entry<String, Object> entry : objects.entrySet()) {
            throwIfCancelled(cancelled);
            Map<String, Object> asset = tryObject(entry.getValue());
            String hash = Json.string(asset, "hash", "");
            if (hash.length() < 2) {
                throw new IOException("Malformed asset entry: " + entry.getKey());
            }
            Path target = assetsDir.resolve("objects").resolve(hash.substring(0, 2)).resolve(hash);
            Long size = sizeOf(asset);
            if (!Net.isCached(target, hash, size, true)) {
                addDownload(downloads, new DownloadCoordinator.Task(
                        RESOURCE_BASE + hash.substring(0, 2) + "/" + hash, target, hash, size,
                        "asset " + entry.getKey()));
            }
        }

        report(progress, 45, "Downloading|" + downloads.size() + " missing files");
        DownloadCoordinator.run(new ArrayList<>(downloads.values()), (done, total, label) -> {
            int percent = 45 + (int) Math.round(48.0 * done / Math.max(1, total));
            report(progress, percent, "Downloading|" + done + "/" + total
                    + (label == null || label.isBlank() ? "" : " • " + label));
        }, cancelled);
        throwIfCancelled(cancelled);

        report(progress, 94, "Extracting|Native libraries");
        int extracted = 0;
        for (Path nativeJar : nativeJars) {
            throwIfCancelled(cancelled);
            extractNativesIfChanged(nativeJar, nativesDir);
            extracted++;
            report(progress, 94 + (int) Math.round(4.0 * extracted / Math.max(1, nativeJars.size())),
                    "Extracting|Native libraries " + extracted + "/" + nativeJars.size());
        }

        classpath.addAll(launchMods);
        Map<String, String> placeholders = placeholders(version, session, gameDir, run, assetsDir,
                nativesDir, classpath, assetId, ramMb);
        List<String> jvm = new ArrayList<>();
        jvm.add("-Xmx" + clampRam(ramMb) + "M");
        jvm.addAll(splitArguments(extraJvmArgs).stream()
                .filter(arg -> !arg.regionMatches(true, 0, "-Xmx", 0, 4))
                .filter(arg -> LauncherDirectories.isMac() || !arg.equals("-XstartOnFirstThread"))
                .toList());
        List<String> versionJvm = expandArguments(version.json.get("jvmArguments") != null
                ? version.json.get("jvmArguments") : versionJsonValue(version.json, "arguments", "jvm"),
                placeholders);
        jvm.addAll(versionJvm);
        jvm.addAll(managedJvmArgs);
        boolean hasLibraryPath = jvm.stream().anyMatch(arg ->
                arg.startsWith("-Djava.library.path=") || arg.equals("--library-path"));
        boolean hasClasspath = jvm.stream().anyMatch(arg ->
                arg.startsWith("-Djava.class.path=") || arg.equals("-cp") || arg.equals("-classpath"));
        if (!hasLibraryPath) {
            jvm.add("-Djava.library.path=" + nativesDir.toAbsolutePath());
        }
        if (!hasClasspath) {
            jvm.add("-cp");
            jvm.add(joinClasspath(classpath));
        }

        List<String> gameArgs = new ArrayList<>();
        Object gameArgumentValue = versionJsonValue(version.json, "arguments", "game");
        if (gameArgumentValue != null) {
            gameArgs.addAll(expandArguments(gameArgumentValue, placeholders));
        }
        String legacy = Json.string(version.json, "minecraftArguments", "");
        if (gameArgs.isEmpty() && !legacy.isBlank()) {
            gameArgs.addAll(replace(splitArguments(legacy), placeholders));
        }
        ensureLaunchArguments(gameArgs, placeholders);

        List<String> command = new ArrayList<>();
        command.add(selectedJava == null || selectedJava.isBlank() ? javaExecutable() : selectedJava);
        command.addAll(jvm);
        command.add(version.mainClass);
        command.addAll(gameArgs);
        report(progress, 99, "Starting|Game process");
        return new Preparation(version.id, command, run, redact(command));
    }

    /**
     * Copies the inherited vanilla client jar into the launched version's own
     * {@code versions/<id>/<id>.jar} path. BootstrapLauncher-era profiles (NeoForge up to 21.1.x,
     * Forge 1.17-1.20.x) exclude the vanilla jar from the module layer with
     * {@code -DignoreList=...,${version_name}.jar}; that only matches when the classpath jar is named
     * after the launched version, exactly as the official launcher does. Leaving it as
     * {@code 1.21.1.jar} makes BootstrapLauncher load it as the automatic module {@code _1._21._1},
     * which clashes with the patched {@code minecraft} module and aborts the launch with a
     * {@code ResolutionException}.
     */
    void stageInheritedClientJar(ResolvedVersion version, Progress progress, BooleanSupplier cancelled)
            throws IOException {
        Path source = version.inheritedClientJar;
        Path target = version.clientJar;
        if (source == null || !Files.isRegularFile(source)) {
            return; // No local vanilla jar yet; prepare() downloads the client jar instead.
        }
        throwIfCancelled(cancelled);
        String sha1 = Json.string(version.clientDownload, "sha1", "");
        Long expectedSize = sizeOf(version.clientDownload);
        if (Files.isRegularFile(target) && Files.size(target) == Files.size(source)
                && Net.isCached(target, sha1, expectedSize, true)) {
            return; // Already staged and matching the vanilla jar.
        }
        report(progress, 3, "Resolving|Minecraft client jar");
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".part");
        try {
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            if (!sha1.isBlank() && !sha1.equalsIgnoreCase(Net.sha1Of(temp))) {
                throw new IOException("Inherited Minecraft client jar failed checksum verification: " + source);
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        log.accept("Staged Minecraft client jar as " + target.getFileName() + " for " + version.id
                + " (the loader's ignore list matches it by name)");
    }

    private Map<String, Object> loadVersionJson(String id, Progress progress, boolean allowDownload)
            throws IOException {
        Path file = findLocalVersionJson(id);
        if (file == null) {
            if (!allowDownload) {
                throw new IOException("Version " + id + " is not installed locally");
            }
            report(progress, 2, "Resolving version " + id + "...");
            MinecraftVersions.Entry entry = MinecraftVersions.load(gameDir).byId(id);
            if (entry == null || entry.url() == null || entry.url().isBlank()) {
                throw new IOException("Version " + id + " is not in the Mojang version manifest. "
                        + "Install it with Minecraft or select an installed version.");
            }
            file = versionJsonPath(id);
            Files.createDirectories(file.getParent());
            Net.download(entry.url(), file, entry.sha1(), null, null);
        }
        return readObject(file);
    }

    /**
     * Locates a version JSON at the canonical {@code versions/<id>/<id>.json} path, falling back to
     * a scan for a version folder whose JSON declares this id. Some profiles live in a folder that
     * is not named after the version; without the fallback they could be listed but never launched.
     */
    private Path findLocalVersionJson(String id) throws IOException {
        Path canonical = versionJsonPath(id);
        if (Files.isRegularFile(canonical)) {
            return canonical;
        }
        Path versions = gameDir.resolve("versions");
        if (!Files.isDirectory(versions)) {
            return null;
        }
        try (var stream = Files.list(versions)) {
            for (Path dir : stream.filter(Files::isDirectory).sorted().toList()) {
                Path json = dir.resolve(dir.getFileName().toString() + ".json");
                if (!Files.isRegularFile(json)) {
                    continue;
                }
                try {
                    if (id.equals(Json.string(readObject(json), "id", ""))) {
                        return json;
                    }
                } catch (IOException ignored) {
                    // Skip unreadable candidate folders.
                }
            }
        }
        return null;
    }

    private Map<String, Object> merge(Map<String, Object> parent, Map<String, Object> child) throws IOException {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (parent != null) {
            merged.putAll(parent);
        }
        for (Map.Entry<String, Object> entry : child.entrySet()) {
            if (!"libraries".equals(entry.getKey()) && !"arguments".equals(entry.getKey())) {
                merged.put(entry.getKey(), entry.getValue());
            }
        }
        if (parent != null) {
            if (!child.containsKey("assetIndex") && parent.containsKey("assetIndex")) {
                merged.put("assetIndex", parent.get("assetIndex"));
            }
            if (!child.containsKey("downloads") && parent.containsKey("downloads")) {
                merged.put("downloads", parent.get("downloads"));
            }
            if (!child.containsKey("mainClass") && parent.containsKey("mainClass")) {
                merged.put("mainClass", parent.get("mainClass"));
            }
            if (!child.containsKey("assets") && parent.containsKey("assets")) {
                merged.put("assets", parent.get("assets"));
            }
        }

        List<Object> combinedLibraries = new ArrayList<>();
        Map<String, Map<String, Object>> byName = new LinkedHashMap<>();
        if (parent != null) {
            for (Object item : Json.array(parent, "libraries")) {
                addLibrary(combinedLibraries, byName, item);
            }
        }
        for (Object item : Json.array(child, "libraries")) {
            addLibrary(combinedLibraries, byName, item);
        }
        merged.put("libraries", combinedLibraries);

        Object parentArgs = parent == null ? null : parent.get("arguments");
        Object childArgs = child.get("arguments");
        if (parentArgs != null || childArgs != null) {
            Map<String, Object> parentArgumentMap = parentArgs == null ? Map.of() : Json.object(parentArgs);
            Map<String, Object> childArgumentMap = childArgs == null ? Map.of() : Json.object(childArgs);
            Map<String, Object> arguments = new LinkedHashMap<>();
            arguments.put("game", combineArgumentLists(
                    parentArgumentMap.get("game") == null ? null : Json.array(parentArgumentMap, "game"),
                    childArgumentMap.get("game") == null ? new ArrayList<>() : Json.array(childArgumentMap, "game")));
            arguments.put("jvm", combineArgumentLists(
                    parentArgumentMap.get("jvm") == null ? null : Json.array(parentArgumentMap, "jvm"),
                    childArgumentMap.get("jvm") == null ? new ArrayList<>() : Json.array(childArgumentMap, "jvm")));
            merged.put("arguments", arguments);
        }
        String parentLegacy = parent == null ? "" : Json.string(parent, "minecraftArguments", "");
        String childLegacy = Json.string(child, "minecraftArguments", "");
        if (!childLegacy.isBlank()) {
            merged.put("minecraftArguments", parentLegacy.isBlank() ? childLegacy
                    : parentLegacy + " " + childLegacy);
        } else if (!parentLegacy.isBlank()) {
            merged.put("minecraftArguments", parentLegacy);
        }
        return merged;
    }

    private void addLibrary(List<Object> target, Map<String, Map<String, Object>> byName, Object item) {
        Map<String, Object> library = tryObject(item);
        String name = Json.string(library, "name", "");
        if (name.isBlank()) {
            target.add(library);
            return;
        }
        if (byName.containsKey(name)) {
            target.remove(byName.get(name));
        }
        byName.put(name, library);
        target.add(library);
    }

    private List<Object> combineArgumentLists(List<Object> parent, List<Object> child) {
        List<Object> result = new ArrayList<>();
        if (parent != null) {
            result.addAll(parent);
        }
        result.addAll(child);
        return result;
    }

    private List<Map<String, Object>> allowedLibraries(Map<String, Object> version) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : Json.array(version, "libraries")) {
            Map<String, Object> library = tryObject(item);
            if (rulesAllow(library.get("rules"))) {
                result.add(library);
            }
        }
        return result;
    }

    private boolean rulesAllow(Object rulesValue) {
        if (rulesValue == null) {
            return true;
        }
        // Mojang semantics: libraries without rules are always allowed; a rule list starts
        // denied and becomes allowed only when an applicable allow rule wins. Lists that only
        // contain deny rules therefore still allow everything else. The old default-allow
        // behaviour leaked macOS/Windows-only JVM flags onto Linux.
        List<Object> rules = Json.array(rulesValue);
        boolean sawAllow = false;
        for (Object item : rules) {
            Map<String, Object> rule = tryObject(item);
            if (rule == null) {
                continue;
            }
            if ("allow".equalsIgnoreCase(Json.string(rule, "action", ""))) {
                sawAllow = true;
            }
        }
        if (rules.isEmpty()) {
            return true;
        }
        boolean allowed = false;
        for (Object item : rules) {
            Map<String, Object> rule = tryObject(item);
            if (rule == null || !ruleApplies(rule)) {
                continue;
            }
            allowed = "allow".equalsIgnoreCase(Json.string(rule, "action", "allow"));
        }
        if (!sawAllow) {
            // Disallow-only lists deny on matching platforms only.
            allowed = true;
        }
        return allowed;
    }

    private boolean ruleApplies(Map<String, Object> rule) {
        Map<String, Object> os = Json.object(rule, "os");
        if (os != null) {
            String name = Json.string(os, "name", "");
            if (!name.isBlank() && !osName().equals(name.toLowerCase(Locale.ROOT))) {
                return false;
            }
            String arch = Json.string(os, "arch", "");
            if (!arch.isBlank() && !osArch().equals(arch.toLowerCase(Locale.ROOT))) {
                return false;
            }
            String versionPattern = Json.string(os, "version", "");
            if (!versionPattern.isBlank()) {
                try {
                    if (!Pattern.compile(versionPattern).matcher(System.getProperty("os.version", "")).matches()) {
                        return false;
                    }
                } catch (RuntimeException ignored) {
                    return false;
                }
            }
        }
        Map<String, Object> features = Json.object(rule, "features");
        if (features != null) {
            for (Map.Entry<String, Object> entry : features.entrySet()) {
                boolean expected = Json.bool(entry.getValue(), false);
                if (FEATURES.contains(entry.getKey()) != expected) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void addDownload(Map<Path, DownloadCoordinator.Task> downloads,
                                    DownloadCoordinator.Task task) {
        downloads.putIfAbsent(task.destination(), task);
    }

    private static Long sizeOf(Map<String, Object> spec) {
        long size = Json.longValue(spec, "size", -1);
        return size > 0 ? size : null;
    }

    private String artifactUrl(Map<String, Object> spec, String coordinate, String classifier,
                               String libraryUrl) throws IOException {
        String url = Json.string(spec, "url", "");
        if (!url.isBlank()) {
            return url;
        }
        String path = Json.string(spec, "path", "");
        if (path.isBlank()) {
            path = mavenPath(coordinate, classifier);
        }
        String base = libraryUrl == null || libraryUrl.isBlank() ? LIBRARY_BASE : libraryUrl;
        return (base.endsWith("/") ? base : base + "/")
                + path.replace(java.io.File.separatorChar, '/');
    }

    private Path libraryPath(Map<String, Object> spec, String coordinate, String classifier) throws IOException {
        String path = Json.string(spec, "path", "");
        if (path.isBlank()) {
            path = mavenPath(coordinate, classifier);
        }
        Path relative = Path.of(path.replace('/', java.io.File.separatorChar));
        Path base = gameDir.resolve("libraries").toAbsolutePath().normalize();
        Path result = base.resolve(relative).normalize();
        if (relative.isAbsolute() || !result.startsWith(base)) {
            throw new IOException("Unsafe library path in version JSON: " + path);
        }
        return result;
    }

    private String mavenPath(String coordinate, String classifier) throws IOException {
        String[] parts = coordinate.split(":");
        if (parts.length < 3) {
            throw new IOException("Malformed library coordinate: " + coordinate);
        }
        String usedClassifier = classifier == null && parts.length > 3 ? parts[3] : classifier;
        StringBuilder path = new StringBuilder(parts[0].replace('.', '/'))
                .append('/').append(parts[1]).append('/').append(parts[2])
                .append('/').append(parts[1]).append('-').append(parts[2]);
        if (usedClassifier != null && !usedClassifier.isBlank()) {
            path.append('-').append(usedClassifier);
        }
        return path.append(".jar").toString();
    }

    private String nativeClassifier(Map<String, Object> natives) {
        if (natives == null) {
            return null;
        }
        String classifier = Json.string(natives, osName(), "");
        if (classifier.isBlank() && "osx".equals(osName())) {
            classifier = Json.string(natives, "macos", "");
        }
        if (classifier.isBlank()) {
            return null;
        }
        return classifier.replace("${arch}", osArch());
    }

    private void extractNativesIfChanged(Path jar, Path nativesDir) throws IOException {
        if (!Files.isRegularFile(jar)) {
            return;
        }
        Files.createDirectories(nativesDir);
        String stamp = jar.toAbsolutePath().normalize() + "\n"
                + Files.getLastModifiedTime(jar).toMillis() + "\n" + Files.size(jar);
        Path marker = nativesDir.resolve(markerName(jar));
        if (Files.isRegularFile(marker)
                && Files.readString(marker, StandardCharsets.UTF_8).equals(stamp)) {
            return;
        }
        extractNatives(jar, nativesDir);
        Files.writeString(marker, stamp, StandardCharsets.UTF_8);
    }

    private static String markerName(Path jar) {
        String name = jar.getFileName() == null ? "native" : jar.getFileName().toString();
        return name.replaceAll("[^A-Za-z0-9._-]", "_") + ".extracted";
    }

    private void extractNatives(Path jar, Path nativesDir) throws IOException {
        if (!Files.isRegularFile(jar)) {
            return;
        }
        Files.createDirectories(nativesDir);
        Path root = nativesDir.toAbsolutePath().normalize();
        try (InputStream raw = Files.newInputStream(jar);
             ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory() || name.startsWith("META-INF/") || name.endsWith(".sha1")) {
                    continue;
                }
                Path target = root.resolve(name).normalize();
                if (!target.startsWith(root)) {
                    continue;
                }
                if (target.getParent() != null) {
                    Files.createDirectories(target.getParent());
                }
                Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private Map<String, String> placeholders(ResolvedVersion version, AuthResult session, Path dir,
                                             Path runDir, Path assetsDir, Path nativesDir, Set<Path> classpath,
                                             String assetId, int ramMb) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("natives_directory", nativesDir.toAbsolutePath().toString());
        values.put("launcher_name", "Phantom Launcher");
        values.put("launcher_version", "1.0.0");
        values.put("classpath", joinClasspath(classpath));
        values.put("library_directory", dir.resolve("libraries").toAbsolutePath().toString());
        values.put("classpath_separator", java.io.File.pathSeparator);
        values.put("primary_jar", version.clientJar.toAbsolutePath().toString());
        values.put("auth_player_name", session.name);
        values.put("auth_uuid", session.uuid);
        values.put("auth_access_token", session.accessToken);
        values.put("auth_session", session.accessToken);
        values.put("user_type", "msa");
        values.put("user_properties", "{}");
        values.put("version_type", Json.string(version.json, "type", "release"));
        values.put("version_name", version.id);
        values.put("game_directory", runDir.toAbsolutePath().toString());
        values.put("assets_root", assetsDir.toAbsolutePath().toString());
        values.put("assets_index_name", assetId);
        values.put("game_assets", assetsDir.toAbsolutePath().toString());
        values.put("resolution_width", "854");
        values.put("resolution_height", "480");
        values.put("user_hash", session.userHash);
        values.put("clientid", AuthService.DEFAULT_CLIENT_ID);
        values.put("clientId", AuthService.DEFAULT_CLIENT_ID);
        values.put("authservice", "msa");
        values.put("authService", "msa");
        values.put("quickPlayPath", "");
        values.put("memory_mb", String.valueOf(clampRam(ramMb)));
        return values;
    }

    private List<String> expandArguments(Object value, Map<String, String> placeholders) {
        List<String> result = new ArrayList<>();
        if (value == null) {
            return result;
        }
        if (value instanceof String text) {
            // Third-party profiles sometimes use a plain string for jvmArguments/gameArguments.
            for (String part : splitArguments(text)) {
                result.add(replace(part, placeholders));
            }
            return result;
        }
        for (Object item : Json.array(value)) {
            if (item instanceof String s) {
                result.add(replace(s, placeholders));
                continue;
            }
            Map<String, Object> argument = tryObject(item);
            if (!rulesAllow(argument.get("rules"))) {
                continue;
            }
            Object argumentValue = argument.get("value");
            if (argumentValue instanceof String s) {
                result.add(replace(s, placeholders));
            } else if (argumentValue != null) {
                for (Object part : Json.array(argumentValue)) {
                    result.add(replace(Json.string(part, ""), placeholders));
                }
            }
        }
        return result;
    }

    private void ensureLaunchArguments(List<String> args, Map<String, String> placeholders) {
        addIfMissing(args, "--username", placeholders.get("auth_player_name"));
        addIfMissing(args, "--uuid", placeholders.get("auth_uuid"));
        addIfMissing(args, "--accessToken", placeholders.get("auth_access_token"));
        addIfMissing(args, "--version", placeholders.get("version_name"));
        addIfMissing(args, "--gameDir", placeholders.get("game_directory"));
        addIfMissing(args, "--assetsDir", placeholders.get("assets_root"));
        addIfMissing(args, "--assetIndex", placeholders.get("assets_index_name"));
        addIfMissing(args, "--userType", "msa");
        addIfMissing(args, "--versionType", "release");
    }

    private void addIfMissing(List<String> args, String flag, String value) {
        if (!args.contains(flag)) {
            args.add(flag);
            args.add(value == null ? "" : value);
        }
    }

    private List<String> replace(List<String> values, Map<String, String> placeholders) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            result.add(replace(value, placeholders));
        }
        return result;
    }

    private String replace(String text, Map<String, String> placeholders) {
        if (text == null || !text.contains("${")) {
            return text == null ? "" : text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            int start = text.indexOf("${", index);
            if (start < 0) {
                out.append(text, index, text.length());
                break;
            }
            int end = text.indexOf('}', start + 2);
            if (end < 0) {
                out.append(text, index, text.length());
                break;
            }
            out.append(text, index, start);
            String key = text.substring(start + 2, end);
            out.append(placeholders.getOrDefault(key, ""));
            index = end + 1;
        }
        return out.toString();
    }

    /** Splits command line text while honouring double quotes and backslash escapes. */
    public static List<String> splitArguments(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (escaped) {
                current.append(c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                quoted = !quoted;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (!current.isEmpty()) {
                    result.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (escaped) {
            current.append('\\');
        }
        if (!current.isEmpty()) {
            result.add(current.toString());
        }
        return result;
    }

    private String joinClasspath(Set<Path> classpath) {
        return String.join(java.io.File.pathSeparator, classpath.stream()
                .map(path -> path.toAbsolutePath().toString())
                .toList());
    }

    private String javaExecutable() {
        String executable = LauncherDirectories.isWindows() ? "java.exe" : "java";
        Path candidate = Paths.get(System.getProperty("java.home", ""), "bin", executable);
        return Files.isExecutable(candidate) ? candidate.toString() : executable;
    }

    /** Replaces the access token in a command preview so logs never leak it. */
    public static String redact(List<String> command) {
        List<String> safe = new ArrayList<>(command);
        for (int i = 0; i < safe.size() - 1; i++) {
            if ("--accessToken".equals(safe.get(i))) {
                safe.set(i + 1, "<redacted>");
            }
        }
        return String.join(" ", safe.stream()
                .map(arg -> arg.contains(" ") ? "\"" + arg + "\"" : arg)
                .toList());
    }

    private static Object versionJsonValue(Map<String, Object> root, String parentKey, String childKey) {
        Map<String, Object> parent = Json.object(root, parentKey);
        return parent == null ? null : parent.get(childKey);
    }

    /**
     * True when the profile refers to its version jar by name through {@code ${version_name}} in a
     * JVM argument. BootstrapLauncher-era loaders (NeoForge up to 21.1.x, Forge 1.17-1.20.x) use
     * {@code -DignoreList=...,${version_name}.jar} to keep the raw vanilla client jar out of the
     * module layer, which only works when the classpath jar is named {@code <version id>.jar}.
     * Game arguments are ignored: every profile passes {@code --version ${version_name}} there.
     */
    private static boolean namesVersionJar(Map<String, Object> merged) {
        return argumentContains(versionJsonValue(merged, "arguments", "jvm"), "${version_name}")
                || argumentContains(merged.get("jvmArguments"), "${version_name}");
    }

    private static boolean argumentContains(Object value, String token) {
        if (value instanceof String text) {
            return text.contains(token);
        }
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (argumentContains(item, token)) {
                    return true;
                }
            }
            return false;
        }
        if (value instanceof Map<?, ?> map) {
            return argumentContains(map.get("value"), token);
        }
        return false;
    }

    /** The canonical JSON path of a version: {@code versions/<id>/<id>.json}. */
    public Path versionJsonPath(String id) {
        return gameDir.resolve("versions").resolve(id).resolve(id + ".json");
    }

    private Map<String, Object> readObject(Path file) throws IOException {
        try {
            return Json.object(Json.parse(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("Malformed JSON in " + file + ": " + e.getMessage(), e);
        }
    }

    private Map<String, Object> readObjectOrEmpty(Path file) {
        try {
            return Files.isRegularFile(file) ? readObject(file) : Map.of();
        } catch (IOException ignored) {
            return Map.of();
        }
    }

    private static Map<String, Object> tryObject(Object value) {
        try {
            return Json.object(value);
        } catch (RuntimeException ignored) {
            return new LinkedHashMap<>();
        }
    }

    private static boolean containsNeoForge(String text) {
        if (text == null) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("neoforge") || lower.contains("neo-forge");
    }

    private static String safeFileName(String value) {
        return value == null || !SAFE_ID.matcher(value).matches() ? "1.21" : value;
    }

    private static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return "windows";
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return "osx";
        }
        if (os.contains("nix") || os.contains("nux")) {
            return "linux";
        }
        return os;
    }

    private static String osArch() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (arch.equals("amd64") || arch.equals("x86_64")) {
            return "x64";
        }
        if (arch.equals("i386") || arch.equals("i486") || arch.equals("i586") || arch.equals("i686") || arch.equals("x86")) {
            return "x86";
        }
        if (arch.equals("aarch64")) {
            return "arm64";
        }
        return arch;
    }

    private static int clampRam(int value) {
        return Math.max(LauncherConfig.MIN_RAM, Math.min(LauncherConfig.MAX_RAM, value));
    }

    private static void throwIfCancelled(BooleanSupplier cancelled) throws IOException {
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new IOException("Launch preparation cancelled");
        }
    }

    private static void report(Progress progress, int percent, String message) {
        if (progress != null) {
            progress.update(Math.max(0, Math.min(100, percent)), message);
        }
    }

    /** Progress sink used by download and launch workers. */
    public interface Progress {
        void update(int percent, String message);
    }

    public static final class VersionEntry {
        public final String id;
        public final Path json;
        public final boolean installed;

        public VersionEntry(String id, Path json, boolean installed) {
            this.id = id;
            this.json = json;
            this.installed = installed;
        }

        @Override
        public String toString() {
            return id + (installed ? "" : " (download on first launch)");
        }
    }

    public static final class NeoForgeInfo {
        public final List<String> versions;
        public final List<String> profiles;

        public NeoForgeInfo(List<String> versions, List<String> profiles) {
            this.versions = versions;
            this.profiles = profiles;
        }

        public boolean found() {
            return !versions.isEmpty() || !profiles.isEmpty();
        }

        public String summary() {
            if (!found()) {
                return "NeoForge: not detected";
            }
            if (!versions.isEmpty()) {
                return "NeoForge: " + versions.get(0)
                        + (versions.size() > 1 ? " (+" + (versions.size() - 1) + " more)" : "");
            }
            return "NeoForge profile: " + profiles.get(0);
        }
    }

    public static final class ResolvedVersion {
        public final String id;
        public final Map<String, Object> json;
        public final String mainClass;
        public final String minecraftVersion;
        public final Path clientJar;
        public final Map<String, Object> clientDownload;
        public final String assetId;
        /** Vanilla jar to copy into {@link #clientJar} when the profile names its version jar; null otherwise. */
        public final Path inheritedClientJar;
        /** Java major version this version requires, from its {@code javaVersion} field or the id. */
        public final int requiredJavaMajor;

        public ResolvedVersion(String id, String minecraftVersion, Map<String, Object> json, String mainClass, Path clientJar,
                               Map<String, Object> clientDownload, String assetId) {
            this(id, minecraftVersion, json, mainClass, clientJar, clientDownload, assetId, null);
        }

        public ResolvedVersion(String id, String minecraftVersion, Map<String, Object> json, String mainClass, Path clientJar,
                               Map<String, Object> clientDownload, String assetId, Path inheritedClientJar) {
            this.id = id;
            this.minecraftVersion = minecraftVersion;
            this.json = json;
            this.mainClass = mainClass;
            this.clientJar = clientJar;
            this.clientDownload = clientDownload;
            this.assetId = assetId;
            this.inheritedClientJar = inheritedClientJar;
            this.requiredJavaMajor = JavaRuntime.minimumMajorForVersionJson(json, id);
        }
    }

    public static final class Preparation {
        public final String versionId;
        public final List<String> command;
        public final Path workingDirectory;
        public final String redactedCommand;

        public Preparation(String versionId, List<String> command, Path workingDirectory, String redactedCommand) {
            this.versionId = versionId;
            this.command = command;
            this.workingDirectory = workingDirectory;
            this.redactedCommand = redactedCommand;
        }
    }
}
