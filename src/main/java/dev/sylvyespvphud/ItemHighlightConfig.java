package dev.sylvyespvphud;

import java.util.*;

public record ItemHighlightConfig(boolean enabled, boolean droppedEnabled, double droppedScale,
                                  boolean droppedOutline, boolean inventoryEnabled, double intensity,
                                  List<ItemHighlightEntry> entries) {
    public static final int GOLD = 0xffaa00, PURPLE = 0xaa00aa, BLUE = 0x5555ff, GREEN = 0x55ff55;

    public static ItemHighlightConfig defaults() {
        return new ItemHighlightConfig(true, true, 1.5, true, true, .3, defaultEntries());
    }
    public static List<ItemHighlightEntry> defaultEntries() {
        var result = new ArrayList<ItemHighlightEntry>();
        add(result, GOLD, true, "elytra");
        add(result, PURPLE, true, "mace");
        add(result, BLUE, true, "tnt_minecart", "end_crystal", "obsidian", "respawn_anchor");
        add(result, BLUE, false, "netherite_sword", "netherite_spear", "netherite_axe", "netherite_pickaxe",
                "netherite_shovel", "netherite_hoe", "netherite_helmet", "netherite_chestplate",
                "netherite_leggings", "netherite_boots", "netherite_horse_armor", "netherite_nautilus_armor");
        add(result, GREEN, false, "wind_charge", "ender_pearl", "golden_apple");
        add(result, GOLD, false, "enchanted_golden_apple");
        return List.copyOf(result);
    }
    private static void add(List<ItemHighlightEntry> entries, int color, boolean dropped, String... ids) {
        for (String id : ids) entries.add(new ItemHighlightEntry(new SurvivalItemRule("minecraft:" + id, null), color, dropped, true));
    }
    public ItemHighlightConfig validated() {
        var unique = new LinkedHashMap<SurvivalItemRule, ItemHighlightEntry>();
        for (var entry : entries == null ? defaultEntries() : entries) {
            if (entry == null) throw new IllegalArgumentException("Item Highlight contains an empty entry.");
            unique.put(entry.rule(), entry);
        }
        return new ItemHighlightConfig(enabled, droppedEnabled,
                Double.isFinite(droppedScale) ? Math.clamp(droppedScale, .5, 4) : 1.5,
                droppedOutline, inventoryEnabled,
                Double.isFinite(intensity) ? Math.clamp(intensity, 0, 1) : .3, List.copyOf(unique.values()));
    }
    public ItemHighlightConfig withEnabled(boolean value) {
        return new ItemHighlightConfig(value, droppedEnabled, droppedScale, droppedOutline, inventoryEnabled, intensity, entries);
    }
    public ItemHighlightConfig withEntries(List<ItemHighlightEntry> value) {
        return new ItemHighlightConfig(enabled, droppedEnabled, droppedScale, droppedOutline, inventoryEnabled, intensity, List.copyOf(value));
    }
    public float scale(ItemHighlightEntry entry) {
        return enabled && droppedEnabled && entry != null && entry.droppedEnabled() ? (float)droppedScale : 1;
    }
    public int outlineColor(ItemHighlightEntry entry) {
        return enabled && droppedEnabled && droppedOutline && entry != null && entry.droppedEnabled() ? 0xff000000 | entry.color() : 0;
    }
    public int slotColor(ItemHighlightEntry entry) {
        return enabled && inventoryEnabled && intensity > 0 && entry != null && entry.inventoryEnabled()
                ? ((int)Math.round(intensity * 255) << 24) | entry.color() : 0;
    }
}
