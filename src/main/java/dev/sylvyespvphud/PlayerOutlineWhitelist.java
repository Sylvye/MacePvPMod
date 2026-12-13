package dev.sylvyespvphud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Client-thread edits to global player lists, persisted before publishing a render snapshot. */
public final class PlayerOutlineWhitelist {
    private static final UUID STARTER_LIST = new UUID(0, 0);
    public static final int STARTER_COLOR = 0x55ff55;
    public static final int MAX_LIST_NAME = 32;

    public record Entry(UUID uuid, String name) {
        Entry validated() {
            if (uuid == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}"))
                throw new IllegalArgumentException("Invalid player outline account.");
            return this;
        }
    }
    public record PlayerList(UUID id, String name, Integer color, List<Entry> players) {
        private PlayerList withPlayers(List<Entry> entries) { return new PlayerList(id, name, color, List.copyOf(entries)); }
    }
    private record SavedLists(int version, List<PlayerList> lists) {}
    private record Snapshot(List<PlayerList> lists, List<Entry> entries, Map<UUID, PlayerList> membership) {}
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path;
    private volatile Snapshot snapshot = snapshot(List.of(starterList(STARTER_COLOR, List.of())));
    private boolean writable = true;
    public PlayerOutlineWhitelist(Path path) { this.path = path; }
    public List<PlayerList> lists() { return snapshot.lists(); }
    public List<Entry> entries() { return snapshot.entries(); }
    public boolean contains(UUID uuid) { return snapshot.membership().containsKey(uuid); }
    public PlayerList listFor(UUID player) { return snapshot.membership().get(player); }
    public PlayerList list(UUID id) {
        return lists().stream().filter(list -> list.id().equals(id)).findFirst().orElse(null);
    }

    private static PlayerList starterList(int color, List<Entry> players) {
        return new PlayerList(STARTER_LIST, "Default", color, List.copyOf(players));
    }
    private static Snapshot snapshot(List<PlayerList> lists) {
        var membership = new HashMap<UUID, PlayerList>();
        var entries = new ArrayList<Entry>();
        for (var list : lists) {
            for (var entry : list.players()) {
                if (membership.putIfAbsent(entry.validated().uuid(), list) != null)
                    throw new IllegalArgumentException("A player belongs to more than one list.");
                entries.add(entry);
            }
        }
        return new Snapshot(List.copyOf(lists), List.copyOf(entries), Map.copyOf(membership));
    }
    public void load() { load(STARTER_COLOR); }
    public void load(int legacyColor) {
        if (!Files.exists(path)) return;
        boolean migrate;
        try {
            var json = JsonParser.parseString(Files.readString(path));
            if (json.isJsonArray()) {
                var entries = new LinkedHashMap<UUID, Entry>();
                for (var entry : GSON.fromJson(json, Entry[].class)) entries.put(entry.validated().uuid(), entry);
                snapshot = snapshot(List.of(starterList(legacyColor, List.copyOf(entries.values()))));
                migrate = true;
            } else {
                var saved = GSON.fromJson(json, SavedLists.class);
                if (saved == null || (saved.version() != 1 && saved.version() != 2))
                    throw new IllegalArgumentException("Unknown player list version.");
                migrate = saved.version() == 1;
                var lists = new ArrayList<PlayerList>();
                var ids = new HashSet<UUID>();
                var names = new HashSet<String>();
                for (var list : saved.lists()) {
                    if (list.id() == null || !ids.add(list.id())) throw new IllegalArgumentException("Invalid player list ID.");
                    String name = validateName(list.name());
                    Integer color = list.color();
                    if (migrate && STARTER_LIST.equals(list.id()) && color == null) color = legacyColor;
                    if (!names.add(name.toLowerCase(Locale.ROOT)) || color == null || color < 0 || color > 0xffffff)
                        throw new IllegalArgumentException("Invalid player list name or color.");
                    lists.add(new PlayerList(list.id(), name, color, List.copyOf(list.players())));
                }
                snapshot = snapshot(lists);
            }
            writable = true;
        } catch (Exception error) {
            org.slf4j.LoggerFactory.getLogger("sylvyespvphud").warn("Could not load Player Outlines lists", error);
            try {
                Path backup = Files.createTempFile(path.toAbsolutePath().getParent(), "player-outlines-invalid-", ".json");
                Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException backupError) { writable = false; }
            return;
        }
        if (migrate) {
            try { save(lists()); }
            catch (IOException error) {
                org.slf4j.LoggerFactory.getLogger("sylvyespvphud").warn("Could not persist migrated player lists", error);
            }
        }
    }
    public boolean add(Entry entry) throws IOException {
        return assign(soleList().id(), entry);
    }
    PlayerList soleList() {
        var lists = lists();
        if (lists.isEmpty()) throw new IllegalArgumentException("Create a player list in Manage lists first.");
        if (lists.size() > 1) throw new IllegalArgumentException("Specify a list name. Use /playeroutline list to see your lists.");
        return lists.getFirst();
    }
    public boolean assign(UUID id, Entry entry) throws IOException {
        entry.validated();
        var destination = requireList(id);
        var source = listFor(entry.uuid());
        if (destination.equals(source)) return false;
        var next = new ArrayList<>(lists());
        if (source != null) replace(next, source, source.withPlayers(source.players().stream()
                .filter(player -> !player.uuid().equals(entry.uuid())).toList()));
        var players = new ArrayList<>(destination.players());
        players.add(entry);
        replace(next, destination, destination.withPlayers(players));
        save(next);
        return true;
    }
    public PlayerList create(String name, int color) throws IOException {
        var list = new PlayerList(UUID.randomUUID(), uniqueName(name, null), color & 0xffffff, List.of());
        var next = new ArrayList<>(lists());
        next.add(list);
        save(next);
        return list;
    }
    public void rename(UUID id, String name) throws IOException {
        var list = requireList(id);
        update(list, new PlayerList(id, uniqueName(name, id), list.color(), list.players()));
    }
    public void recolor(UUID id, int color) throws IOException {
        var list = requireList(id);
        update(list, new PlayerList(id, list.name(), color & 0xffffff, list.players()));
    }
    public void delete(UUID id) throws IOException {
        var list = requireList(id);
        var next = new ArrayList<>(lists());
        next.remove(list);
        save(next);
    }
    public boolean remove(String name) throws IOException {
        var next = lists().stream().map(list -> list.withPlayers(list.players().stream()
                .filter(entry -> !entry.name().equalsIgnoreCase(name)).toList())).toList();
        if (next.equals(lists())) return false;
        save(next);
        return true;
    }
    public void remove(UUID id, UUID player) throws IOException {
        var list = requireList(id);
        update(list, list.withPlayers(list.players().stream().filter(entry -> !entry.uuid().equals(player)).toList()));
    }
    public void observe(UUID uuid, String name) throws IOException {
        var list = listFor(uuid);
        if (list == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}")) return;
        if (list.players().stream().anyMatch(entry -> entry.uuid().equals(uuid) && entry.name().equals(name))) return;
        update(list, list.withPlayers(list.players().stream().map(e -> e.uuid().equals(uuid) ? new Entry(uuid, name) : e).toList()));
    }
    private PlayerList requireList(UUID id) {
        var list = list(id);
        if (list == null) throw new IllegalArgumentException("This player list no longer exists.");
        return list;
    }
    private static String validateName(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_LIST_NAME || trimmed.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Enter a list name with 1–32 characters.");
        return trimmed;
    }
    private String uniqueName(String name, UUID id) {
        String trimmed = validateName(name);
        if (lists().stream().anyMatch(list -> !list.id().equals(id) && list.name().equalsIgnoreCase(trimmed)))
            throw new IllegalArgumentException("A list with that name already exists.");
        return trimmed;
    }
    private void update(PlayerList before, PlayerList after) throws IOException {
        if (before.equals(after)) return;
        var next = new ArrayList<>(lists());
        replace(next, before, after);
        save(next);
    }
    private static void replace(List<PlayerList> lists, PlayerList before, PlayerList after) {
        lists.set(lists.indexOf(before), after);
    }
    private void save(List<PlayerList> next) throws IOException {
        if (!writable) throw new IOException("Invalid player lists could not be backed up. Check config permissions.");
        var verified = snapshot(next);
        Path parent = path.toAbsolutePath().getParent(); Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "player-outlines-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(new SavedLists(2, verified.lists())) + "\n");
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            snapshot = verified;
        } finally { Files.deleteIfExists(temporary); }
    }
}
