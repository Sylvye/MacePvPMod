package dev.sylvyespvphud;

import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** Small bounded diagnostic snapshot, never a prerequisite for prediction. */
public final class ShieldDebug {
    private static long sent,lastAttack,lastRender,lastSent;
    private static String transmitted="none";
    private static double raw;
    private static String decision="no attack yet",render="not rendered yet";
    private static final Map<String,Integer> signals=new LinkedHashMap<>();
    private ShieldDebug(){}
    public static void transmitted(String kind,int target){sent++;lastSent=CombatTiming.now();transmitted=kind+" target="+target;decision="awaiting local eligibility";}
    static void attack(CombatAttempt attack,String why){lastAttack=attack.sequence;raw=attack.raw;decision=why;}
    static void signal(String signal){signals.merge(signal,1,Integer::sum);}
    static void rendered(boolean hit,boolean tracker){lastRender=CombatTiming.now();render="hit="+hit+", tracker="+tracker;}
    static void hidden(String why){lastRender=CombatTiming.now();render="hidden: "+why;}
    public static String status() {
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();String version=FabricLoader.getInstance().getModContainer("sylvyespvphud").orElseThrow().getMetadata().getVersion().getFriendlyString();
        return "Shield prediction v2 | build="+version+" | profile="+SylvyesPvPHud.PROFILES.active().name()
                +" | enabled="+c.enabled()+", hit="+(c.hitEnabled()&&c.hitShieldEnabled())+", tracker="+c.shieldTrackerEnabled()
                +" | sent="+sent+" ("+transmitted+", "+(lastSent==0?"never":CombatTiming.now()-lastSent+"ms ago")+"), attack="+lastAttack+", raw="+DamageText.number(raw,false)+" | "+decision
                +" | signals="+signals+" | render="+render+", age="+(lastRender==0?"never":CombatTiming.now()-lastRender+"ms");
    }
}
