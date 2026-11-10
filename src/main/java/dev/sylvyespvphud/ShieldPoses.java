package dev.sylvyespvphud;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Short pose history supports prediction during rapid turns, independently of item-use flags. */
final class ShieldPoses {
    private record Pose(long time,Vec3 position,Vec3 facing) {}
    private static final Map<UUID,ArrayDeque<Pose>> poses=new java.util.LinkedHashMap<>();
    static long window(){int ping=CombatTiming.ping();return Math.clamp((ping<0?200:ping)+150L,350,1000);}
    static void sample(LivingEntity target) {
        long now=CombatTiming.now();var history=poses.computeIfAbsent(target.getUUID(),id->new ArrayDeque<>());
        history.removeIf(p->now-p.time()>1000);if(history.size()>=64)history.removeFirst();
        history.addLast(new Pose(now,target.position(),target.calculateViewVector(0,target.getYHeadRot())));
        while(poses.size()>128)poses.remove(poses.keySet().iterator().next());
    }
    static boolean plausible(CombatAttempt attack,ShieldDamageCalculator.Snapshot shield) {
        sample(attack.target);
        double limit=Math.toRadians(Math.min(180,shield.blockingAngle()+15));
        if(!Double.isFinite(shield.angle())||shield.angle()<=limit)return true;
        long oldest=CombatTiming.now()-window();
        for(var pose:poses.get(attack.target.getUUID()))if(pose.time()>=oldest) {
            var offset=attack.attackerPosition.subtract(pose.position());
            var direction=new Vec3(offset.x,0,offset.z).normalize();
            if(Math.acos(Math.clamp(direction.dot(pose.facing()),-1,1))<=limit)return true;
        }
        return false;
    }
    static void tick(Minecraft mc) {
        long now=CombatTiming.now();poses.values().removeIf(history->history.isEmpty()||history.getLast().time()<now-1000);
        for(var player:mc.level.players())if(player!=mc.player&&player.distanceToSqr(mc.player)<1024)sample(player);
    }
    static void remove(UUID id){poses.remove(id);}
    static void reset(){poses.clear();}
    private ShieldPoses(){}
}
