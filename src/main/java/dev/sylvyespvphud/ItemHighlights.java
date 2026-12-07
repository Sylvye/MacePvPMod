package dev.sylvyespvphud;

import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Registry-independent configuration; lookups are rebuilt only on profile activation. */
public final class ItemHighlights {
    private static ItemHighlightConfig config = ItemHighlightConfig.defaults();
    private static Map<SurvivalItemRule, ItemHighlightEntry> entries = index(config);
    private ItemHighlights() {}
    public static ItemHighlightConfig config() { return config; }
    static void activate(ItemHighlightConfig next) {
        config = next.validated();
        entries = index(config);
    }
    private static Map<SurvivalItemRule, ItemHighlightEntry> index(ItemHighlightConfig next) {
        var result = new HashMap<SurvivalItemRule, ItemHighlightEntry>();
        for (var entry : next.entries()) result.put(entry.rule(), entry);
        return Map.copyOf(result);
    }
    public static ItemHighlightEntry entry(ItemStack stack) {
        return stack.isEmpty() ? null : entries.get(SurvivalItems.rule(stack));
    }
    public static int slotColor(ItemStack stack) { return config.slotColor(entry(stack)); }
    public static boolean collectingOutlines() { return config.enabled() && config.droppedEnabled() && config.droppedOutline(); }
}
