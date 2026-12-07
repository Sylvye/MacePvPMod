package dev.sylvyespvphud;

import com.google.gson.*;
import com.mojang.authlib.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PlayerOutlinesTest {
    @TempDir Path directory;
    @Test void uuidMembershipSurvivesRenameReloadAndCaseInsensitiveRemoval() throws Exception {
        Path path=directory.resolve("whitelist.json");var list=new PlayerOutlineWhitelist(path);UUID id=UUID.randomUUID();
        assertTrue(list.add(new PlayerOutlineWhitelist.Entry(id,"Teammate")));
        assertFalse(list.add(new PlayerOutlineWhitelist.Entry(id,"TEAMMATE")));
        list.observe(id,"Renamed");assertTrue(list.contains(id));assertEquals("Renamed",list.entries().getFirst().name());
        var reloaded=new PlayerOutlineWhitelist(path);reloaded.load();assertEquals(list.entries(),reloaded.entries());
        assertFalse(reloaded.remove("Teammate"));assertTrue(reloaded.remove("rEnAmEd"));assertFalse(reloaded.contains(id));
        reloaded.load();assertTrue(reloaded.entries().isEmpty());
    }
    @Test void failedSaveDoesNotChangeRuntimeMembership() throws Exception {
        Path path=directory.resolve("list.json");var list=new PlayerOutlineWhitelist(path);UUID id=UUID.randomUUID();
        list.add(new PlayerOutlineWhitelist.Entry(id,"Teammate"));Files.delete(path);Files.createDirectory(path);
        assertThrows(java.io.IOException.class,()->list.remove("Teammate"));assertTrue(list.contains(id));
        UUID other=UUID.randomUUID();assertThrows(java.io.IOException.class,()->list.add(new PlayerOutlineWhitelist.Entry(other,"Other")));assertFalse(list.contains(other));
    }
    @Test void corruptWhitelistIsBackedUpAndInvalidIdentitiesRejected() throws Exception {
        Path path=directory.resolve("list.json");Files.writeString(path,"broken");var list=new PlayerOutlineWhitelist(path);list.load();
        try(var files=Files.list(directory)){assertTrue(files.anyMatch(p->p.getFileName().toString().startsWith("player-outlines-invalid-")));}
        assertThrows(IllegalArgumentException.class,()->list.add(new PlayerOutlineWhitelist.Entry(null,"Teammate")));
        assertThrows(IllegalArgumentException.class,()->list.add(new PlayerOutlineWhitelist.Entry(UUID.randomUUID(),"invalid name")));
    }
    @Test void savedVanillaGlowModeMigratesToDepthTestedOutlineWithoutChangingAppearance() {
        var gson=new Gson();
        var settings=gson.fromJson("{\"enabled\":true,\"mode\":\"VANILLA_GLOW\",\"color\":1193046,\"intensity\":0.75}",PlayerOutlineConfig.class).validated();
        assertEquals("Outline",settings.mode().label());assertEquals(0x123456,settings.color());assertEquals(.75,settings.intensity());
        assertEquals(PlayerOutlineConfig.Mode.SHADER,settings.mode().next());
        assertEquals(settings,gson.fromJson(gson.toJson(settings),PlayerOutlineConfig.class).validated());
    }
    @Test void tintEndpointsPreserveAlphaAndOriginalEquipmentColor() {
        var neutral=new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.SHADER,0x55ff55,0);
        var full=new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.SHADER,0x55ff55,1);
        assertEquals(-1,neutral.tint());assertEquals(0xff55ff55,full.tint());
        assertEquals(0x80123456,PlayerOutlineConfig.multiply(0x80123456,neutral.tint()));
        assertEquals(0x8055ff55,PlayerOutlineConfig.multiply(0x80ffffff,full.tint()));
        assertEquals(.5,new PlayerOutlineConfig(true,null,-1,Double.NaN).validated().intensity());
    }
    @Test void profilesMigrateShareAndToggleWithoutTouchingGlobalWhitelist() throws Exception {
        var list=new PlayerOutlineWhitelist(directory.resolve("list.json"));var entry=new PlayerOutlineWhitelist.Entry(UUID.randomUUID(),"Teammate");list.add(entry);
        var gson=new Gson();var json=gson.toJsonTree(ProfileSettings.defaults()).getAsJsonObject();json.remove("playerOutlines");
        var old=gson.fromJson(json,ProfileSettings.class).validated();assertEquals(PlayerOutlineConfig.defaults(),old.playerOutlines());
        var custom=new PlayerOutlineConfig(false,PlayerOutlineConfig.Mode.SHADER,0xabcdef,.75);
        var manager=new ProfileManager(directory.resolve("profiles.json"),ignored->{});manager.load(old.withPlayerOutlines(custom));
        manager.setModuleEnabled(ProfileManager.Module.DAMAGE,false);assertEquals(custom,manager.active().settings().playerOutlines());
        manager.setModuleEnabled(ProfileManager.Module.PLAYER_OUTLINES,true);assertEquals(custom.withEnabled(true),manager.active().settings().playerOutlines());
        String shared=ProfileClipboard.encode(manager.active());assertEquals(manager.active().settings(),ProfileClipboard.decode(shared).settings());
        var other=manager.create("Other",false);manager.switchManual(other.name());manager.switchManual("Default");
        assertEquals(List.of(entry),list.entries());assertFalse(shared.contains(entry.uuid().toString()));
        var reload=new ProfileManager(directory.resolve("profiles.json"),ignored->{});reload.load(ProfileSettings.defaults());assertEquals(manager.active().settings(),reload.active().settings());
    }
    @Test void pendingLookupCommitsGloballyAfterProfileSwitch() throws Exception {
        var list=new PlayerOutlineWhitelist(directory.resolve("list.json"));
        var manager=new ProfileManager(directory.resolve("profiles.json"),ignored->{});manager.load(ProfileSettings.defaults());
        var callback=new java.util.concurrent.atomic.AtomicReference<ProfileLookupCallback>();
        var lookup=PlayerOutlineLookup.resolve("Teammate",repository(callback::set),Runnable::run);
        assertFalse(lookup.isDone());var next=manager.create("Other",false);manager.switchManual(next.name());
        UUID id=UUID.randomUUID();callback.get().onProfileLookupSucceeded("Teammate",id);
        list.add(lookup.get());manager.switchManual("Default");assertTrue(list.contains(id));
        assertEquals(PlayerOutlineConfig.defaults(),manager.active().settings().playerOutlines());
    }

    private GameProfileRepository repository(java.util.function.Consumer<ProfileLookupCallback> action) {
        return new GameProfileRepository() {
            public void findProfilesByNames(String[] names,ProfileLookupCallback callback) { action.accept(callback); }
            public Optional<com.mojang.authlib.yggdrasil.response.NameAndId> findProfileByName(String name) { throw new AssertionError(); }
        };
    }
    @Test void accountLookupWorksWithoutWorldAndPropagatesErrorsWithoutAdding() throws Exception {
        UUID id=UUID.randomUUID();var list=new PlayerOutlineWhitelist(directory.resolve("list.json"));
        var found=PlayerOutlineLookup.resolve("teammate",repository(cb->cb.onProfileLookupSucceeded("Teammate",id)),Runnable::run).get();
        assertEquals(new PlayerOutlineWhitelist.Entry(id,"Teammate"),found);assertTrue(list.entries().isEmpty());
        var failure=new java.io.IOException("Unavailable");
        assertThrows(CompletionException.class,()->PlayerOutlineLookup.resolve("Teammate",repository(cb->cb.onProfileLookupFailed("Teammate",failure)),Runnable::run).join());
        assertTrue(PlayerOutlineLookup.failureMessage("Teammate",failure).contains("Could not look up"));
        assertThrows(CompletionException.class,()->PlayerOutlineLookup.resolve("bad name",repository(cb->{throw new AssertionError("Must not query");}),Runnable::run).join());
        assertThrows(CompletionException.class,()->PlayerOutlineLookup.resolve("Teammate",repository(cb->cb.onProfileLookupSucceeded("invalid name",id)),Runnable::run).join());
        var missing=new com.mojang.authlib.yggdrasil.ProfileNotFoundException("Missing");
        assertThrows(CompletionException.class,()->PlayerOutlineLookup.resolve("Unknown",repository(cb->cb.onProfileLookupFailed("Unknown",missing)),Runnable::run).join());
        assertTrue(PlayerOutlineLookup.failureMessage("Unknown",missing).contains("No Java account exists"));
        assertTrue(list.entries().isEmpty());
    }
}
