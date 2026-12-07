package dev.sylvyespvphud;

import com.google.gson.Gson;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ItemHighlightConfigTest {
    @TempDir Path directory;
    private static ItemHighlightEntry entry(String id) {
        return ItemHighlightConfig.defaultEntries().stream().filter(e -> e.rule().item().equals("minecraft:" + id)).findFirst().orElseThrow();
    }
    @Test void defaultsMatchLootPriorities() {
        var c = ItemHighlightConfig.defaults().validated();
        assertTrue(c.enabled()); assertTrue(c.droppedEnabled()); assertTrue(c.droppedOutline()); assertTrue(c.inventoryEnabled());
        assertEquals(1.5, c.droppedScale()); assertEquals(.3, c.intensity()); assertEquals(22, c.entries().size());
        assertEquals(ItemHighlightConfig.GOLD, entry("elytra").color());
        assertEquals(ItemHighlightConfig.PURPLE, entry("mace").color());
        for (String id : List.of("end_crystal", "respawn_anchor", "obsidian", "tnt_minecart")) {
            assertEquals(ItemHighlightConfig.BLUE, entry(id).color()); assertTrue(entry(id).droppedEnabled());
        }
        for (var e : c.entries()) {
            assertTrue(e.inventoryEnabled());
            if (e.rule().item().contains("netherite_")) { assertEquals(ItemHighlightConfig.BLUE, e.color()); assertFalse(e.droppedEnabled()); }
        }
        for (String id : List.of("wind_charge", "ender_pearl", "golden_apple")) {
            assertEquals(ItemHighlightConfig.GREEN, entry(id).color()); assertFalse(entry(id).droppedEnabled());
        }
        assertEquals(ItemHighlightConfig.GOLD, entry("enchanted_golden_apple").color()); assertFalse(entry("enchanted_golden_apple").droppedEnabled());
    }
    @Test void itemFlagsAreIndependentAndRetainColorWhenOff() {
        var c = ItemHighlightConfig.defaults(); var e = entry("mace");
        var inventoryOnly = e.withDropped(false);
        assertEquals(1, c.scale(inventoryOnly)); assertEquals(0, c.outlineColor(inventoryOnly)); assertNotEquals(0, c.slotColor(inventoryOnly));
        var droppedOnly = e.withInventory(false);
        assertEquals(1.5f, c.scale(droppedOnly)); assertEquals(0xffaa00aa, c.outlineColor(droppedOnly)); assertEquals(0, c.slotColor(droppedOnly));
        var off = inventoryOnly.withInventory(false);
        assertEquals(e.color(), off.color()); assertEquals(0, c.slotColor(off)); assertEquals(0, c.outlineColor(off));
        assertEquals(1, c.scale(null)); assertEquals(0, c.outlineColor(null)); assertEquals(0, c.slotColor(null));
    }
    @Test void sectionAndMasterTogglesAreIndependent() {
        var entries = ItemHighlightConfig.defaultEntries(); var e = entry("elytra");
        var groundOff = new ItemHighlightConfig(true, false, 3, true, true, .5, entries);
        assertEquals(1, groundOff.scale(e)); assertEquals(0, groundOff.outlineColor(e)); assertNotEquals(0, groundOff.slotColor(e));
        var inventoryOff = new ItemHighlightConfig(true, true, 3, false, false, .5, entries);
        assertEquals(3, inventoryOff.scale(e)); assertEquals(0, inventoryOff.outlineColor(e)); assertEquals(0, inventoryOff.slotColor(e));
        var disabled = groundOff.withEnabled(false);
        assertEquals(1, disabled.scale(e)); assertEquals(0, disabled.slotColor(e)); assertEquals(entries, disabled.entries());
    }
    @Test void opacityBoundsIncludeCompletelyTransparentAndOpaque() {
        var e = entry("elytra");
        assertEquals(0, new ItemHighlightConfig(true,true,1,true,true,0,List.of(e)).slotColor(e));
        assertEquals(0xffffaa00, new ItemHighlightConfig(true,true,1,true,true,1,List.of(e)).slotColor(e));
        var invalid = new ItemHighlightConfig(true,true,99,true,true,-1,null).validated();
        assertEquals(4, invalid.droppedScale()); assertEquals(0, invalid.intensity()); assertEquals(ItemHighlightConfig.defaultEntries(), invalid.entries());
        var nonFinite = new ItemHighlightConfig(true,true,Double.NaN,true,true,Double.POSITIVE_INFINITY,List.of()).validated();
        assertEquals(1.5, nonFinite.droppedScale()); assertEquals(.3, nonFinite.intensity()); assertTrue(nonFinite.entries().isEmpty());
    }
    @Test void validationDeduplicatesWithoutDroppingUserChoices() {
        var e = entry("mace"); var changed = e.withColor(0x123456).withDropped(false);
        var c = ItemHighlightConfig.defaults().withEntries(List.of(e, changed)).validated();
        assertEquals(List.of(changed), c.entries());
        assertThrows(UnsupportedOperationException.class, () -> c.entries().clear());
    }
    @Test void legacyProfilesDefaultOnlyTheNewModule() {
        var gson = new Gson(); var json = gson.toJsonTree(ProfileSettings.defaults()).getAsJsonObject();
        json.remove("itemHighlight"); json.getAsJsonObject("pitch").addProperty("targetPitch", 12.5);
        var migrated = gson.fromJson(json, ProfileSettings.class).validated();
        assertEquals(ItemHighlightConfig.defaults(), migrated.itemHighlight()); assertEquals(12.5, migrated.pitch().targetPitch());
    }
    @Test void customColorsAndBothFlagsRoundTripThroughAllShareFormats() {
        var custom = new ItemHighlightConfig(false, false, 2.8, false, true, .72,
                List.of(entry("mace").withColor(0x123456).withDropped(false), entry("golden_apple").withInventory(false)));
        var settings = ProfileSettings.defaults().withItemHighlight(custom);
        var p = new SettingsProfile(UUID.randomUUID().toString(), "Loot", List.of(), settings);
        assertEquals(settings, ProfileClipboard.decode(ProfileClipboard.encode(p)).settings());
        assertEquals(settings, ProfileClipboard.decode(ProfileClipboard.encodeAscii(p)).settings());
        assertEquals(155, ProfileClipboard.schemaFieldId("playerOutlines")); assertEquals(156, ProfileClipboard.schemaFieldId("itemHighlight"));
    }
    @Test void everyModuleTogglePreservesOtherModulesAndLootChoices() throws Exception {
        var active = new AtomicReference<ProfileSettings>();
        var custom = ItemHighlightConfig.defaults().withEntries(List.of(entry("mace").withColor(0x123456).withInventory(false)));
        var outlines = new PlayerOutlineConfig(false, PlayerOutlineConfig.Mode.SHADER, 0xabcdef, .7);
        var initial = ProfileSettings.defaults().withItemHighlight(custom).withPlayerOutlines(outlines);
        var path = directory.resolve("profiles.json"); var manager = new ProfileManager(path, active::set); manager.load(initial);
        for (var module : ProfileManager.Module.values()) {
            manager.setModuleEnabled(module, false);
            assertEquals(custom.withEnabled(module != ProfileManager.Module.ITEM_HIGHLIGHT), active.get().itemHighlight());
            assertEquals(outlines, active.get().playerOutlines());
            manager.updateActive(initial);
        }
        manager.setModuleEnabled(ProfileManager.Module.ITEM_HIGHLIGHT, false);
        var reloaded = new ProfileManager(path, active::set); reloaded.load(ProfileSettings.defaults());
        assertEquals(custom.withEnabled(false), active.get().itemHighlight());
        assertEquals(ProfileManager.Module.ITEM_HIGHLIGHT, ProfileManager.Module.fromCommandName("item-highlight"));
    }
}
