package dev.sylvyespvphud;

import java.nio.file.*;
import java.net.*;
import java.lang.management.ManagementFactory;
import java.util.*;
import com.google.gson.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import static dev.sylvyespvphud.ShieldDamageSmokeTest.*;

/** Two connected vanilla-protocol clients on the checksum-pinned external Paper server. */
public final class PaperShieldIntegrationTest implements FabricClientGameTest {
    private static final UUID DEFENDER=UUID.nameUUIDFromBytes("OfflinePlayer:ShieldDefender".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    private Path root,work;private Process defender;private String boundProfile;
    private final JsonArray evidence=new JsonArray();
    private RemotePlayer target(Minecraft mc){return (RemotePlayer)mc.level.getPlayerByUUID(DEFENDER);}
    private JsonObject truth(){try{return JsonParser.parseString(Files.readString(work.resolve("fixture-truth.json"))).getAsJsonObject();}catch(Exception e){return new JsonObject();}}
    private void phase(ClientGameTestContext context,String value)throws Exception{
        context.runOnClient(mc->ShieldPacketFaults.reset());Files.writeString(work.resolve("fixture-command.txt"),value);
        context.waitFor(mc->truth().has("phase")&&truth().get("phase").getAsString().equals(value),1200);
        Files.writeString(work.resolve("defender-command.txt"),value);
        context.waitFor(mc->{try{return Files.readString(work.resolve("defender-ack.txt")).equals(value);}catch(Exception e){return false;}},1200);
        context.waitTicks(value.startsWith("smash")?2:8);
        if(!value.startsWith("idle")&&!value.startsWith("cancel")&&!value.startsWith("invulnerable")&&!value.startsWith("range")&&!value.startsWith("smash"))
            context.waitFor(mc->truth().has("raised")&&truth().get("raised").getAsBoolean(),200);
    }
    private void attack(ClientGameTestContext context){context.runOnClient(mc->mc.gameMode.attack(mc.player,target(mc)));}
    private void capture(ClientGameTestContext context,String label)throws Exception{
        context.waitTick();Path source=context.takeScreenshot(label);Path saved=root.resolve("build/verification/registration/"+label+".png");
        Files.createDirectories(saved.getParent());Files.copy(source,saved,StandardCopyOption.REPLACE_EXISTING);
        var row=truth();row.addProperty("case",label);row.addProperty("screenshot",saved.toString());
        context.runOnClient(mc->{row.addProperty("hud",DamageHud.visibleHit());row.addProperty("shieldTotal",ShieldDamageHud.TRACKER.total(DEFENDER));row.addProperty("healthTotal",CumulativeDamageTracker.total(DEFENDER));row.addProperty("diagnostic",ShieldDebug.status());});evidence.add(row);
    }
    private Process start(ClientGameTestContext context,boolean obfuscation,boolean suppression)throws Exception{
        String name=(obfuscation?"obfuscated":"visible")+"-"+(suppression?"suppressed":"default");work=root.resolve("build/run/paper-registration/"+name);
        Files.createDirectories(work.resolve("plugins"));Files.createDirectories(work.resolve("config"));var prepared=root.resolve("build/paper-fixture");
        for(String link:List.of("libraries","versions","cache"))if(!Files.exists(work.resolve(link)))Files.createSymbolicLink(work.resolve(link),prepared.resolve(link));
        Files.copy(prepared.resolve("shield-fixture.jar"),work.resolve("plugins/shield-fixture.jar"),StandardCopyOption.REPLACE_EXISTING);
        for(String f:List.of("fixture-truth.json","fixture-command.txt","defender-ready.txt","defender-command.txt","defender-ack.txt","defender-stop.txt"))Files.deleteIfExists(work.resolve(f));
        int port;try(var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=socket.getLocalPort();}
        Path playerData=work.resolve("world/playerdata");if(Files.isDirectory(playerData))try(var files=Files.list(playerData)){for(var file:files.toList())Files.delete(file);}
        Files.writeString(work.resolve("address.txt"),"127.0.0.1:"+port);
        Files.writeString(work.resolve("server.properties"),"server-ip=127.0.0.1\nserver-port="+port+"\nonline-mode=false\nenforce-secure-profile=false\nview-distance=3\nsimulation-distance=3\nspawn-protection=0\nallow-flight=true\nlevel-type=minecraft:flat\ngenerator-settings={\"biome\":\"minecraft:plains\",\"layers\":[{\"block\":\"minecraft:bedrock\",\"height\":1},{\"block\":\"minecraft:dirt\",\"height\":2},{\"block\":\"minecraft:grass_block\",\"height\":1}]}\ngenerate-structures=false\nmax-players=5\n");
        Files.writeString(work.resolve("config/paper-global.yml"),"_version: 31\nanticheat:\n  obfuscation:\n    items:\n      enable-item-obfuscation: "+obfuscation+"\nunsupported-settings:\n  skip-vanilla-damage-tick-when-shield-blocked: "+suppression+"\nspark:\n  enabled: false\n");
        var server=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin/java").toString(),"-Xms256M","-Xmx768M","-Dcom.mojang.eula.agree=true","-jar",prepared.resolve("paper-26.2-135.jar").toString(),"--nogui")
                .directory(work.toFile()).redirectErrorStream(true).redirectOutput(work.resolve("console.log").toFile()).start();
        try{
            context.waitFor(mc->{try{return Files.readString(work.resolve("console.log")).contains("Done (")||!server.isAlive();}catch(Exception e){return false;}},2400);
            check(server.isAlive(),"Paper startup failed: "+work.resolve("console.log"));String address="127.0.0.1:"+port;
            context.runOnClient(mc->{
                var settings=JSON.toJsonTree(ProfileSettings.current()).getAsJsonObject();var d=settings.getAsJsonObject("damage");d.addProperty("shieldTrackerEnabled",true);d.addProperty("hitShieldEnabled",true);
                SylvyesPvPHud.PROFILES.updateActive(JSON.fromJson(settings,ProfileSettings.class));
                if(obfuscation&&suppression){var profile=SylvyesPvPHud.PROFILES.create("Registration server profile",true);boundProfile=profile.id();SylvyesPvPHud.PROFILES.assignServer(boundProfile,address);}
                ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(address),new ServerData("Isolated Paper registration",address,ServerData.Type.OTHER),false,null);
            });
            context.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.gui.screen()==null,1200);
            var args=new ArrayList<String>();args.add(Path.of(System.getProperty("java.home"),"bin/java").toString());
            args.addAll(ManagementFactory.getRuntimeMXBean().getInputArguments());
            if(System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("mac")&&!args.contains("-XstartOnFirstThread"))args.add("-XstartOnFirstThread");
            args.add("-Xmx1G");args.add("-Dshield.fixture.defender="+work);
            args.add("-cp");args.add(System.getProperty("java.class.path"));args.add("net.fabricmc.devlaunchinjector.Main");
            args.addAll(List.of("--username","ShieldDefender","--uuid",DEFENDER.toString(),"--gameDir",work.resolve("defender-client").toString()));
            Files.createDirectories(work.resolve("defender-client"));
            defender=new ProcessBuilder(args).directory(work.resolve("defender-client").toFile()).redirectErrorStream(true).redirectOutput(work.resolve("defender.log").toFile()).start();
            context.waitFor(mc->Files.exists(work.resolve("defender-ready.txt"))||!defender.isAlive(),2400);check(defender.isAlive(),"Defender client startup failed: "+work.resolve("defender.log"));
            context.waitFor(mc->target(mc)!=null&&!target(mc).getOffhandItem().isEmpty()&&truth().has("connectedClients"),1200);
            context.waitTicks(65);check(truth().get("connectedClients").getAsInt()==2,"Fixture must use two real client connections");
            check(truth().get("obfuscation").getAsBoolean()==obfuscation&&truth().get("suppression").getAsBoolean()==suppression,"Actual Paper settings mismatch");
            context.runOnClient(mc->{var c=SylvyesPvPHud.DAMAGE_CONFIG.current();check(c.shieldTrackerEnabled()&&c.hitShieldEnabled(),"Profile enabled shield settings must survive joining");if(obfuscation&&suppression)check(SylvyesPvPHud.PROFILES.active().id().equals(boundProfile),"Server-bound profile did not activate");});
            return server;
        }catch(Throwable e){if(defender!=null)defender.destroyForcibly();server.destroyForcibly();throw e;}
    }
    private void stop(ClientGameTestContext context,Process server)throws Exception{
        Files.writeString(work.resolve("defender-stop.txt"),"stop");
        context.runOnClient(mc->{ShieldPacketFaults.reset();mc.options.keyUse.setDown(false);mc.options.keyUp.setDown(false);mc.options.keySprint.setDown(false);mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Paper check complete"));});
        if(defender!=null){context.waitFor(mc->!defender.isAlive(),800);if(defender.isAlive())defender.destroyForcibly();}
        server.getOutputStream().write("stop\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));server.getOutputStream().flush();
        context.waitFor(mc->!server.isAlive(),800);if(server.isAlive())server.destroyForcibly();context.setScreen(TitleScreen::new);
    }
    @Override public void runTest(ClientGameTestContext context){
        if(System.getProperty("shield.fixture.defender")!=null){try{PaperDefenderClient.run(context);}catch(Exception e){throw new RuntimeException(e);}return;}
        root=Path.of(System.getenv("SHIELD_PROJECT_ROOT"));var original=context.computeOnClient(mc->ProfileSettings.current());
        try{
            int configs=0;
            for(boolean obfuscation:new boolean[]{false,true})for(boolean suppression:new boolean[]{false,true}){
                if(System.getenv("SHIELD_PAPER_FIRST_ONLY")!=null&&configs++>0)continue;
                var server=start(context,obfuscation,suppression);
                try{
                    String config=(obfuscation?"obfuscated":"visible")+"-"+(suppression?"suppressed":"default");
                    if(System.getenv("SHIELD_PAPER_SPEARS_ONLY")!=null){
                        phase(context,"spearjab");context.waitFor(mc->mc.player.getMainHandItem().is(net.minecraft.world.item.Items.IRON_SPEAR),200);
                        context.runOnClient(mc->{var held=mc.player.getMainHandItem().copy();configure(mc,true,true);mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,held);mc.player.setYRot(0);mc.player.setYHeadRot(0);mc.player.setXRot(0);mc.gameMode.piercingAttack(held.get(DataComponents.PIERCING_WEAPON));});
                        context.waitFor(mc->truth().get("blocks").getAsInt()>0,200);context.waitTicks(8);context.runOnClient(mc->{check(ShieldDamageHud.hitVisible(),"Actual transmitted spear jab did not register block evidence");near(0,CumulativeDamageTracker.total(DEFENDER),"Blocked spear jab became health damage");});capture(context,"paper-"+config+"-spear-jab");
                        phase(context,"spearcharge");context.waitFor(mc->mc.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)>.15,200);
                        context.runOnClient(mc->{var held=mc.player.getMainHandItem().copy();configure(mc,true,true);mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,held);mc.player.setYRot(0);mc.player.setYHeadRot(0);mc.player.setXRot(0);mc.options.keyUse.setDown(true);mc.options.keyUp.setDown(true);mc.options.keySprint.setDown(true);mc.player.setSprinting(true);mc.gameMode.useItem(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND);});
                        context.waitFor(mc->truth().get("blocks").getAsInt()>0,400);
                        context.runOnClient(mc->{mc.options.keyUp.setDown(false);mc.options.keySprint.setDown(false);mc.options.keyUse.setDown(false);mc.gameMode.releaseUsingItem(mc.player);});context.waitTicks(8);
                        context.runOnClient(mc->{check(ShieldDamageHud.hitVisible(),"Ordinary high-speed spear charge did not register block evidence");near(0,CumulativeDamageTracker.total(DEFENDER),"Blocked charge became health damage");});capture(context,"paper-"+config+"-spear-charge");continue;
                    }
                    // The actual regression: a connected opponent carries an unused offhand shield.
                    phase(context,"idle-first");context.runOnClient(mc->{DamageHud.clearPending();DamageHud.clearHealthDisplay();DamageHud.resetTracker();CombatTestClock.charge(mc);});attack(context);
                    context.waitFor(mc->truth().get("healthHits").getAsInt()>0,100);
                    context.waitFor(mc->CumulativeDamageTracker.total(DEFENDER)>0,100);context.runOnClient(mc->{check(!ShieldDamageHud.hitVisible(),"Idle offhand shield falsely registered a block");near(0,ShieldDamageHud.TRACKER.total(DEFENDER),"Idle shield changed shield total");});
                    capture(context,"paper-"+config+"-idle-first-landed");
                    for(String rejected:List.of("cancel","invulnerable","range")){
                        phase(context,rejected);context.runOnClient(mc->configure(mc,true,true));attack(context);context.waitTicks(14);
                        context.runOnClient(mc->{check(DamageHud.visibleHit().isEmpty(),"Rejected Paper attack fabricated feedback: "+rejected);near(0,ShieldDamageHud.TRACKER.total(DEFENDER),"Rejected attack fabricated shield damage");near(0,CumulativeDamageTracker.total(DEFENDER),"Rejected attack fabricated health damage");});
                        capture(context,"paper-"+config+"-"+rejected);
                    }
                    for(boolean calculated:new boolean[]{true,false}){
                        phase(context,"stream-"+calculated);context.runOnClient(mc->configure(mc,calculated,true));
                        for(int i=0;i<18;i++){attack(context);context.waitTicks(3+i%3);}
                        context.waitTicks(8);var actual=truth();check(actual.get("blocks").getAsInt()>5,"Real shield-use packets must cause actual blocks");near(20,actual.get("health").getAsDouble(),"Full blocks changed real player health");
                        context.runOnClient(mc->{near(0,CumulativeDamageTracker.total(DEFENDER),"Full Paper blocks created health damage");if(!calculated&&!obfuscation)near(actual.get("wear").getAsDouble(),ShieldDamageHud.TRACKER.total(DEFENDER),"Reported aggregate differs from server ground truth");if(!obfuscation||!suppression)check(ShieldDamageHud.hitVisible(),"Positive block feedback missing");});
                        capture(context,"paper-"+config+"-stream-"+calculated);
                        phase(context,"missing-"+calculated);context.runOnClient(mc->{
                            configure(mc,calculated,true);ShieldPacketFaults.target=target(mc).getId();ShieldPacketFaults.drop=true;ShieldPacketFaults.hideUse=true;
                            target(mc).stopUsingItem();target(mc).getOffhandItem().remove(DataComponents.BLOCKS_ATTACKS);target(mc).getOffhandItem().remove(DataComponents.MAX_DAMAGE);target(mc).getOffhandItem().remove(DataComponents.DAMAGE);
                        });
                        for(int i=0;i<28;i++){attack(context);context.waitTicks(4);context.runOnClient(mc->{check(DamageHud.visibleHit().isEmpty(),"Absent evidence fabricated an outcome");near(0,ShieldDamageHud.TRACKER.total(DEFENDER),"Absent evidence fabricated shield total");});}
                        check(truth().get("blocks").getAsInt()>10,"Quiet case must still contain genuine server blocks");capture(context,"paper-"+config+"-missing-normal-"+calculated);
                        context.runOnClient(mc->{ShieldDebug.developer(true);CombatTestClock.charge(mc);mc.gameMode.attack(mc.player,target(mc));});context.waitTick();
                        context.runOnClient(mc->check(ShieldDebug.feedback().contains("Unconfirmed"),"Developer mode must explain unavailable evidence"));capture(context,"paper-"+config+"-missing-developer-"+calculated);context.runOnClient(mc->ShieldDebug.developer(false));
                    }
                    if(!obfuscation)for(int delay:new int[]{100,300,800}){
                        phase(context,"delay-"+delay);context.runOnClient(mc->{configure(mc,false,true);ShieldPacketFaults.target=target(mc).getId();ShieldPacketFaults.delay=delay;ShieldPacketFaults.duplicates=true;ShieldPacketFaults.reorder=true;});
                        for(int i=0;i<12;i++){attack(context);context.waitTicks(4);}context.waitTicks(delay/50+10);var actual=truth();
                        context.runOnClient(mc->near(actual.get("wear").getAsDouble(),ShieldDamageHud.TRACKER.total(DEFENDER),"Delayed/duplicated/reordered wear "+delay));capture(context,"paper-"+config+"-delay-"+delay);
                    }
                    phase(context,"rear");context.runOnClient(mc->configure(mc,true,true));attack(context);context.waitTicks(12);
                    check(truth().get("healthHits").getAsInt()>0,"Rear hit must really land");context.runOnClient(mc->{near(0,ShieldDamageHud.TRACKER.total(DEFENDER),"Rear hit counted shield damage");check(CumulativeDamageTracker.total(DEFENDER)>0,"Confirmed rear hit must update health HUD totals");});capture(context,"paper-"+config+"-rear-landed");
                    phase(context,"movement");context.runOnClient(mc->configure(mc,true,true));for(int i=0;i<14;i++){attack(context);context.waitTicks(4);}check(truth().get("movement").getAsDouble()>.05,"Connected defender must actually move");capture(context,"paper-"+config+"-movement");
                    phase(context,"zero");context.runOnClient(mc->configure(mc,true,true));attack(context);context.waitTicks(8);if(!suppression){context.runOnClient(mc->check(ShieldDamageHud.hitVisible(),"Visible zero-cost block feedback missing"));}capture(context,"paper-"+config+"-zero");
                    phase(context,"partial");context.runOnClient(mc->configure(mc,true,true));attack(context);context.waitTicks(12);check(truth().get("healthHits").getAsInt()>0&&truth().get("blocks").getAsInt()>0,"Actual partial-block fixture must affect both channels");capture(context,"paper-"+config+"-partial");
                    phase(context,"break");context.runOnClient(mc->configure(mc,false,true));attack(context);context.waitTicks(10);context.runOnClient(mc->near(0,ShieldDamageHud.TRACKER.total(DEFENDER),"Physical break did not close generation"));capture(context,"paper-"+config+"-break");
                    phase(context,"replacement");attack(context);context.waitTicks(10);if(!obfuscation)context.runOnClient(mc->check(ShieldDamageHud.TRACKER.total(DEFENDER)>0,"New shield cannot inherit broken generation"));capture(context,"paper-"+config+"-replacement");
                    phase(context,"smash");context.runOnClient(mc->configure(mc,true,true));context.waitFor(mc->mc.player.fallDistance>1.5&&!mc.player.onGround(),200);attack(context);context.waitTicks(8);check(truth().get("wear").getAsInt()>7,"Real falling smash must exceed grounded wear");capture(context,"paper-"+config+"-smash");
                }finally{stop(context,server);}
            }
        }catch(Exception e){throw new RuntimeException(e);}finally{
            try{Path file=root.resolve("build/verification/registration/"+(System.getenv("SHIELD_PAPER_SPEARS_ONLY")!=null?"paper-spear-evidence.json":"paper-evidence.json"));Files.createDirectories(file.getParent());Files.writeString(file,JSON.toJson(evidence));}catch(Exception e){throw new RuntimeException(e);}
            context.runOnClient(mc->{ShieldPacketFaults.reset();ShieldDebug.developer(false);CombatTestClock.reset(mc);try{SylvyesPvPHud.PROFILES.updateActive(original);}catch(Exception e){throw new RuntimeException(e);}});
        }
    }
}
