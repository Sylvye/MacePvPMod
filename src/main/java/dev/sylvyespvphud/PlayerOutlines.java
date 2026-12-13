package dev.sylvyespvphud;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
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
    static void activate(PlayerOutlineConfig next) { config = next; }
    public static void style(EntityRenderState state, PlayerOutlineConfig config, Integer color) {
        var highlight = (PlayerOutlineState)state;
        boolean styled = config.enabled() && color != null;
        boolean shader = styled && config.shaderEnabled();
        highlight.sylvyespvphud$tint(shader ? config.tint(color) : -1);
        highlight.sylvyespvphud$glow(shader ? config.glowIntensity() : 0);
        highlight.sylvyespvphud$outline(styled && config.outlineEnabled() && !state.appearsGlowing() ? 0xff000000 | color : 0);
    }
    public static PlayerOutlineWhitelist.PlayerList listFor(Entity entity) {
        return config.enabled() && entity instanceof Player && entity != Minecraft.getInstance().player
                ? WHITELIST.listFor(entity.getUUID()) : null;
    }
    /** Called on the client thread; network work is always off-thread. */
    public static void add(String username, Consumer<String> feedback) {
        add(username, null, feedback);
    }
    static void add(String username, UUID listId, Consumer<String> feedback) {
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
            try {
                if (listId == null) {
                    feedback.accept(WHITELIST.add(entry) ? "Added " + entry.name() + " to Default." : entry.name() + " is already in Player Outlines.");
                    return;
                }
                var destination = WHITELIST.list(listId);
                var previous = WHITELIST.listFor(entry.uuid());
                if (!WHITELIST.assign(listId, entry)) {
                    feedback.accept(entry.name() + " is already in " + destination.name() + ".");
                } else {
                    feedback.accept((previous == null ? "Added " : "Moved ") + entry.name() + " to " + destination.name() + ".");
                }
            }
            catch (IllegalArgumentException failure) { feedback.accept(failure.getMessage()); }
            catch (IOException failure) { feedback.accept("Could not save Player Outlines: " + failure.getMessage()); }
        }));
    }
    public static void remove(String name, Consumer<String> feedback) {
        try { feedback.accept(WHITELIST.remove(name) ? "Removed " + name + " from Player Outlines." : name + " is not in Player Outlines."); }
        catch (IOException error) { feedback.accept("Could not save Player Outlines: " + error.getMessage()); }
    }
    private static Stream<String> onlineNames() {
        var connection = Minecraft.getInstance().getConnection();
        return connection == null ? Stream.empty()
                : connection.getOnlinePlayers().stream().map(p -> p.getProfile().name());
    }
    static final class AddCommand {
        private static final DynamicCommandExceptionType UNKNOWN_LIST = new DynamicCommandExceptionType(
                name -> Component.literal("Unknown player list \"" + name + "\". Use /playeroutline list to see your lists."));

        static LiteralArgumentBuilder<FabricClientCommandSource> build(PlayerOutlineWhitelist lists,
                Supplier<Stream<String>> onlineNames, BiConsumer<String, UUID> add) {
            return literal("add").then(argument("username", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(onlineNames.get(), builder))
                    .executes(context -> {
                        add.accept(StringArgumentType.getString(context, "username"), null);
                        return 1;
                    })
                    .then(argument("list", StringArgumentType.greedyString())
                            .suggests((context, builder) -> {
                                String prefix = builder.getRemainingLowerCase();
                                lists.lists().stream().map(PlayerOutlineWhitelist.PlayerList::name)
                                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix)).forEach(builder::suggest);
                                return builder.buildFuture();
                            })
                            .executes(context -> {
                                String name = StringArgumentType.getString(context, "list").strip();
                                var destination = lists.lists().stream().filter(list -> list.name().equalsIgnoreCase(name)).findFirst();
                                if (destination.isEmpty()) throw UNKNOWN_LIST.create(name);
                                add.accept(StringArgumentType.getString(context, "username"), destination.get().id());
                                return 1;
                            })));
        }
    }
    public static void register() {
        WHITELIST.load();
        PlayerOutlineRenderer.initialize();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(literal("playeroutline")
                .executes(context -> { SylvyesPvPHud.message("Usage: /playeroutline add <username> [list name] | remove <username> | list"); return 1; })
                .then(AddCommand.build(WHITELIST, PlayerOutlines::onlineNames,
                        (username, list) -> add(username, list, SylvyesPvPHud::message)))
                .then(literal("remove").then(argument("username", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(WHITELIST.entries().stream().map(PlayerOutlineWhitelist.Entry::name), builder))
                        .executes(context -> { remove(StringArgumentType.getString(context,"username"), SylvyesPvPHud::message); return 1; })))
                .then(literal("list").executes(context -> {
                    for (var list : WHITELIST.lists()) {
                        String players = String.join(", ", list.players().stream().map(PlayerOutlineWhitelist.Entry::name).toList());
                        SylvyesPvPHud.message(list.name() + ": " + (players.isEmpty() ? "(empty)" : players));
                    }
                    return 1;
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
