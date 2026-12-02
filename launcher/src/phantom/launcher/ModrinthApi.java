package phantom.launcher;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Client for the Modrinth API v2.
 * @see <a href="https://docs.modrinth.com/api-specification/">Modrinth API spec</a>
 */
public final class ModrinthApi {
    public static final String BASE = "https://api.modrinth.com/v2";
    public static final String USER_AGENT = "PhantomLauncher/1.0 (Java 21)";

    private ModrinthApi() {}

    // ─── Search ─────────────────────────────────────────────────────────────────

    /** Search mods. Returns an empty list on network failure. */
    public static List<SearchHit> search(String query, String gameVersion, String loader,
                                         int limit, int offset) {
        StringBuilder url = new StringBuilder(BASE).append("/search?limit=").append(limit)
                .append("&offset=").append(offset).append("&query=").append(urlencode(query));
        // Filters use the facets parameter: [["versions:1.21.1"],["categories:fabric"]]
        List<String> facetGroups = new ArrayList<>();
        if (gameVersion != null && !gameVersion.isBlank()) {
            facetGroups.add("[\"versions:" + gameVersion + "\"]");
        }
        if (loader != null && !loader.isBlank()) {
            facetGroups.add("[\"categories:" + loader + "\"]");
        }
        if (!facetGroups.isEmpty()) {
            url.append("&facets=").append(urlencode("[" + String.join(",", facetGroups) + "]"));
        }
        try {
            String body = Net.get(url.toString(), Map.of("Accept", "application/json"));
            return parseSearch(body);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static List<SearchHit> parseSearch(String body) {
        List<SearchHit> results = new ArrayList<>();
        try {
            Map<String, Object> root = Json.object(Json.parse(body));
            for (Object item : Json.array(root, "hits")) {
                Map<String, Object> m = Json.object(item);
                String id = Json.string(m, "project_id", "");
                String name = Json.string(m, "title", "");
                String desc = Json.string(m, "description", "");
                String modId = Json.string(m, "slug", id);
                long downloads = Json.integer(m, "downloads", 0);
                String icon = Json.string(m, "icon", null);
                List<String> categories = Json.stringList(m, "categories");
                List<String> versions = Json.stringList(m, "game_versions");
                results.add(new SearchHit(id, name, desc, modId, downloads, icon,
                        categories, versions));
            }
        } catch (RuntimeException ignored) {
            // Malformed JSON — return what was collected.
        }
        return results;
    }

    // ─── Project details ────────────────────────────────────────────────────────

    /** Get details for a single mod. Returns null on failure. */
    public static ModDetails mod(String projectId) {
        try {
            String body = Net.get(BASE + "/project/" + urlencode(projectId),
                    Map.of("Accept", "application/json"));
            return parseMod(body);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static ModDetails parseMod(String body) {
        try {
            Map<String, Object> m = Json.object(Json.parse(body));
            String id = Json.string(m, "id", "");
            String name = Json.string(m, "title", Json.string(m, "name", ""));
            String desc = Json.string(m, "description", "");
            String bodyText = Json.string(m, "body", "");
            long downloads = Json.integer(m, "downloads", 0);
            String icon = Json.string(m, "icon_url", null);
            List<String> categories = Json.stringList(m, "categories");
            List<String> versions = Json.stringList(m, "game_versions");
            List<String> loaders = Json.stringList(m, "loaders");
            Map<String, Object> licenseObj = Json.object(m, "license");
            String license = licenseObj == null ? "unknown"
                    : Json.string(licenseObj, "name", Json.string(licenseObj, "id", "unknown"));
            return new ModDetails(id, name, desc, bodyText, downloads, icon,
                    categories, versions, loaders, license);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ─── Versions ───────────────────────────────────────────────────────────────

    /** List versions for a mod, newest first. Returns an empty list on failure. */
    public static List<VersionSummary> versions(String projectId, String gameVersion, String loader) {
        try {
            StringBuilder url = new StringBuilder(BASE).append("/project/")
                    .append(urlencode(projectId)).append("/version");
            boolean first = true;
            // The API expects JSON-array parameters: game_versions=["1.21.1"], loaders=["fabric"]
            if (gameVersion != null && !gameVersion.isBlank()) {
                url.append(first ? "?" : "&").append("game_versions=")
                        .append(urlencode("[\"" + gameVersion + "\"]"));
                first = false;
            }
            if (loader != null && !loader.isBlank()) {
                url.append(first ? "?" : "&").append("loaders=")
                        .append(urlencode("[\"" + loader + "\"]"));
            }
            String body = Net.get(url.toString(), Map.of("Accept", "application/json"));
            return parseVersions(body);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static List<VersionSummary> parseVersions(String body) {
        List<VersionSummary> results = new ArrayList<>();
        try {
            for (Object item : Json.array(Json.parse(body))) {
                Map<String, Object> m = Json.object(item);
                String id = Json.string(m, "id", "");
                String name = Json.string(m, "name", "");
                List<String> gameVersions = Json.stringList(m, "game_versions");
                List<String> loaders = Json.stringList(m, "loaders");
                String date = Json.string(m, "date_published", "");
                long downloads = Json.integer(m, "downloads", 0);
                // API v2 returns a "files" array; prefer the file flagged primary, else the first.
                String fileUrl = null;
                String fileName = "";
                String sha1 = null;
                for (Object fileItem : Json.array(m, "files")) {
                    Map<String, Object> file = Json.object(fileItem);
                    if (file == null) {
                        continue;
                    }
                    String url = Json.string(file, "url", null);
                    String fname = Json.string(file, "filename", "");
                    if (url == null || url.isBlank()) {
                        continue;
                    }
                    if (fileUrl == null || Boolean.TRUE.equals(file.get("primary"))) {
                        fileUrl = url;
                        fileName = fname;
                        Map<String, Object> hashes = Json.object(file, "hashes");
                        sha1 = hashes == null ? null : Json.string(hashes, "sha1", null);
                        if (Boolean.TRUE.equals(file.get("primary"))) {
                            break;
                        }
                    }
                }
                results.add(new VersionSummary(id, name, gameVersions, loaders, date,
                        downloads, fileUrl, fileName, sha1));
            }
        } catch (RuntimeException ignored) {}
        return results;
    }

    /**
     * Download a specific version to the given mods directory.
     * Displays progress via the consumer (bytes downloaded).
     */
    public static void downloadVersion(VersionSummary version, Path modsDir,
                                        Consumer<Long> progress, BooleanSupplier cancelled) throws IOException {
        if (version.fileUrl == null || version.fileUrl.isBlank()) {
            throw new IOException("No download URL for " + version.fileName);
        }
        Path dest = modsDir.resolve(version.fileName);
        Net.download(version.fileUrl, dest, version.sha1, progress, cancelled);
    }

    // ─── Data classes ───────────────────────────────────────────────────────────

    public record SearchHit(
            String id, String title, String description, String slug,
            long downloads, String iconUrl,
            List<String> categories, List<String> gameVersions
    ) {}

    public record ModDetails(
            String id, String title, String description, String body,
            long downloads, String iconUrl,
            List<String> categories, List<String> gameVersions,
            List<String> loaders, String license
    ) {}

    public record VersionSummary(
            String id, String name,
            List<String> gameVersions, List<String> loaders,
            String datePublished, long downloads,
            String fileUrl, String fileName, String sha1
    ) {
        public String displayName() {
            String loaders = this.loaders != null ? String.join(", ", this.loaders) : "";
            String versions = this.gameVersions != null
                    ? (this.gameVersions.size() <= 3
                    ? String.join(", ", this.gameVersions)
                    : this.gameVersions.get(0) + " … (+" + (this.gameVersions.size() - 1) + ")")
                    : "";
            return name + (versions.isEmpty() ? "" : " for " + versions)
                    + (loaders.isEmpty() ? "" : " [" + loaders + "]");
        }
    }

    private static String urlencode(String s) {
        if (s == null) return "";
        try {
            return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
