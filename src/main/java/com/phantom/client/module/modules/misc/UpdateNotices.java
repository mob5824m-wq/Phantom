package com.phantom.client.module.modules.misc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.phantom.client.PhantomClient;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.util.Mc;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Safety: check (once per enable, offline-tolerant) whether a newer Phantom release exists
 * on GitHub Releases, and print an update notice. Never auto-downloads or auto-installs.
 */
public final class UpdateNotices extends Module {
    /** Repo whose latest release tag is compared against {@link PhantomClient#VERSION}. */
    private static final String LATEST_RELEASE_URL =
            "https://api.github.com/repos/mob5824m-wq/Phantom/releases/latest";

    public UpdateNotices() { super("UpdateNotices", "Notify when a newer Phantom release exists.", Category.MISC); }

    @Override
    protected void onEnable() {
        Thread check = new Thread(this::checkForUpdate, "phantom-update-check");
        check.setDaemon(true);
        check.start();
    }

    /** Best-effort check; prints nothing on network/parse/version failures. */
    public void checkForUpdate() {
        String latestTag = fetchLatestTag();
        if (latestTag == null || latestTag.isBlank()) return;
        String current = PhantomClient.VERSION == null ? "" : PhantomClient.VERSION.trim();
        String candidate = stripLeadingV(latestTag.trim());
        String currentNormalized = stripLeadingV(current);
        if (candidate.isEmpty() || candidate.equalsIgnoreCase(currentNormalized)) return;
        if (!isProbablyNewer(candidate, currentNormalized)) return;

        String message = "UpdateNotices: newer Phantom release available: " + latestTag
                + " (running " + current + "). See https://github.com/mob5824m-wq/Phantom/releases";
        PhantomClient.LOGGER.info(message);
        // GUI chat may not exist; guard. Run on the client thread for chat dispatch.
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null && Mc.inGame()) mc.execute(() -> Mc.message(message));
        } catch (Throwable ignored) { }
    }

    /** Returns {@code tag_name} of the latest GitHub release, or null on any failure. */
    private String fetchLatestTag() {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(8))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST_RELEASE_URL))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "PhantomClient-UpdateCheck/" + PhantomClient.VERSION)
                    .GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            if (json.has("tag_name") && json.get("tag_name").isJsonPrimitive()) {
                return json.get("tag_name").getAsString();
            }
        } catch (Exception e) {
            // Offline, rate-limited, no releases yet, malformed JSON - no notice.
        } catch (LinkageError ignored) { }
        return null;
    }

    private static String stripLeadingV(String version) {
        return version.startsWith("v") || version.startsWith("V") ? version.substring(1) : version;
    }

    /** Rough semantic compare: numeric dot-separated segments; unparseable = notify if different. */
    private static boolean isProbablyNewer(String candidate, String current) {
        int[] a = numericSegments(candidate);
        int[] b = numericSegments(current);
        if (a == null || b == null) return !candidate.equalsIgnoreCase(current);
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int ai = i < a.length ? a[i] : 0;
            int bi = i < b.length ? b[i] : 0;
            if (ai != bi) return ai > bi;
        }
        return false;
    }

    private static int[] numericSegments(String version) {
        // Strip any pre-release suffix after '-' or '+'; compare only numeric dot-separated core.
        int cut = version.indexOf('-');
        if (cut < 0) cut = version.indexOf('+');
        String core = cut >= 0 ? version.substring(0, cut) : version;
        String[] parts = core.split("\\.");
        int[] segments = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) segments[i] = Integer.parseInt(parts[i].trim());
        } catch (NumberFormatException e) { return null; }
        return segments;
    }
}
