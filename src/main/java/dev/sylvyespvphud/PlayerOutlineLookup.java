package dev.sylvyespvphud;

import com.mojang.authlib.GameProfileRepository;
import com.mojang.authlib.ProfileLookupCallback;
import java.util.UUID;
import java.util.concurrent.*;

/** Account lookup has no dependency on a world, connection, or settings profile. */
final class PlayerOutlineLookup {
    private PlayerOutlineLookup() {}
    static CompletableFuture<PlayerOutlineWhitelist.Entry> resolve(String name, GameProfileRepository repository, Executor executor) {
        var result = new CompletableFuture<PlayerOutlineWhitelist.Entry>();
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) {
            result.completeExceptionally(new IllegalArgumentException("Invalid Java username."));
            return result;
        }
        CompletableFuture.runAsync(() -> {
            try {
                repository.findProfilesByNames(new String[]{name}, new ProfileLookupCallback() {
                    public void onProfileLookupSucceeded(String canonicalName, UUID uuid) {
                        try { result.complete(new PlayerOutlineWhitelist.Entry(uuid, canonicalName).validated()); }
                        catch (RuntimeException error) { result.completeExceptionally(error); }
                    }
                    public void onProfileLookupFailed(String requested, Exception error) { result.completeExceptionally(error); }
                });
            } catch (Exception error) { result.completeExceptionally(error); }
        }, executor);
        return result.orTimeout(15, TimeUnit.SECONDS);
    }
    static String failureMessage(String name, Throwable error) {
        while (error.getCause() != null) error = error.getCause();
        boolean missing = error instanceof com.mojang.authlib.yggdrasil.ProfileNotFoundException
                || error instanceof com.mojang.authlib.exceptions.MinecraftClientHttpException http && http.getStatus() == 404;
        return missing ? "No Java account exists with username " + name + "."
                : "Could not look up " + name + "; check your connection and try again.";
    }
}
