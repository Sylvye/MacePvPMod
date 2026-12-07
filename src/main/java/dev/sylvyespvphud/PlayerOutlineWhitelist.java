package dev.sylvyespvphud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Global account identities, persisted before publishing a new runtime snapshot. */
public final class PlayerOutlineWhitelist {
    public record Entry(UUID uuid, String name) {
        Entry validated() {
            if (uuid == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}"))
                throw new IllegalArgumentException("Invalid player outline account.");
            return this;
        }
    }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path;
    private volatile List<Entry> entries = List.of();
    private volatile Set<UUID> ids = Set.of();
    private boolean writable = true;
    public PlayerOutlineWhitelist(Path path) { this.path = path; }
    public List<Entry> entries() { return entries; }
    public boolean contains(UUID uuid) { return ids.contains(uuid); }
    private void publish(List<Entry> next) {
        entries = List.copyOf(next);
        ids = Set.copyOf(next.stream().map(Entry::uuid).toList());
    }
    public void load() {
        if (!Files.exists(path)) return;
        try {
            Entry[] saved = GSON.fromJson(Files.readString(path), Entry[].class);
            var clean = new LinkedHashMap<UUID, Entry>();
            for (Entry entry : Objects.requireNonNull(saved)) clean.put(entry.validated().uuid(), entry);
            publish(List.copyOf(clean.values()));
        } catch (Exception error) {
            org.slf4j.LoggerFactory.getLogger("sylvyespvphud").warn("Could not load Player Outlines whitelist", error);
            try {
                Path backup = Files.createTempFile(path.toAbsolutePath().getParent(), "player-outlines-invalid-", ".json");
                Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException backupError) { writable = false; }
        }
    }
    public boolean add(Entry entry) throws IOException {
        entry.validated();
        if (contains(entry.uuid())) return false;
        var next = new ArrayList<>(entries); next.add(entry); save(next); return true;
    }
    public boolean remove(String name) throws IOException {
        var next = entries.stream().filter(e -> !e.name().equalsIgnoreCase(name)).toList();
        if (next.size() == entries.size()) return false;
        save(next); return true;
    }
    public void observe(UUID uuid, String name) throws IOException {
        if (!contains(uuid) || entries.stream().anyMatch(e -> e.uuid().equals(uuid) && e.name().equals(name))) return;
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) return;
        save(entries.stream().map(e -> e.uuid().equals(uuid) ? new Entry(uuid, name) : e).toList());
    }
    private void save(List<Entry> next) throws IOException {
        if (!writable) throw new IOException("Invalid whitelist could not be backed up; check config permissions.");
        Path parent = path.toAbsolutePath().getParent(); Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "player-outlines-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(next) + "\n");
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            publish(next);
        } finally { Files.deleteIfExists(temporary); }
    }
}
