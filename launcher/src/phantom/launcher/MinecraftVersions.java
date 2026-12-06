package phantom.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The Mojang version manifest ({@code version_manifest_v2.json}): the catalog of every
 * launchable Minecraft version.
 *
 * <p>The manifest is cached in the game directory and refreshed when older than an hour; a stale
 * cache is still used when the network is unavailable, so installed versions keep launching
 * offline. The picker offers every release from {@link #MINIMUM_RELEASE} (1.8.9) up plus every
 * snapshot; betas and alphas stay out of the picker.
 */
public final class MinecraftVersions {
    public static final String MANIFEST_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    /** Oldest release the picker offers; everything from 1.8.9 up, plus snapshots. */
    public static final String MINIMUM_RELEASE = "1.8.9";
    /** The cached manifest is refreshed after this long. */
    private static final Duration STALE_AFTER = Duration.ofHours(1);
    /** 1.8.9's release date; releases older than this are outside the supported range. */
    private static final Instant RELEASE_CUTOFF = Instant.parse("2015-12-09T00:00:00Z");

    private MinecraftVersions() {
    }

    /** One entry of the manifest. */
    public record Entry(String id, String type, String url, String sha1, Instant releaseTime) {
        public boolean isRelease() {
            return "release".equals(type);
        }

        public boolean isSnapshot() {
            return "snapshot".equals(type);
        }

        /** True for pre-releases and release candidates, which the manifest lists as snapshots. */
        public boolean isPreRelease() {
            return isSnapshot() && (id.contains("-pre") || id.contains("-rc"));
        }

        /** True when the launcher offers this version: releases from 1.8.9 up plus every snapshot. */
        public boolean isSupported() {
            if (isSnapshot()) {
                return true;
            }
            return isRelease() && releaseTime != null && !releaseTime.isBefore(RELEASE_CUTOFF);
        }

        /** Human-readable type for the picker, e.g. "release", "snapshot" or "pre-release". */
        public String typeLabel() {
            if (isPreRelease()) {
                return "pre-release";
            }
            return isRelease() ? "release" : isSnapshot() ? "snapshot" : String.valueOf(type);
        }
    }

    /** Filter for the version picker. */
    public enum Kind {
        ALL("All"),
        RELEASE("Releases"),
        SNAPSHOT("Snapshots"),
        PRE_RELEASE("Pre-releases & RCs");

        public final String label;

        Kind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }

        boolean matches(Entry entry) {
            return switch (this) {
                case ALL -> true;
                case RELEASE -> entry.isRelease();
                case SNAPSHOT -> entry.isSnapshot() && !entry.isPreRelease();
                case PRE_RELEASE -> entry.isPreRelease();
            };
        }
    }

    /** A parsed manifest: entries sorted newest first (ties keep manifest order). */
    public static final class Catalog {
        private final List<Entry> entries;

        Catalog(List<Entry> entries) {
            this.entries = List.copyOf(entries);
        }

        public List<Entry> entries() {
            return entries;
        }

        /** Supported entries (releases from 1.8.9 up plus snapshots) of the given kind, newest first. */
        public List<Entry> select(Kind kind) {
            List<Entry> result = new ArrayList<>();
            for (Entry entry : entries) {
                if (entry.isSupported() && kind.matches(entry)) {
                    result.add(entry);
                }
            }
            return result;
        }

        public Entry byId(String id) {
            if (id == null) {
                return null;
            }
            for (Entry entry : entries) {
                if (entry.id().equals(id)) {
                    return entry;
                }
            }
            return null;
        }

        /** The version JSON URL for an id, with a clear error when the manifest does not list it. */
        public String urlFor(String id) throws IOException {
            Entry entry = byId(id);
            if (entry != null) {
                if (entry.url() == null || entry.url().isBlank()) {
                    throw new IOException("Version " + id + " has no download URL in the Mojang manifest.");
                }
                return entry.url();
            }
            throw new IOException("Version " + id + " is not in the Mojang version manifest. "
                    + "Install it with Minecraft or select an installed version.");
        }
    }

    /**
     * Loads the manifest, refreshing the cache in {@code gameDir/versions} when stale. Falls back
     * to the stale cache when offline so installed versions keep working without a network.
     */
    public static Catalog load(Path gameDir) throws IOException {
        Path cache = manifestPath(gameDir);
        if (Files.isRegularFile(cache) && age(cache).compareTo(STALE_AFTER) < 0) {
            try {
                return parse(Files.readString(cache, StandardCharsets.UTF_8));
            } catch (IOException e) {
                // A corrupt cache is re-downloaded below.
            }
        }
        try {
            String body = Net.get(MANIFEST_URL);
            Catalog catalog = parse(body); // Validate before replacing the cache.
            writeCache(cache, body);
            return catalog;
        } catch (IOException e) {
            if (Files.isRegularFile(cache)) {
                try {
                    return parse(Files.readString(cache, StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                    // Fall through to the clear network error.
                }
            }
            throw new IOException("Cannot fetch the Minecraft version manifest: " + e.getMessage(), e);
        }
    }

    private static Path manifestPath(Path gameDir) {
        return gameDir.resolve("versions").resolve("version_manifest_v2.json");
    }

    private static Duration age(Path file) throws IOException {
        try {
            return Duration.between(Files.getLastModifiedTime(file).toInstant(), Instant.now());
        } catch (IOException e) {
            return Duration.ofSeconds(Long.MAX_VALUE);
        }
    }

    private static void writeCache(Path cache, String body) {
        try {
            Files.createDirectories(cache.getParent());
            Path temp = Files.createTempFile(cache.getParent(), cache.getFileName().toString(), ".part");
            Files.writeString(temp, body, StandardCharsets.UTF_8);
            try {
                Files.move(temp, cache, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, cache, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            // Caching is best effort; the manifest is already in memory.
        }
    }

    /** Parses a {@code version_manifest_v2.json} body; entries are sorted newest first. */
    public static Catalog parse(String body) throws IOException {
        List<Entry> entries = new ArrayList<>();
        Map<String, Object> root;
        try {
            root = Json.object(Json.parse(body == null ? "" : body));
        } catch (RuntimeException e) {
            throw new IOException("The Minecraft version manifest is malformed.", e);
        }
        for (Object item : Json.array(root, "versions")) {
            Map<String, Object> entry;
            try {
                entry = Json.object(item);
            } catch (RuntimeException e) {
                continue;
            }
            String id = Json.string(entry, "id", "");
            if (id.isBlank()) {
                continue;
            }
            entries.add(new Entry(id, Json.string(entry, "type", ""),
                    Json.string(entry, "url", ""), Json.string(entry, "sha1", ""),
                    parseTime(Json.string(entry, "releaseTime", ""))));
        }
        if (entries.isEmpty()) {
            throw new IOException("The Minecraft version manifest is malformed (no versions).");
        }
        entries.sort(Comparator.comparing(Entry::releaseTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return new Catalog(entries);
    }

    /** Manifest timestamps look like {@code 2015-12-09T10:15:16+00:00}. */
    private static Instant parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException e) {
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }
}
