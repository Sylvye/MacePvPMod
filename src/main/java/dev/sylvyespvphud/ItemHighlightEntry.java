package dev.sylvyespvphud;

import java.util.Objects;

/** A whitelist identity and its independent ground/inventory visibility. */
public record ItemHighlightEntry(SurvivalItemRule rule, int color, boolean droppedEnabled, boolean inventoryEnabled) {
    public ItemHighlightEntry {
        Objects.requireNonNull(rule, "Item Highlight entry is missing an item.");
        color = Math.clamp(color, 0, 0xffffff);
    }
    public ItemHighlightEntry withColor(int value) { return new ItemHighlightEntry(rule, value, droppedEnabled, inventoryEnabled); }
    public ItemHighlightEntry withDropped(boolean value) { return new ItemHighlightEntry(rule, color, value, inventoryEnabled); }
    public ItemHighlightEntry withInventory(boolean value) { return new ItemHighlightEntry(rule, color, droppedEnabled, value); }
}
