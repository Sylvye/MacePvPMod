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
        var player=new PlayerOutlineWhitelist.Entry(id,"Teammate");list.add(player);
        var starter=list.lists().getFirst();
        var destination=list.create("Destination",0xff5555);Files.delete(path);Files.createDirectory(path);
        assertThrows(java.io.IOException.class,()->list.remove("Teammate"));assertTrue(list.contains(id));
        UUID other=UUID.randomUUID();assertThrows(java.io.IOException.class,()->list.assign(starter.id(),new PlayerOutlineWhitelist.Entry(other,"Other")));assertFalse(list.contains(other));
        assertThrows(java.io.IOException.class,()->list.assign(destination.id(),player));
        assertEquals(starter.id(),list.listFor(id).id());
        assertThrows(java.io.IOException.class,()->list.create("Enemies",0xff5555));
        assertEquals(2,list.lists().size());
    }
    @Test void oldWhitelistMigratesAndPlayersMoveBetweenPersistedLists() throws Exception {
        Path path=directory.resolve("whitelist.json");
        var player=new PlayerOutlineWhitelist.Entry(UUID.randomUUID(),"Opponent");
        Files.writeString(path,new Gson().toJson(List.of(player)));
        var lists=new PlayerOutlineWhitelist(path);lists.load(0x123456);
        assertEquals("Default",lists.listFor(player.uuid()).name());
        assertEquals(0x123456,lists.listFor(player.uuid()).color());
        var enemies=lists.create("Enemies",0xff5555);
        assertThrows(IllegalArgumentException.class,()->lists.create(" enemies ",0xff0000));
        assertTrue(lists.assign(enemies.id(),player));
        assertFalse(lists.assign(enemies.id(),player));
        assertTrue(lists.lists().getFirst().players().isEmpty());
        lists.rename(enemies.id(),"Rivals");lists.recolor(enemies.id(),0xff55ff);lists.observe(player.uuid(),"NewName");
        var reload=new PlayerOutlineWhitelist(path);reload.load();
        assertEquals(lists.lists(),reload.lists());
        assertEquals("Rivals",reload.listFor(player.uuid()).name());
        assertEquals(0xff55ff,reload.listFor(player.uuid()).color());
        assertEquals("NewName",reload.entries().getFirst().name());
        reload.delete(enemies.id());
        assertFalse(reload.contains(player.uuid()));
    }

    @Test void versionOneInheritsAColorOnceAndStarterListCanBeEditedAndDeleted() throws Exception {
        Path path=directory.resolve("old-lists.json");
        var lists=new PlayerOutlineWhitelist(path);
        UUID starter=lists.lists().getFirst().id(), custom=UUID.randomUUID(), member=UUID.randomUUID();
        Files.writeString(path, """
                {"version":1,"lists":[
                  {"id":"%s","name":"Default","players":[{"uuid":"%s","name":"Player"}]},
                  {"id":"%s","name":"Friends","color":0,"players":[]}
                ]}
                """.formatted(starter,member,custom));
        lists.load(0x123456);
        assertEquals(0x123456,lists.listFor(member).color());
        assertEquals(0,lists.list(custom).color());
        var reload=new PlayerOutlineWhitelist(path);
        reload.load(0xff0000);
        assertEquals(0x123456,reload.listFor(member).color());
        reload.recolor(starter,0xaa00ff);
        reload.rename(starter,"Team");
        assertEquals("Team",reload.listFor(member).name());
        assertEquals(0xaa00ff,reload.listFor(member).color());
        var replacement=reload.create("Default",0x55ffaa);
        reload.delete(custom);
        reload.delete(replacement.id());
        reload.delete(starter);
        var empty=new PlayerOutlineWhitelist(path);
        empty.load();
        assertTrue(empty.lists().isEmpty());
        assertFalse(empty.contains(member));
    }

    @Test void addCommandSupportsNamedDestinationsAndCompletion() throws Exception {
        var lists = new PlayerOutlineWhitelist(directory.resolve("command-lists.json"));
        var starter = lists.lists().getFirst();
        var player = new PlayerOutlineWhitelist.Entry(UUID.randomUUID(), "Opponent");
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>();
        dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("playeroutline")
                .then(PlayerOutlines.ListCommands.add(lists, java.util.stream.Stream::empty, (name, list) -> {
                    assertEquals(player.name(), name);
                    calls.incrementAndGet();
                    assertDoesNotThrow(() -> lists.assign(list, player));
                })));
        String add = "playeroutline add Opponent";
        dispatcher.execute(add, (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null);
        assertEquals(starter.id(), lists.listFor(player.uuid()).id());
        var arena = lists.create("Arena Rivals", 0xff5555);
        var completion = dispatcher.getCompletionSuggestions(dispatcher.parse(add + " arEna r", (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null)).get();
        assertEquals(List.of("Arena Rivals"), completion.getList().stream().map(suggestion -> suggestion.getText()).toList());
        dispatcher.execute(add + " arena rivals", (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null);
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                () -> dispatcher.execute(add, (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null));
        assertEquals(arena.id(), lists.listFor(player.uuid()).id());
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                () -> dispatcher.execute(add + " unknown", (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null));
        assertEquals(2, calls.get());
        dispatcher.execute(add + " Default", (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null);
        assertEquals(starter.id(), lists.listFor(player.uuid()).id());
        lists.delete(starter.id());
        lists.delete(arena.id());
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                () -> dispatcher.execute(add, (net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource)null));
        assertEquals(3, calls.get());
    }

    @Test void listCommandReadsOneListOrAllListsAndCompletesNames() throws Exception {
        var lists = new PlayerOutlineWhitelist(directory.resolve("read-lists.json"));
        var arena = lists.create("Arena Rivals", 0xff5555);
        lists.create("Practice Group", 0x55ff55);
        lists.assign(lists.lists().getFirst().id(),new PlayerOutlineWhitelist.Entry(UUID.randomUUID(), "Teammate"));
        lists.assign(arena.id(), new PlayerOutlineWhitelist.Entry(UUID.randomUUID(), "Opponent"));
        var output = new ArrayList<String>();
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>();
        dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("playeroutline")
                .then(PlayerOutlines.ListCommands.list(lists, output::add)));
        net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source = null;
        String list = "playeroutline list";
        dispatcher.execute(list, source);
        assertEquals(List.of("Default: Teammate", "Arena Rivals: Opponent", "Practice Group: (empty)"), output);
        output.clear();
        dispatcher.execute(list + " aRENA rivals", source);
        assertEquals(List.of("Arena Rivals: Opponent"), output);
        output.clear();
        dispatcher.execute(list + " Practice Group", source);
        assertEquals(List.of("Practice Group: (empty)"), output);
        output.clear();
        assertThrows(com.mojang.brigadier.exceptions.CommandSyntaxException.class,
                () -> dispatcher.execute(list + " Unknown List", source));
        assertTrue(output.isEmpty());
        var completion = dispatcher.getCompletionSuggestions(dispatcher.parse(list + " arena r", source)).get();
        assertEquals(List.of("Arena Rivals"), completion.getList().stream().map(suggestion -> suggestion.getText()).toList());
    }
    @Test void corruptWhitelistIsBackedUpAndInvalidIdentitiesRejected() throws Exception {
        Path path=directory.resolve("list.json");Files.writeString(path,"broken");var list=new PlayerOutlineWhitelist(path);list.load();
        try(var files=Files.list(directory)){assertTrue(files.anyMatch(p->p.getFileName().toString().startsWith("player-outlines-invalid-")));}
        assertThrows(IllegalArgumentException.class,()->list.add(new PlayerOutlineWhitelist.Entry(null,"Teammate")));
        assertThrows(IllegalArgumentException.class,()->list.add(new PlayerOutlineWhitelist.Entry(UUID.randomUUID(),"invalid name")));
    }
    @Test void savedVanillaGlowModeMigratesToDepthTestedOutlineWithoutChangingAppearance() {
        var gson=new Gson();
        var settings=gson.fromJson("{\"enabled\":true,\"mode\":\"VANILLA_GLOW\",\"color\":1193046,\"intensity\":0.75}",PlayerOutlineConfig.class);
        assertTrue(settings.outlineEnabled());assertFalse(settings.shaderEnabled());assertEquals(0x123456,settings.color());assertEquals(2,settings.outlineThickness());
        assertEquals(0,settings.glowIntensity());assertEquals(100,settings.colorIntensity());
        var shader=gson.fromJson("{\"mode\":\"SHADER\",\"outlineEnabled\":true,\"shaderEnabled\":false}",PlayerOutlineConfig.class);
        assertFalse(shader.outlineEnabled());assertTrue(shader.shaderEnabled());
        assertFalse(gson.toJson(shader).contains("\"mode\""));
        assertEquals(settings,gson.fromJson(gson.toJson(settings),PlayerOutlineConfig.class));
    }
    @Test void tintEndpointsPreserveAlphaAndOriginalEquipmentColor() {
        assertEquals(0x80123456,PlayerOutlineConfig.multiply(0x80123456,-1));
        assertEquals(0x8055ff55,PlayerOutlineConfig.multiply(0x80ffffff,0xff55ff55));
        assertEquals(0x80208020,PlayerOutlineConfig.multiply(0x80608060,0xff55ff55));
        assertEquals(1,new PlayerOutlineConfig(true,true,false,-1,-1,0,100).outlineThickness());
        assertEquals(4,new PlayerOutlineConfig(true,true,false,-1,9,0,100).outlineThickness());
    }
    @Test void shaderSwitchesMigrateAndIntensityScalesMultiplication() {
        var gson=new Gson();
        var old=gson.fromJson("{\"shaderGlow\":true,\"shaderColor\":false,\"glowIntensity\":0,\"colorIntensity\":100}",PlayerOutlineConfig.class);
        assertEquals(100,old.glowIntensity());assertEquals(0,old.colorIntensity());
        assertFalse(gson.toJson(old).contains("shaderGlow"));assertFalse(gson.toJson(old).contains("shaderColor"));
        assertEquals(0xffaaffaa,new PlayerOutlineConfig(true,false,true,0,2,50,50).tint(0x55ff55));
    }
    @Test void outlineWeightScalesWithProjectedHeightAndKeepsAVisibleMinimum() {
        var config=PlayerOutlineConfig.defaults();
        assertEquals(2,config.outlineRadius(12));
        assertEquals(5,config.outlineRadius(250));
        assertEquals(16,config.outlineRadius(2000));
    }
    @Test void profilesMigrateShareAndToggleWithoutTouchingGlobalWhitelist() throws Exception {
        var list=new PlayerOutlineWhitelist(directory.resolve("list.json"));var entry=new PlayerOutlineWhitelist.Entry(UUID.randomUUID(),"Teammate");list.add(entry);
        var gson=new Gson();var json=gson.toJsonTree(ProfileSettings.defaults()).getAsJsonObject();json.remove("playerOutlines");
        var old=gson.fromJson(json,ProfileSettings.class).validated();assertEquals(PlayerOutlineConfig.defaults(),old.playerOutlines());
        var custom=new PlayerOutlineConfig(false,true,true,0xabcdef,4,60,35);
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
