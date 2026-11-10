package dev.sylvyespvphud;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Prediction owns display liveness. Server observations reconcile these same contributions. */
final class ShieldDamageHud {
    static final ShieldDamageTotals TRACKER=new ShieldDamageTotals(CumulativeDamageTracker.FADE_TICKS);
    static final ShieldDamageTotals HITS=new ShieldDamageTotals(0);
    private record Key(UUID player,EquipmentSlot slot) {}
    private static final class Shield {
        Object generation=new Object();
        ItemStack known=ItemStack.EMPTY;
        boolean detached;
        Batch tail;
    }
    enum Classification { PREDICTED, BLOCKED, MEASURED, HEALTH }
    private static final class Hit {
        final CombatAttempt attack;
        ShieldDamageCalculator.Snapshot defense;
        Shield shield;
        Object generation;
        Classification classification=Classification.PREDICTED;
        boolean applied,sound,status,wear,uncertain,estimated=true,hitAllowed=true;
        double amount,weight;
        Object trackerReceipt,hitReceipt;
        Batch batch;
        Hit(CombatAttempt attack){this.attack=attack;}
        boolean current(){return shield==null||shield.generation==generation;}
        boolean recent(long now){return now-attack.created<=attack.retention;}
    }
    private static final class Batch {
        final List<Hit> hits;
        double total;
        Batch(List<Hit> hits,double total){this.hits=new ArrayList<>(hits);this.total=total;}
    }
    private static final Map<Long,Hit> ledger=new LinkedHashMap<>();
    private static final Map<Key,Shield> shields=new LinkedHashMap<>();
    private static boolean shieldHitVisible;
    private static double hitBlocks;
    private ShieldDamageHud(){}

    static boolean enabled(DamageConfig c){return c.enabled()&&(c.shieldTrackerEnabled()||c.hitEnabled()&&c.hitShieldEnabled());}
    static void predict(CombatAttempt attack) {
        if(!attack.contact||!attack.shieldWeapon()||ledger.containsKey(attack.sequence))return;
        var hit=new Hit(attack);ledger.put(attack.sequence,hit);
        while(ledger.size()>512)ledger.remove(ledger.keySet().iterator().next()); // Frozen HUD sums survive receipt eviction.
        var candidates=attack.shields.stream().filter(s->ShieldPoses.plausible(attack,s)).toList();
        var defense=candidates.stream().filter(ShieldDamageCalculator.Snapshot::active).findFirst()
                .orElse(candidates.isEmpty()?null:candidates.getFirst());
        ShieldDebug.attack(attack,defense==null?(attack.shields.isEmpty()?"no visible shield":"clear rear contact"):"predicted shield contact");
        if(defense==null)return;
        attach(hit,defense);apply(hit);
    }
    private static void attach(Hit hit,ShieldDamageCalculator.Snapshot defense) {
        hit.defense=defense.frontal();
        var key=new Key(hit.attack.target.getUUID(),defense.slot());
        hit.shield=shields.computeIfAbsent(key,k->new Shield());
        if(hit.shield.detached) {
            hit.shield.generation=new Object();hit.shield.tail=null;hit.shield.known=ItemStack.EMPTY;hit.shield.detached=false;
            TRACKER.broken(hit.attack.target.getUUID());HITS.broken(hit.attack.target.getUUID());
        }
        if(hit.shield.known.isEmpty())hit.shield.known=defense.shield().copy();
        hit.generation=hit.shield.generation;
        hit.weight=Math.max(1,hit.defense.durability(hit.attack.raw,false));
    }
    private static ShieldDamageCalculator.Snapshot fallback(CombatAttempt attack,EquipmentSlot slot) {
        var normal=new ItemStack(Items.SHIELD);
        return new ShieldDamageCalculator.Snapshot(normal.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS),
                attack.weapon.getDamageSource(Minecraft.getInstance().player),0,normal,attack.target instanceof Player,slot,true);
    }
    private static void apply(Hit hit) {
        if(hit.applied||hit.defense==null)return;
        hit.applied=true;hit.amount=hit.defense.durability(hit.attack.raw,hit.attack.useGear);
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();if(!enabled(c)||!hit.attack.type.enabled(c))return;
        var a=hit.attack;var id=a.target.getUUID();String name=a.target.getName().getString();
        int age=(int)Math.min(Integer.MAX_VALUE,Math.max(0,CombatTiming.now()-a.created)/50);
        // Rare server-proven contacts that could not be predicted still inherit the
        // original attack's deadlines; optional evidence cannot resurrect an old hit.
        if(c.shieldTrackerEnabled()&&a.target instanceof Player&&age<c.trackerSeconds()*20
                &&(c.trackerHudAlwaysVisible()||age<c.trackerHudSeconds()*20))
            hit.trackerReceipt=TRACKER.record(id,name,hit.amount,c.trackerSeconds()*20-age,Math.max(1,c.trackerHudSeconds()*20-age),c.trackerHudAlwaysVisible(),true);
        if(c.hitEnabled()&&c.hitShieldEnabled()&&hit.hitAllowed&&age<c.hitSeconds()*20&&DamageHud.allowDisplay(a.sequence)) {
            hit.hitReceipt=HITS.record(id,name,hit.amount,c.hitSeconds()*20-age,c.hitSeconds()*20-age,false,true);
            hitBlocks=a.blocks;DamageHud.clearHealthDisplay();shieldHitVisible=true;
        }
    }
    private static void update(Hit hit,double amount,boolean estimated) {
        double delta=amount-hit.amount;int quality=(estimated?1:0)-(hit.estimated?1:0);
        TRACKER.adjust(hit.attack.target.getUUID(),hit.trackerReceipt,delta,quality);
        HITS.adjust(hit.attack.target.getUUID(),hit.hitReceipt,delta,quality);
        hit.amount=amount;hit.estimated=estimated;
    }
    private static void confirm(Hit hit) {
        if(hit.defense==null)attach(hit,fallback(hit.attack,EquipmentSlot.OFFHAND));
        apply(hit);DamageHud.resetConfirmedFall(hit.attack);hit.classification=hit.wear?Classification.MEASURED:Classification.BLOCKED;
        if(hit.attack.entry!=null)hit.attack.entry.resolved=true;
        double health=hit.attack.afterGear(hit.defense.remaining(hit.attack.raw));
        if(health>0)DamageHud.queueHealth(hit.attack,health,CombatTiming.now());
    }
    private static boolean blockSoundMatches(Hit hit,Holder<SoundEvent> sound) {
        var defense=hit.defense==null?fallback(hit.attack,EquipmentSlot.OFFHAND):hit.defense;
        return defense.blocking().blockSound().map(s->s.value().location().equals(sound.value().location())).orElse(false);
    }
    static void blockSound(Holder<SoundEvent> sound,Vec3 position,Integer entityId) {
        long now=CombatTiming.now();Hit match=null;LivingEntity target=null;
        for(var hit:ledger.values()) {
            if(!hit.current()||!hit.recent(now)||hit.sound||hit.classification==Classification.HEALTH||!blockSoundMatches(hit,sound))continue;
            hit.attack.samplePosition(now);
            if(entityId!=null?hit.attack.target.getId()!=entityId:position==null||!hit.attack.near(position))continue;
            if(target!=null&&target!=hit.attack.target)return;
            target=hit.attack.target;if(match==null)match=hit;
        }
        if(match!=null){match.sound=true;ShieldDebug.signal("sound");confirm(match);}
    }
    static void status(LivingEntity target,byte event) {
        ShieldDebug.signal(event==29?"block status":"disable status");
        if(event==30)return; // Legacy disable feedback is not an item breaking.
        long now=CombatTiming.now();
        for(var hit:ledger.values())if(hit.attack.target==target&&hit.current()&&hit.recent(now)&&!hit.status&&hit.classification!=Classification.HEALTH) {
            hit.status=true;confirm(hit);return;
        }
    }
    private static boolean slotMatches(Hit hit,LivingEntity target,EquipmentSlot slot) {
        return hit.attack.target==target&&hit.current()&&(hit.defense==null||hit.defense.slot()==slot)&&hit.classification!=Classification.HEALTH;
    }
    private static void distribute(Batch batch) {
        var members=batch.hits.stream().filter(h->h.classification!=Classification.HEALTH).toList();
        double weight=members.stream().mapToDouble(h->h.weight).sum(),left=batch.total;
        for(int i=0;i<members.size();i++) {
            var hit=members.get(i);double amount=i==members.size()-1?left:batch.total*hit.weight/weight;left-=amount;
            if(!hit.attack.calculated)update(hit,amount,hit.uncertain);
        }
    }
    private static boolean blockingItem(ItemStack item){return item.is(Items.SHIELD)||item.has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);}
    static void equipment(LivingEntity target,EquipmentSlot slot,ItemStack before,ItemStack after) {
        if(slot!=EquipmentSlot.MAINHAND&&slot!=EquipmentSlot.OFFHAND)return;
        if(!blockingItem(before)&&!blockingItem(after))return;
        var key=new Key(target.getUUID(),slot);var shield=shields.computeIfAbsent(key,k->new Shield());
        if(!blockingItem(after)){if(blockingItem(before))shield.known=before.copy();shield.detached=true;return;}
        if(shield.detached||!before.isEmpty()&&!blockingItem(before)||!shield.known.isEmpty()&&!ItemStack.isSameItem(shield.known,after)) {
            shield.generation=new Object();shield.tail=null;shield.detached=false;
            TRACKER.broken(target.getUUID());HITS.broken(target.getUUID());
            shield.known=after.copy();return;
        }
        int previous=before.getDamageValue(),current=after.getDamageValue();
        // A lower/stale durability observation alone cannot prove a replacement. TCP
        // normally orders these, but proxies can replay sanitized/cached item snapshots.
        previous=Math.max(previous,shield.known.getDamageValue());
        if(current<previous)return;
        shield.known=after.copy();
        int loss=current-previous;if(loss<=0)return;
        ShieldDebug.signal("wear");long now=CombatTiming.now();
        var batch=new ArrayList<Hit>();
        for(var hit:ledger.values())if(slotMatches(hit,target,slot)&&!hit.wear&&(hit.applied||hit.recent(now))) {
            if(hit.defense==null)attach(hit,fallback(hit.attack,slot));
            apply(hit);hit.wear=true;batch.add(hit);
        }
        if(batch.isEmpty()) {
            // A server update can split a previously coalesced batch. Extend its measurement,
            // never add the original predictions a second time or refresh their timers.
            if(shield.tail!=null&&shield.tail.hits.stream().anyMatch(h->h.recent(now))) {
                shield.tail.total+=loss;distribute(shield.tail);
            }
            return;
        }
        var measurement=new Batch(batch,loss);shield.tail=measurement;
        for(var hit:batch){hit.batch=measurement;confirm(hit);}
        distribute(measurement);
    }
    static double health(CombatAttempt attack) {
        var hit=ledger.get(attack.sequence);if(hit==null)return attack.unblocked;
        if(hit.defense!=null) {
            double partial=attack.afterGear(hit.defense.remaining(attack.raw));
            if(partial>0&&partial<attack.unblocked)return partial;
        }
        if((hit.sound||hit.status)&&hit.defense!=null) {
            double remaining=attack.afterGear(hit.defense.remaining(attack.raw));
            return remaining>0?remaining:Math.max(0,attack.before-attack.target.getHealth());
        }
        if(hit.wear) {
            // Observed wear is a batch measurement, not a provisional health/shield
            // choice. A health event can reveal a partial block hidden by sanitized
            // components; never throw away that exact aggregate measurement.
            hit.uncertain=true;if(hit.applied)update(hit,hit.amount,true);
            return attack.unblocked;
        }
        hit.classification=Classification.HEALTH;
        if(hit.applied)update(hit,0,false);
        if(hit.batch!=null)distribute(hit.batch);
        ShieldDebug.signal("health correction");return attack.unblocked;
    }
    static CombatAttempt lateHealth(LivingEntity target) {
        long now=CombatTiming.now();
        for(var hit:ledger.values())if(hit.attack.target==target&&hit.current()&&hit.recent(now)&&hit.wear
                &&!hit.sound&&!hit.status&&!hit.attack.healthObserved&&!hit.attack.healthApplied&&hit.classification!=Classification.HEALTH)return hit.attack;
        return null;
    }
    static void healthHit(UUID id) {
        for(var hit:ledger.values())if(hit.attack.target.getUUID().equals(id))hit.hitAllowed=false;
        HITS.reset(id);HITS.dismiss();shieldHitVisible=false;
    }
    static void otherAttacker(int entityId){
        ShieldDebug.signal("other attacker (uncertain attribution)");
        for(var hit:ledger.values())if(hit.attack.target.getId()==entityId){hit.uncertain=true;if(hit.applied&&!hit.estimated&&hit.classification!=Classification.HEALTH)update(hit,hit.amount,true);}
    }
    static void broken(LivingEntity target,EquipmentSlot slot) {
        var shield=shields.get(new Key(target.getUUID(),slot));if(shield==null)return;
        ShieldDebug.signal("break");
        var pending=ledger.values().stream().filter(h->slotMatches(h,target,slot)&&!h.wear).toList();
        boolean unknown=shield.known.getMaxDamage()<=0;
        double remaining=unknown?pending.stream().mapToDouble(h->h.amount).sum():Math.max(0,shield.known.getMaxDamage()-shield.known.getDamageValue());
        if(!pending.isEmpty()) {
            var batch=new Batch(pending,remaining);
            for(var hit:pending){apply(hit);hit.uncertain|=unknown;hit.wear=true;hit.sound=true;hit.status=true;hit.batch=batch;confirm(hit);}
            distribute(batch);
        }
        TRACKER.broken(target.getUUID());HITS.broken(target.getUUID());
        shield.generation=new Object();shield.tail=null;shield.detached=true;
    }
    static void died(UUID id) {
        ShieldPoses.remove(id);TRACKER.reset(id);HITS.reset(id);ledger.values().removeIf(h->h.attack.target.getUUID().equals(id));
        shields.keySet().removeIf(k->k.player().equals(id));
    }
    static void tick() {
        TRACKER.tick();HITS.tick();long now=CombatTiming.now();var c=SylvyesPvPHud.DAMAGE_CONFIG.current();
        ledger.values().removeIf(h->h.attack.target.isRemoved()||!h.attack.type.enabled(c)
                ||!h.recent(now)&&!TRACKER.retains(h.attack.target.getUUID(),h.trackerReceipt)&&!HITS.retains(h.attack.target.getUUID(),h.hitReceipt));
        shields.keySet().removeIf(k->ledger.values().stream().noneMatch(h->h.attack.target.getUUID().equals(k.player())));
        if(!c.enabled()){reset();return;}
        if(!c.shieldTrackerEnabled())TRACKER.resetAll();
        if(!c.hitEnabled()||!c.hitShieldEnabled()){HITS.resetAll();shieldHitVisible=false;}
    }
    static boolean hitVisible(){return shieldHitVisible&&Double.isFinite(HITS.amount());}
    static String hitText(DamageConfig c){return DamageText.format(c.hitShieldTemplate(),hitBlocks,HITS.amount(),HITS.estimated());}
    static void resetTracker(){TRACKER.resetAll();}
    static void reset(){ledger.clear();shields.clear();TRACKER.resetAll();HITS.resetAll();shieldHitVisible=false;ShieldPoses.reset();}
}
