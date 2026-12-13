package dev.sylvyespvphud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

final class UpdateChecker {
    private static final URI LATEST_RELEASE = URI.create("https://api.github.com/repos/Sylvye/MacePvPMod/releases/latest");
    private static final String RELEASE_PAGE = "https://github.com/Sylvye/MacePvPMod/releases/tag/";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Pattern RELEASE_TAG = Pattern.compile("v?[0-9]+\\.[0-9]+\\.[0-9]+");
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static volatile Update available;

    record Update(String version, URI url) {}

    private UpdateChecker() {}

    static void start() {
        FabricLoader.getInstance().getModContainer("sylvyespvphud").ifPresent(mod -> {
            var client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            var request = HttpRequest.newBuilder(LATEST_RELEASE)
                    .timeout(TIMEOUT)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SylvyesPvPHud")
                    .build();
            check(client, request, mod.getMetadata().getVersion())
                    .thenAccept(update -> available = update);
        });
    }

    static Update available() {
        return available;
    }

    static CompletableFuture<Update> check(HttpClient client, HttpRequest request, Version installedVersion) {
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .orTimeout(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .thenApply(response -> response.statusCode() == 200 ? newerRelease(response.body(), installedVersion) : null)
                .exceptionally(error -> null);
    }

    private static Update newerRelease(String body, Version installedVersion) {
        try {
            var release = GSON.fromJson(body, JsonObject.class);
            if (release == null || !(release.get("tag_name") instanceof JsonPrimitive tagElement)
                    || !tagElement.isString()) return null;

            String tag = tagElement.getAsString();
            if (!RELEASE_TAG.matcher(tag).matches()) return null;

            String version = tag.startsWith("v") ? tag.substring(1) : tag;
            if (SemanticVersion.parse(version).compareTo(installedVersion) <= 0) return null;
            return new Update(version, URI.create(RELEASE_PAGE + tag));
        } catch (JsonParseException | VersionParsingException error) {
            return null;
        }
    }
}
