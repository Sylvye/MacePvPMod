package dev.sylvyespvphud;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Bounded local diagnostics; never evidence and never a contribution to either HUD. */
public final class ShieldDebug {
    private static long sent,lastAttack,lastRender,lastSent,lastAttackAt;
    private static String transmitted="none",decision="no attack yet",render="not rendered yet";
    private static double raw;
    private static boolean developer;
    private static final Map<String,Integer> signals=new LinkedHashMap<>();
    private static final ArrayDeque<Map<String,Object>> trace=new ArrayDeque<>();
    private ShieldDebug(){}
    private static void event(String kind,long attack,String detail){
        if(trace.size()>=512)trace.removeFirst();
        trace.addLast(Map.of("timeMs",CombatTiming.now(),"attack",attack,"event",kind,"detail",detail));
    }
    public static void transmitted(String kind,int target){sent++;lastSent=CombatTiming.now();transmitted=kind+" target="+target;event("transmitted",lastAttack,transmitted);}
    static void attack(CombatAttempt attack,String why){
        lastAttack=attack.sequence;raw=attack.raw;decision=why;lastAttackAt=CombatTiming.now();
        event("attempt",attack.sequence,"target="+attack.target.getId()+", weapon="+attack.type+", raw="+raw+", blocking="+attack.shields.stream().anyMatch(ShieldDamageCalculator.Snapshot::active)+"; "+why);
    }
    static void outcome(CombatAttempt attack,String kind,String why){
        if(attack.sequence>=lastAttack){
            lastAttack=attack.sequence;
            String label=switch(kind){case "BLOCKED"->"Hit blocked";case "LANDED"->"Hit landed";case "PARTIAL"->"Partially blocked";default->kind;};
            decision=label+": "+why;
        }
        event("outcome",attack.sequence,kind+": "+why);
    }
    static void observation(String kind,String detail){event(kind,lastAttack,detail);}
    static void signal(String signal){
        signals.merge(signal,1,Integer::sum);while(signals.size()>32)signals.remove(signals.keySet().iterator().next());event("signal",lastAttack,signal);
    }
    static void rendered(boolean hit,boolean tracker){lastRender=CombatTiming.now();render="hit="+hit+", tracker="+tracker;}
    static void hidden(String why){lastRender=CombatTiming.now();render="hidden: "+why;}
    public static void developer(boolean enabled){developer=enabled;}
    static boolean developer(){return developer;}
    static String feedback(){return developer&&CombatTiming.now()-lastAttackAt<3000?decision:"";}
    static void extract(GuiGraphicsExtractor g){
        String feedback=feedback();if(!feedback.isEmpty())g.text(Minecraft.getInstance().font,Component.literal("Shield debug: "+feedback),8,Math.max(8,g.guiHeight()-60),0xffaaaaaa);
    }
    static void reset(){developer=false;decision="no attack yet";lastAttackAt=0;}
    public static Path dump() throws java.io.IOException {
        Path file=FabricLoader.getInstance().getGameDir().resolve("logs/shielddebug-"+System.currentTimeMillis()+".json");Files.createDirectories(file.getParent());
        Files.writeString(file,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(Map.of("status",status(),"events",List.copyOf(trace))));return file;
    }
    public static String status(){
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();String version=FabricLoader.getInstance().getModContainer("sylvyespvphud").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return "Shield registration | build="+version+" | profile="+SylvyesPvPHud.PROFILES.active().name()+" | dev="+developer
                +" | enabled="+c.enabled()+", hit="+(c.hitEnabled()&&c.hitShieldEnabled())+", tracker="+c.shieldTrackerEnabled()
                +" | sent="+sent+" ("+transmitted+", "+(lastSent==0?"never":CombatTiming.now()-lastSent+"ms ago")+"), attack="+lastAttack+", raw="+DamageText.number(raw,false)
                +" | "+decision+" | signals="+signals+" | render="+render+", age="+(lastRender==0?"never":CombatTiming.now()-lastRender+"ms");
    }
}
