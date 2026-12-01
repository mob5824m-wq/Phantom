package phantom.launcher;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Small HTTP/download helper built only on the JDK HttpClient. */
public final class Net {
    public static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final String USER_AGENT = "PhantomLauncher/1.0 (Java 21)";

    private Net() {
    }

    public static String get(String url) throws IOException {
        HttpRequest request = requestBuilder(url).GET().build();
        return sendString(request);
    }

    public static String get(String url, Map<String, String> headers) throws IOException {
        HttpRequest.Builder builder = requestBuilder(url);
        if (headers != null) {
            headers.forEach((key, value) -> {
                if (value != null) {
                    builder.header(key, value);
                }
            });
        }
        return sendString(builder.GET().build());
    }

    public static String postForm(String url, Map<String, String> form) throws IOException {
        Response response = postFormRaw(url, form);
        if (response.status < 200 || response.status >= 300) {
            throw new IOException("HTTP " + response.status + " from " + url
                    + (response.body.isBlank() ? "" : " - " + snippet(response.body, 400)));
        }
        return response.body;
    }

    /** Same as {@link #postForm}, but keeps HTTP error bodies for OAuth error handling. */
    public static Response postFormRaw(String url, Map<String, String> form) throws IOException {
        String body = form.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest request = requestBuilder(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return sendRaw(request);
    }

    public static String postJson(String url, String json) throws IOException {
        Response response = postJsonRaw(url, json);
        if (response.status < 200 || response.status >= 300) {
            throw new IOException("HTTP " + response.status + " from " + url
                    + (response.body.isBlank() ? "" : " - " + snippet(response.body, 400)));
        }
        return response.body;
    }

    /** JSON POST that preserves error bodies, used by Xbox services. */
    public static Response postJsonRaw(String url, String json) throws IOException {
        HttpRequest request = requestBuilder(url)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        return sendRaw(request);
    }

    /**
     * Downloads a file, reusing it when it already exists with the expected SHA-1.
     * The destination is only replaced after a complete, verified download.
     */
    public static void download(String url, Path destination, String expectedSha1,
                                Consumer<Long> progress, BooleanSupplier cancelled) throws IOException {
        if (destination == null) {
            throw new IOException("Missing download destination");
        }
        String sha1 = blankToNull(expectedSha1);
        if (Files.isRegularFile(destination)) {
            try {
                if (sha1 != null && sha1.equalsIgnoreCase(sha1Of(destination))) {
                    return;
                }
                if (sha1 == null && Files.size(destination) > 0) {
                    return;
                }
            } catch (IOException ignored) {
                // Re-download if we cannot inspect the existing file.
            }
        }
        Path parent = destination.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = destination.resolveSibling(destination.getFileName() + ".part");
        try {
            HttpRequest request = requestBuilder(url).timeout(Duration.ofMinutes(5)).GET().build();
            HttpResponse<InputStream> response;
            try {
                response = CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Download interrupted", e);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String snippet = readSnippet(response.body());
                throw new IOException("HTTP " + response.statusCode() + " downloading " + url
                        + (snippet.isEmpty() ? "" : " - " + snippet));
            }
            MessageDigest digest = null;
            if (sha1 != null) {
                try {
                    digest = MessageDigest.getInstance("SHA-1");
                } catch (NoSuchAlgorithmException e) {
                    throw new IOException("SHA-1 is unavailable in this Java runtime", e);
                }
            }
            long total = 0;
            try (InputStream in = response.body();
                 OutputStream out = new BufferedOutputStream(Files.newOutputStream(temp))) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (cancelled != null && cancelled.getAsBoolean()) {
                        throw new IOException("Download cancelled");
                    }
                    out.write(buffer, 0, read);
                    if (digest != null) {
                        digest.update(buffer, 0, read);
                    }
                    total += read;
                    if (progress != null) {
                        progress.accept(total);
                    }
                }
            }
            if (digest != null && !sha1.equalsIgnoreCase(toHex(digest.digest()))) {
                throw new IOException("Checksum mismatch for " + destination.getFileName()
                        + "; the download may be corrupted");
            }
            if (total == 0) {
                throw new IOException("Empty download from " + url);
            }
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // Leftover .part files are harmless and cleaned on the next run.
            }
        }
    }

    /**
     * Fast cache check. When {@code trustSize} is true and the expected size is known,
     * a matching file size is considered sufficient; this avoids hashing thousands of
     * asset files on every launch.
     */
    public static boolean isCached(Path destination, String expectedSha1, Long expectedSize,
                                   boolean trustSize) throws IOException {
        if (destination == null || !Files.isRegularFile(destination)) {
            return false;
        }
        long size = Files.size(destination);
        if (size <= 0) {
            return false;
        }
        if (trustSize && expectedSize != null && expectedSize > 0) {
            return size == expectedSize;
        }
        String sha1 = blankToNull(expectedSha1);
        if (sha1 == null) {
            return expectedSize == null || expectedSize <= 0 || size == expectedSize;
        }
        if (expectedSize != null && expectedSize > 0 && size != expectedSize) {
            return false;
        }
        return sha1.equalsIgnoreCase(sha1Of(destination));
    }

    public static boolean isCached(Path destination, String expectedSha1, Long expectedSize) throws IOException {
        return isCached(destination, expectedSha1, expectedSize, false);
    }

    public static String sha1Of(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-1 is unavailable in this Java runtime", e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return toHex(digest.digest());
    }

    private static HttpRequest.Builder requestBuilder(String url) throws IOException {
        try {
            return HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", USER_AGENT)
                    .timeout(Duration.ofSeconds(45));
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid URL: " + url, e);
        }
    }

    private static String sendString(HttpRequest request) throws IOException {
        Response response = sendRaw(request);
        if (response.status < 200 || response.status >= 300) {
            throw new IOException("HTTP " + response.status + " from " + request.uri()
                    + (response.body.isBlank() ? "" : " - " + snippet(response.body, 400)));
        }
        return response.body;
    }

    private static Response sendRaw(HttpRequest request) throws IOException {
        HttpResponse<String> response;
        try {
            response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Network request interrupted", e);
        }
        return new Response(response.statusCode(), response.body());
    }

    private static String readSnippet(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream stream = in) {
            byte[] bytes = stream.readNBytes(4096);
            return snippet(new String(bytes, StandardCharsets.UTF_8), 300);
        }
    }

    private static String snippet(String text, int max) {
        String clean = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max) + "...";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Raw HTTP response used where error bodies carry machine-readable details. */
    public static final class Response {
        public final int status;
        public final String body;

        public Response(int status, String body) {
            this.status = status;
            this.body = body == null ? "" : body;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() || "0".equals(value) ? null : value;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16));
            out.append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }
}
