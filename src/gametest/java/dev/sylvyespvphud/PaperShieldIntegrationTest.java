package dev.sylvyespvphud;

import java.nio.file.*;
import java.net.ServerSocket;
import java.net.InetAddress;
import java.util.*;
import com.google.gson.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import static dev.sylvyespvphud.ShieldDamageSmokeTest.*;

/** External, checksum-pinned Paper. No fixture data enters production code. */
public final class PaperShieldIntegrationTest implements FabricClientGameTest {
    private static final UUID NPC=UUID.nameUUIDFromBytes("PaperShieldFixture".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    private Path root,work;
    private String boundProfile;
    private final JsonArray evidence=new JsonArray();
    private RemotePlayer target(Minecraft mc){return (RemotePlayer)mc.level.getPlayerByUUID(NPC);}
    private JsonObject truth(){try{return JsonParser.parseString(Files.readString(work.resolve("fixture-truth.json"))).getAsJsonObject();}catch(Exception e){return new JsonObject();}}
    private void phase(ClientGameTestContext context,String value) throws Exception {
        context.runOnClient(mc->ShieldPacketFaults.reset());
        Files.writeString(work.resolve("fixture-command.txt"),value);
        context.waitFor(mc->truth().has("phase")&&truth().get("phase").getAsString().equals(value),1200);
        context.waitTicks(value.startsWith("smash")?2:8);
    }
    private void attack(ClientGameTestContext context,boolean smash) {
        context.runOnClient(mc->{
            if(smash)mc.player.fallDistance=3;
            mc.gameMode.attack(mc.player,target(mc));
            check(ShieldDamageHud.hitVisible(),"Paper eligible attack must be visible in sending frame: "+ShieldDebug.status());
            check(ShieldDamageHud.TRACKER.total(NPC)>=0,"Tracker contribution missing");
        });
    }
    private void capture(ClientGameTestContext context,String label) throws Exception {
        context.waitTick();Path screenshot=context.takeScreenshot(label);
        Path saved=root.resolve("build/verification/shield/"+label+".png");Files.createDirectories(saved.getParent());Files.copy(screenshot,saved,StandardCopyOption.REPLACE_EXISTING);screenshot=saved;
        var row=truth();row.addProperty("case",label);row.addProperty("screenshot",screenshot.toAbsolutePath().toString());
        context.runOnClient(mc->{
            check(ShieldDebug.status().contains("render=hit=true, tracker=true"),"Both actual rendered outputs required: "+ShieldDebug.status());
            row.addProperty("hud",DamageHud.visibleHit());row.addProperty("total",ShieldDamageHud.TRACKER.total(NPC));row.addProperty("diagnostic",ShieldDebug.status());
        });evidence.add(row);
    }
    private Process start(ClientGameTestContext context,boolean obfuscation,boolean suppression) throws Exception {
        String name=(obfuscation?"obfuscated":"visible")+"-"+(suppression?"suppressed":"default");
        work=root.resolve("build/run/paper-shield/"+name);Files.createDirectories(work.resolve("plugins"));Files.createDirectories(work.resolve("config"));
        var prepared=root.resolve("build/paper-fixture");
        for(String link:List.of("libraries","versions","cache"))if(!Files.exists(work.resolve(link)))Files.createSymbolicLink(work.resolve(link),prepared.resolve(link));
        Files.copy(prepared.resolve("shield-fixture.jar"),work.resolve("plugins/shield-fixture.jar"),StandardCopyOption.REPLACE_EXISTING);
        int port;try(var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=socket.getLocalPort();}
        Files.deleteIfExists(work.resolve("fixture-truth.json"));Files.deleteIfExists(work.resolve("fixture-command.txt"));
        Files.writeString(work.resolve("server.properties"),"server-ip=127.0.0.1\nserver-port="+port+"\nonline-mode=false\nenforce-secure-profile=false\nview-distance=3\nsimulation-distance=3\nspawn-protection=0\nallow-flight=true\nlevel-type=minecraft:flat\ngenerate-structures=false\nmax-players=5\n");
        Files.writeString(work.resolve("config/paper-global.yml"),"_version: 31\nanticheat:\n  obfuscation:\n    items:\n      enable-item-obfuscation: "+obfuscation+"\nunsupported-settings:\n  skip-vanilla-damage-tick-when-shield-blocked: "+suppression+"\nspark:\n  enabled: false\n");
        var process=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin/java").toString(),"-Xms256M","-Xmx768M","-Dcom.mojang.eula.agree=true","-jar",prepared.resolve("paper-26.2-135.jar").toString(),"--nogui")
                .directory(work.toFile()).redirectErrorStream(true).redirectOutput(work.resolve("console.log").toFile()).start();
        try {
            context.waitFor(mc->{try{return Files.readString(work.resolve("console.log")).contains("Done (")||!process.isAlive();}catch(Exception e){return false;}},2400);
            check(process.isAlive(),"Paper failed to start; inspect "+work.resolve("console.log"));
            String address="127.0.0.1:"+port;
            context.runOnClient(mc->{
                var settings=JSON.toJsonTree(ProfileSettings.current()).getAsJsonObject();var damage=settings.getAsJsonObject("damage");
                damage.addProperty("shieldTrackerEnabled",true);damage.addProperty("hitShieldEnabled",true);
                SylvyesPvPHud.PROFILES.updateActive(JSON.fromJson(settings,ProfileSettings.class));
                if(obfuscation&&suppression) {
                    var profile=SylvyesPvPHud.PROFILES.create("Paper shield bound",true);boundProfile=profile.id();SylvyesPvPHud.PROFILES.assignServer(boundProfile,address);
                }
            });
            context.runOnClient(mc->ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(address),new ServerData("Paper shield fixture",address,ServerData.Type.OTHER),false,null));
            context.waitFor(mc->mc.level!=null&&mc.player!=null&&target(mc)!=null&&target(mc).getOffhandItem().is(net.minecraft.world.item.Items.SHIELD),1200);
            context.waitFor(mc->mc.gui.screen()==null,1200);
            context.runOnClient(mc->{
                var c=SylvyesPvPHud.DAMAGE_CONFIG.current();check(c.shieldTrackerEnabled()&&c.hitShieldEnabled(),"Joining must preserve baseline/server-bound shield settings");
                if(obfuscation&&suppression)check(SylvyesPvPHud.PROFILES.active().id().equals(boundProfile),"Server-bound profile must actually activate");
                CombatTestClock.charge(mc);mc.gameMode.attack(mc.player,target(mc));check(ShieldDamageHud.hitVisible(),"First eligible attack after join predicts immediately");
            });
            capture(context,"paper-"+name+"-first-attack");
            check(truth().get("obfuscation").getAsBoolean()==obfuscation&&truth().get("suppression").getAsBoolean()==suppression,"Fixture must verify actual Paper configuration");
            return process;
        }catch(Throwable e){process.destroyForcibly();throw e;}
    }
    @Override public void runTest(ClientGameTestContext context) {
        root=Path.of(System.getenv("SHIELD_PROJECT_ROOT"));
        var original=context.computeOnClient(mc->ProfileSettings.current());
        try {
            for(boolean obfuscation:new boolean[]{false,true})for(boolean suppression:new boolean[]{false,true}) {
                var process=start(context,obfuscation,suppression);
                try {
                    String config=(obfuscation?"obfuscated":"visible")+"-"+(suppression?"suppressed":"default");
                    for(boolean calculated:new boolean[]{true,false}) {
                        phase(context,"stream-"+calculated);
                        context.runOnClient(mc->{configure(mc,calculated,true);mc.player.setYRot(0);mc.player.setXRot(0);});
                        for(int i=0;i<18;i++){attack(context,false);context.waitTicks(3+i%3);}
                        context.waitTicks(10);
                        var actual=truth();check(actual.get("blocks").getAsInt()>5,"Fixture must record actual repeated shield blocks");
                        near(20,actual.get("health").getAsDouble(),"Full blocks must preserve server health");
                        context.runOnClient(mc->{
                            near(0,CumulativeDamageTracker.total(NPC),"Full blocks must not add health damage");
                            if(!calculated&&!obfuscation)near(actual.get("wear").getAsDouble(),ShieldDamageHud.TRACKER.total(NPC),"Reported aggregate must equal Paper ground truth");
                        });
                        // Last attack keeps the one-second hit HUD live for the captured frame.
                        attack(context,false);capture(context,"paper-"+config+"-"+(calculated?"calculated":"reported"));
                        phase(context,"missing-"+calculated);
                        context.runOnClient(mc->{
                            configure(mc,calculated,true);ShieldPacketFaults.target=target(mc).getId();ShieldPacketFaults.drop=true;ShieldPacketFaults.hideUse=true;
                            target(mc).stopUsingItem();var shield=target(mc).getOffhandItem();shield.remove(DataComponents.BLOCKS_ATTACKS);shield.remove(DataComponents.MAX_DAMAGE);shield.remove(DataComponents.DAMAGE);
                        });
                        for(int i=0;i<30;i++){attack(context,false);context.waitTicks(3+i%3);}
                        check(truth().get("blocks").getAsInt()>10,"No-feedback stream must really hit Paper shield");
                        context.runOnClient(mc->check(DamageHud.visibleHit().contains("~"),"No evidence must leave explicit estimate"));
                        attack(context,false);capture(context,"paper-"+config+"-no-signals-"+calculated);
                    }
                    if(!obfuscation)for(int delay:new int[]{100,300,800}) {
                        phase(context,"delay-"+delay);context.runOnClient(mc->{configure(mc,false,true);ShieldPacketFaults.target=target(mc).getId();ShieldPacketFaults.delay=delay;ShieldPacketFaults.duplicates=true;ShieldPacketFaults.reorder=true;});
                        for(int i=0;i<12;i++){attack(context,false);context.waitTicks(3+i%3);}
                        context.waitTicks(delay/50+10);var actual=truth();
                        context.runOnClient(mc->near(actual.get("wear").getAsDouble(),ShieldDamageHud.TRACKER.total(NPC),"Delayed/duplicate/reordered Paper wear: "+delay));
                        var row=actual;row.addProperty("case","paper-"+config+"-delay-"+delay);evidence.add(row);
                    }
                    phase(context,"rear");context.runOnClient(mc->{configure(mc,true,true);mc.gameMode.attack(mc.player,target(mc));check(!ShieldDamageHud.hitVisible(),"Clear Paper rear attack must not predict shield");});
                    context.waitTicks(12);check(truth().get("healthHits").getAsInt()>0,"Rear attack must hit actual server health");
                    context.runOnClient(mc->near(0,ShieldDamageHud.TRACKER.total(NPC),"Rear contact has no shield damage"));
                    phase(context,"idle");context.runOnClient(mc->configure(mc,true,true));attack(context,false);context.waitTicks(12);
                    check(truth().get("healthHits").getAsInt()>0,"Carried idle shield fixture must really take health damage");
                    context.runOnClient(mc->{near(0,ShieldDamageHud.TRACKER.total(NPC),"Owned health packet retracts frontal prediction");check(!ShieldDamageHud.hitVisible(),"Health correction shows health HUD");});
                    phase(context,"movement");context.runOnClient(mc->configure(mc,true,true));
                    for(int i=0;i<12;i++){attack(context,false);context.waitTicks(4);}
                    capture(context,"paper-"+config+"-movement");
                    phase(context,"zero");context.runOnClient(mc->configure(mc,true,true));attack(context,false);
                    if(!obfuscation)context.runOnClient(mc->near(0,DamageHud.visibleHitAmount(),"Visible zero-cost block stays on screen"));
                    capture(context,"paper-"+config+"-zero");
                    if(!obfuscation) {
                        phase(context,"partial");context.runOnClient(mc->configure(mc,true,true));attack(context,false);context.waitTicks(14);
                        check(truth().get("healthHits").getAsInt()>0&&truth().get("wear").getAsInt()>0,"Real Paper partial block must affect both channels");
                        context.runOnClient(mc->check(CumulativeDamageTracker.total(NPC)>0&&ShieldDamageHud.TRACKER.total(NPC)>0,"Partial block reports both channels"));
                    }
                    phase(context,"break");context.runOnClient(mc->configure(mc,false,true));attack(context,false);context.waitTicks(10);
                    context.runOnClient(mc->{near(0,ShieldDamageHud.TRACKER.total(NPC),"Actual break closes shield generation");check(ShieldDamageHud.TRACKER.amount()>0,"Break preserves visible final result");});
                    phase(context,"replacement");context.runOnClient(mc->CombatTestClock.charge(mc));attack(context,false);context.waitTicks(10);
                    context.runOnClient(mc->check(ShieldDamageHud.TRACKER.total(NPC)>0,"Replacement starts new contribution without a tracking reset"));
                    phase(context,"smash");context.runOnClient(mc->configure(mc,true,true));
                    context.waitFor(mc->mc.player.fallDistance>1.5&&!mc.player.onGround(),200);
                    attack(context,false);context.waitTicks(6);check(truth().get("wear").getAsInt()>7,"Real falling mace smash must exceed a grounded hit");
                    capture(context,"paper-"+config+"-smash");
                }finally{
                    context.runOnClient(mc->{ShieldPacketFaults.reset();mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Paper fixture complete"));});
                    process.getOutputStream().write("stop\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));process.getOutputStream().flush();
                    context.waitFor(mc->!process.isAlive(),800);if(process.isAlive())process.destroyForcibly();context.setScreen(TitleScreen::new);
                }
            }
        }catch(Exception e){throw new RuntimeException(e);}
        finally {
            try{Files.writeString(root.resolve("build/paper-fixture/evidence.json"),JSON.toJson(evidence));}catch(Exception e){throw new RuntimeException(e);}
            context.runOnClient(mc->{ShieldPacketFaults.reset();CombatTestClock.reset(mc);try{SylvyesPvPHud.PROFILES.updateActive(original);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});
        }
    }
}
