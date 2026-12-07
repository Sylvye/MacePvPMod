package dev.sylvyespvphud;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.*;

public final class PlayerOutlines {
    public static final PlayerOutlineWhitelist WHITELIST = new PlayerOutlineWhitelist(
            FabricLoader.getInstance().getConfigDir().resolve("sylvyespvphud-player-outlines-whitelist.json"));
    private static PlayerOutlineConfig config = PlayerOutlineConfig.defaults();
    private static final Set<String> pending = new HashSet<>();
    private static int ticks;
    private PlayerOutlines() {}
    public static PlayerOutlineConfig config() { return config; }
    static void activate(PlayerOutlineConfig next) { config = next.validated(); }
    public static boolean selected(Entity entity) {
        return entity instanceof Player && entity != Minecraft.getInstance().player && WHITELIST.contains(entity.getUUID());
    }
    public static boolean outline(Entity entity) {
        return config.enabled() && config.mode() == PlayerOutlineConfig.Mode.VANILLA_GLOW && selected(entity);
    }
    public static int tint(Entity entity) {
        return config.enabled() && config.mode() == PlayerOutlineConfig.Mode.SHADER && selected(entity) ? config.tint() : -1;
    }
    /** Called on the client thread; network work is always off-thread. */
    public static void add(String username, Consumer<String> feedback) {
        String name = username.trim();
        if (!name.matches("[A-Za-z0-9_]{1,16}")) { feedback.accept("Enter a Java username (1–16 letters, numbers, or underscores)."); return; }
        String key = name.toLowerCase(Locale.ROOT);
        if (!pending.add(key)) { feedback.accept("Already looking up " + name + "."); return; }
        feedback.accept("Looking up " + name + "…");
        Minecraft mc = Minecraft.getInstance();
        PlayerOutlineLookup.resolve(name, mc.services().profileRepository(), net.minecraft.util.Util.ioPool())
                .whenComplete((entry, error) -> mc.execute(() -> {
            pending.remove(key);
            if (error != null) {
                feedback.accept(PlayerOutlineLookup.failureMessage(name, error));
                return;
            }
            try { feedback.accept(WHITELIST.add(entry) ? "Added " + entry.name() + " to Player Outlines." : entry.name() + " is already in Player Outlines."); }
            catch (IOException failure) { feedback.accept("Could not save Player Outlines: " + failure.getMessage()); }
        }));
    }
    public static void remove(String name, Consumer<String> feedback) {
        try { feedback.accept(WHITELIST.remove(name) ? "Removed " + name + " from Player Outlines." : name + " is not in Player Outlines."); }
        catch (IOException error) { feedback.accept("Could not save Player Outlines: " + error.getMessage()); }
    }
    private static java.util.stream.Stream<String> onlineNames() {
        var connection = Minecraft.getInstance().getConnection();
        return connection == null ? java.util.stream.Stream.empty()
                : connection.getOnlinePlayers().stream().map(p -> p.getProfile().name());
    }
    public static void register() {
        WHITELIST.load();
        PlayerOutlineRenderer.initialize();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("playeroutline")
                .executes(context -> { SylvyesPvPHud.message("Usage: /playeroutline add <username> | remove <username> | list"); return 1; })
                .then(literal("add").then(argument("username", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(onlineNames(), builder))
                        .executes(context -> { add(StringArgumentType.getString(context,"username"), SylvyesPvPHud::message); return 1; })))
                .then(literal("remove").then(argument("username", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(WHITELIST.entries().stream().map(PlayerOutlineWhitelist.Entry::name), builder))
                        .executes(context -> { remove(StringArgumentType.getString(context,"username"), SylvyesPvPHud::message); return 1; })))
                .then(literal("list").executes(context -> {
                    SylvyesPvPHud.message(WHITELIST.entries().isEmpty() ? "Player Outlines whitelist is empty." : "Player Outlines: " + String.join(", ", WHITELIST.entries().stream().map(PlayerOutlineWhitelist.Entry::name).toList())); return 1;
                }))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++ticks % 100 != 0 || mc.getConnection() == null) return;
            for (var info : mc.getConnection().getOnlinePlayers()) {
                var profile = info.getProfile();
                try { WHITELIST.observe(profile.id(), profile.name()); }
                catch (IOException error) { org.slf4j.LoggerFactory.getLogger("sylvyespvphud").warn("Could not refresh Player Outlines name", error); }
            }
        });
    }
}
