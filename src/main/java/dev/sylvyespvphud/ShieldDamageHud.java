package dev.sylvyespvphud;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** Shared outcome resolver. Equipment/facing alone never publish combat outcomes. */
final class ShieldDamageHud {
    static final ShieldDamageTotals TRACKER=new ShieldDamageTotals(CumulativeDamageTracker.FADE_TICKS);
    static final ShieldDamageTotals HITS=new ShieldDamageTotals(0);
    private static final CombatContacts<CombatAttempt> contacts=new CombatContacts<>();
    private enum Kind { BLOCKED, LANDED, PARTIAL }
    private enum Signal { SOUND, STATUS, WEAR, HEALTH, BREAK }
    private record Key(UUID target,EquipmentSlot slot) {}
    private static final class Shield {
        Object generation=new Object();ItemStack known=ItemStack.EMPTY;boolean detached;
    }
    private static final class Receipt {
        final CombatContacts.Selection<CombatAttempt> selection;
        final CombatAttempt attack;
        final long received;
        final EnumSet<Signal> signals=EnumSet.noneOf(Signal.class);
        ShieldDamageCalculator.Snapshot defense;
        final Shield shield;
        final Object generation;
        Kind kind;
        boolean settled,wear,healthQueued,numeric,contested,sourceMismatch,oppositeAmbiguity;
        double amount=Double.NaN;
        boolean estimated=true;
        Object trackerReceipt,hitReceipt;
        Receipt(CombatContacts.Selection<CombatAttempt> selection,Kind kind,Signal signal,EquipmentSlot slot){
            this.selection=selection;attack=selection.anchor().value;this.kind=kind;received=CombatTiming.now();signals.add(signal);
            defense=defense(attack,slot);shield=defense==null?null:state(attack.target,defense.slot(),defense.shield());
            generation=shield==null?null:shield.generation;
        }
        boolean block(){return kind!=Kind.LANDED;}
        boolean current(){return shield==null||generation==shield.generation;}
        boolean settling(long now){return now-received<=attack.settling;}
    }
    private static final LinkedList<Receipt> receipts=new LinkedList<>();
    private static final Map<Key,Shield> shields=new HashMap<>();
    private static final Map<UUID,Long> contestedUntil=new HashMap<>();
    private static final LinkedHashMap<String,Long> sounds=new LinkedHashMap<>();
    private static final Map<UUID,Long> healthPackets=new HashMap<>();
    private static Receipt visibleHit,visibleTracker;
    private static int hitTicks,trackerTicks;
    private ShieldDamageHud(){}
    static boolean enabled(DamageConfig c){return c.enabled()&&(c.shieldTrackerEnabled()||c.hitEnabled()&&c.hitShieldEnabled());}
    static void attempted(CombatAttempt attack){
        if(!attack.contact)return;
        contacts.add(attack.sequence,attack.target.getUUID(),attack.created,attack.retention,attack);
        for(var s:attack.shields)state(attack.target,s.slot(),s.shield());
        ShieldDebug.attack(attack,"Unconfirmed: waiting for server outcome");
    }
    private static Shield state(LivingEntity target,EquipmentSlot slot,ItemStack item){
        var s=shields.computeIfAbsent(new Key(target.getUUID(),slot),k->new Shield());
        if(s.detached){s.generation=new Object();s.known=ItemStack.EMPTY;s.detached=false;}
        if(s.known.isEmpty())s.known=item.copy();return s;
    }
    private static ShieldDamageCalculator.Snapshot defense(CombatAttempt attack,EquipmentSlot slot){
        return attack.shields.stream().map(s->s.inSlot(attack.currentShieldSlot(s.slot()))).filter(s->slot==null||s.slot()==slot)
                .sorted(Comparator.comparingInt(s->s.active()?0:s.slot()==EquipmentSlot.OFFHAND?1:2))
                .findFirst().map(ShieldDamageCalculator.Snapshot::frontal).orElse(null);
    }
    private static double shieldEstimate(CombatAttempt attack,EquipmentSlot slot){
        var d=defense(attack,slot);return d==null?Double.NaN:d.durability(attack.raw,attack.useGear);
    }
    private static boolean eligible(CombatAttempt a){
        return a.contact&&!a.target.isRemoved()&&a.type.enabled(SylvyesPvPHud.DAMAGE_CONFIG.current());
    }
    private static boolean contested(LivingEntity target,long now){return contestedUntil.getOrDefault(target.getUUID(),0L)>now;}
    private static Receipt create(LivingEntity target,Kind kind,Signal signal,EquipmentSlot slot){return create(target,kind,signal,slot,a->true);}
    private static Receipt create(LivingEntity target,Kind kind,Signal signal,EquipmentSlot slot,java.util.function.Predicate<CombatAttempt> compatible){
        long now=CombatTiming.now();
        if(kind==Kind.BLOCKED&&contested(target,now)){ShieldDebug.signal("block attribution contested");return null;}
        var selection=contacts.claim(target.getUUID(),now,a->eligible(a)&&compatible.test(a),kind==Kind.BLOCKED);
        if(selection==null)return null;
        var r=new Receipt(selection,kind,signal,slot);
        if(selection.anchor().contested||selection.possibilities().stream().anyMatch(a->a.contaminated))r.attack.contaminated=true;
        for(var previous:receipts)if(previous.attack.target==target&&previous.kind!=kind&&previous.settling(now)
                &&previous.selection.possibilities().stream().anyMatch(selection.possibilities()::contains)){
            previous.oppositeAmbiguity=true;r.oppositeAmbiguity=true;
        }
        receipts.add(r);while(receipts.size()>256)receipts.removeFirst();
        if(r.attack.entry!=null)r.attack.entry.resolved=true;
        ShieldDebug.outcome(r.attack,kind.name(),selection.unique()?"unique contact":"amount attribution uncertain");
        show(r);return r;
    }
    private static void show(Receipt r){
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();
        if(!c.enabled()||!r.attack.type.enabled(c))return;
        if(r.block()&&c.shieldTrackerEnabled()&&r.attack.target instanceof Player&&r.trackerReceipt==null){
            visibleTracker=r;trackerTicks=(c.trackerHudAlwaysVisible()?c.trackerSeconds():c.trackerHudSeconds())*20;
            r.trackerReceipt=TRACKER.record(r.attack.target.getUUID(),r.attack.target.getName().getString(),0,c.trackerSeconds()*20,c.trackerHudSeconds()*20,c.trackerHudAlwaysVisible(),false);
        }
        if(r.kind!=Kind.BLOCKED){
            DamageHud.showOutcome(r.attack,r.kind==Kind.PARTIAL?"Partially blocked":"Hit landed",r.received);return;
        }
        if(c.hitEnabled()&&c.hitShieldEnabled()&&DamageHud.allowDisplay(r.attack.sequence)){
            visibleHit=r;hitTicks=c.hitSeconds()*20;DamageHud.clearHealthDisplay();
            if(r.hitReceipt==null)r.hitReceipt=HITS.record(r.attack.target.getUUID(),r.attack.target.getName().getString(),0,hitTicks,hitTicks,false,false);
        }
        DamageHud.resetConfirmedFall(r.attack);
    }
    private static boolean sameTarget(Receipt r,LivingEntity target){return r.attack.target==target&&r.current();}
    private static Receipt corroborate(LivingEntity target,Signal signal,EquipmentSlot slot){
        long now=CombatTiming.now();
        var compatible=receipts.stream().filter(r->sameTarget(r,target)&&!r.contested&&r.block()&&r.settling(now)&&!r.signals.contains(signal)
                &&(slot==null||r.defense==null||r.defense.slot()==slot)).toList();
        // A different signal can corroborate one receipt. Never merge repeated sounds:
        // different server sound seeds are different observations, even in fast fights.
        if(compatible.size()==1){var r=compatible.getFirst();r.signals.add(signal);return r;}
        return null;
    }
    private static Receipt partial(LivingEntity target,Signal signal){return partial(target,signal,a->true);}
    private static Receipt partial(LivingEntity target,Signal signal,java.util.function.Predicate<CombatAttempt> compatible){
        long now=CombatTiming.now();if(contacts.pending(target.getUUID(),now))return null;
        var matches=receipts.stream().filter(r->sameTarget(r,target)&&compatible.test(r.attack)&&r.selection.unique()&&r.settling(now)
                &&!r.signals.contains(signal)&&(signal==Signal.HEALTH?r.block():r.kind==Kind.LANDED)).toList();
        if(matches.size()!=1)return null;
        var r=matches.getFirst();r.signals.add(signal);r.kind=Kind.PARTIAL;
        ShieldDebug.outcome(r.attack,"PARTIAL","block and health evidence for one contact");show(r);return r;
    }
    static void landed(LivingEntity target,net.minecraft.world.damagesource.DamageSource source){
        long now=CombatTiming.now();
        boolean compatible=contacts.entries().stream().anyMatch(a->a.value.target==target&&!a.claimed&&a.value.accepts(source))
                ||receipts.stream().anyMatch(r->sameTarget(r,target)&&r.settling(now)&&r.attack.accepts(source));
        if(!compatible){
            for(var a:contacts.entries())if(a.value.target==target)a.value.contaminated=true;
            for(var r:receipts)if(r.attack.target==target)r.attack.contaminated=true;
            ShieldDebug.signal("non-melee or unmatched damage source");return;
        }
        // Duplicate delivery of one damage packet in a client tick is not another hit.
        long tick=now/50;Long previous=healthPackets.put(target.getUUID(),tick);if(previous!=null&&previous==tick){ShieldDebug.signal("duplicate health packet in tick");return;}
        // The source is checked by DamageHud before entering this shared queue.
        var r=create(target,Kind.LANDED,Signal.HEALTH,null,a->a.accepts(source));
        if(r==null)r=partial(target,Signal.HEALTH,a->a.accepts(source));
        if(r==null)ShieldDebug.signal("health without eligible local contact");
        else r.sourceMismatch=r.selection.possibilities().stream().anyMatch(a->!a.sourceType.equals(source.typeHolder()));
    }
    static void blockSound(Holder<SoundEvent> sound,Vec3 position,Integer entityId){blockSound(sound,position,entityId,0);}
    static void blockSound(Holder<SoundEvent> sound,Vec3 position,Integer entityId,long seed){
        long now=CombatTiming.now();
        String identity=sound.value().location()+"/"+seed+"/"+entityId+"/"+position;
        ShieldDebug.observation("sound",identity);
        if(sounds.containsKey(identity)){ShieldDebug.signal("duplicate sound");return;}
        sounds.put(identity,now);while(sounds.size()>512)sounds.remove(sounds.keySet().iterator().next());
        var targets=new LinkedHashSet<LivingEntity>();
        for(var a:contacts.entries()){
            var attack=a.value;if(!eligible(attack))continue;attack.samplePosition(now);
            if(entityId!=null?attack.target.getId()!=entityId:position==null||!attack.near(position))continue;
            boolean matches=attack.shields.stream().anyMatch(s->s.blocking().blockSound().map(h->h.value().location().equals(sound.value().location())).orElse(false));
            if(!matches&& !sound.value().location().toString().equals("minecraft:item.shield.block"))continue;
            targets.add(attack.target);
        }
        if(targets.size()!=1){ShieldDebug.signal("sound target ambiguous or absent");return;}
        var target=targets.getFirst();if(contested(target,now))return;
        var r=corroborate(target,Signal.SOUND,null);
        if(r==null)r=create(target,Kind.BLOCKED,Signal.SOUND,null);
        if(r==null)r=partial(target,Signal.SOUND);
        if(r!=null)ShieldDebug.signal("block sound");
    }
    static void status(LivingEntity target,byte event){
        if(event==30){ShieldDebug.signal("shield disabled (not broken)");return;}
        long now=CombatTiming.now();
        if(receipts.stream().anyMatch(r->sameTarget(r,target)&&r.signals.contains(Signal.STATUS)&&r.settling(now)))return;
        var r=corroborate(target,Signal.STATUS,null);if(r==null)r=create(target,Kind.BLOCKED,Signal.STATUS,null);
        if(r==null)r=partial(target,Signal.STATUS);if(r!=null)ShieldDebug.signal("block status");
    }
    private static boolean blocking(ItemStack item){return item.is(Items.SHIELD)||item.has(DataComponents.BLOCKS_ATTACKS);}
    static void swapped(LivingEntity target){
        var mainKey=new Key(target.getUUID(),EquipmentSlot.MAINHAND);var offKey=new Key(target.getUUID(),EquipmentSlot.OFFHAND);
        var main=shields.remove(mainKey);var off=shields.remove(offKey);
        if(main!=null)shields.put(offKey,main);if(off!=null)shields.put(mainKey,off);
        for(var a:contacts.entries())if(a.value.target==target)a.value.swapShieldHands();
        for(var r:receipts)if(r.attack.target==target&&r.defense!=null)r.defense=r.defense.inSlot(r.defense.slot()==EquipmentSlot.MAINHAND?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND);
        ShieldDebug.observation("hand swap","target="+target.getId()+"; same equipment, no durability delta");
    }
    static void equipment(LivingEntity target,EquipmentSlot slot,ItemStack before,ItemStack after){
        if(slot!=EquipmentSlot.MAINHAND&&slot!=EquipmentSlot.OFFHAND||!blocking(before)&&!blocking(after))return;
        ShieldDebug.observation("equipment","target="+target.getId()+", slot="+slot+", item="+after.getItem()+", damage="+before.getDamageValue()+"->"+after.getDamageValue()+", max="+after.getMaxDamage());
        var key=new Key(target.getUUID(),slot);var s=shields.computeIfAbsent(key,k->new Shield());
        if(!blocking(after)){if(blocking(before))s.known=before.copy();s.detached=true;return;}
        if(s.detached||!s.known.isEmpty()&&!ItemStack.isSameItem(s.known,after)||!blocking(before)||!ItemStack.isSameItem(before,after)){
            s.generation=new Object();s.known=after.copy();s.detached=false;TRACKER.broken(target.getUUID());HITS.broken(target.getUUID());return;
        }
        int previous=Math.max(before.getDamageValue(),s.known.getDamageValue());int current=after.getDamageValue();
        if(current<previous)return;s.known=after.copy();int loss=current-previous;if(loss<=0)return;
        ShieldDebug.signal("shield wear +"+loss);measure(target,slot,s,loss);
    }
    private static void measure(LivingEntity target,EquipmentSlot slot,Shield s,double amount){
        long now=CombatTiming.now();if(contested(target,now)){ShieldDebug.signal("wear attribution contested");return;}
        var batch=receipts.stream().filter(r->sameTarget(r,target)&&!r.contested&&r.block()&&!r.wear
                &&now-r.received<=r.attack.retention&&(r.defense==null||r.defense.slot()==slot)).toList();
        if(batch.isEmpty()){
            var r=create(target,Kind.BLOCKED,Signal.WEAR,slot);
            if(r==null)r=partial(target,Signal.WEAR);
            if(r!=null)batch=List.of(r);
            else {
                // A later equipment packet can split one measurement. It may only
                // extend an existing measured receipt, never create another hit.
                var tail=receipts.stream().filter(x->sameTarget(x,target)&&!x.contested&&x.wear&&x.block()&&now-x.received<=x.attack.retention
                        &&(x.defense==null||x.defense.slot()==slot)).reduce((a,b)->b).orElse(null);
                if(tail!=null&&!tail.attack.calculated&&Double.isFinite(tail.amount))number(tail,tail.amount+amount,false);
                return;
            }
        }
        // One measured batch, one numerical contribution. No guessed per-swing split.
        for(var r:batch){r.wear=true;r.signals.add(Signal.WEAR);if(!r.attack.calculated&&r.numeric)number(r,0,false);}
        var owner=batch.getLast();if(!owner.attack.calculated)number(owner,amount,false);
    }
    private static void number(Receipt r,double amount,boolean estimated){
        if(!Double.isFinite(amount)||amount<0)return;
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();var a=r.attack;var id=a.target.getUUID();
        double previous=r.numeric?r.amount:0;int quality=(estimated?1:0)-(r.numeric&&r.estimated?1:0);
        TRACKER.adjust(id,r.trackerReceipt,amount-previous,quality);
        HITS.adjust(id,r.hitReceipt,amount-previous,quality);r.numeric=true;
        r.amount=amount;r.estimated=estimated;
    }
    private static void settle(Receipt r,long now){
        if(r.settled||r.settling(now))return;r.settled=true;
        if(r.block()&&(!r.wear||r.attack.calculated)){
            double estimate=r.oppositeAmbiguity?Double.NaN:r.selection.estimate(a->shieldEstimate(a,r.defense==null?null:r.defense.slot()));
            if(r.kind==Kind.PARTIAL&&r.defense!=null&&r.defense.remaining(r.attack.raw)<=0)estimate=Double.NaN;
            if(Double.isFinite(estimate))number(r,estimate,true);
        }
        if(r.kind!=Kind.BLOCKED&&!r.healthQueued){
            double estimate=r.sourceMismatch||r.oppositeAmbiguity?Double.NaN:r.selection.estimate(a->{
                if(r.kind==Kind.LANDED)return a.unblocked;
                var d=defense(a,r.defense==null?null:r.defense.slot());
                return d==null||d.remaining(a.raw)<=0?Double.NaN:a.afterGear(d.remaining(a.raw));
            });
            if(!Double.isFinite(estimate)&&!r.attack.calculated&&!contested(r.attack.target,now))estimate=Math.max(0,r.attack.before-r.attack.target.getHealth());
            if(Double.isFinite(estimate)&&estimate>0){r.healthQueued=true;DamageHud.queueHealth(r.attack,estimate,r.received,r.selection.unique());}
            else ShieldDebug.signal("landed: amount unavailable");
        }
    }
    static void healthHit(UUID id){HITS.reset(id);HITS.dismiss();visibleHit=null;hitTicks=0;}
    static void otherAttacker(int entityId){
        var mc=Minecraft.getInstance();if(mc.level==null||!(mc.level.getEntity(entityId) instanceof LivingEntity target))return;
        contestedUntil.put(target.getUUID(),CombatTiming.now()+Math.max(350,CombatTiming.settling(CombatTiming.ping())*2));
        contacts.contested(target.getUUID());
        for(var r:receipts)if(r.attack.target==target&&CombatTiming.now()-r.received<=Math.max(500,r.attack.settling)){
            r.contested=true;r.attack.contaminated=true;
        }
        ShieldDebug.signal("competing damage source");
    }
    static void entityMoved(int id){long now=CombatTiming.now();for(var a:contacts.entries())if(a.value.target.getId()==id)a.value.samplePosition(now);}
    static void foreignSwing(Entity actor){
        var mc=Minecraft.getInstance();if(actor==mc.player||!(actor instanceof LivingEntity)||actor.isSpectator())return;
        for(var a:contacts.entries())if(!a.claimed&&a.value.target!=actor&&actor.distanceToSqr(a.value.target)<36)otherAttacker(a.value.target.getId());
    }
    static void broken(LivingEntity target,EquipmentSlot slot){
        var s=shields.get(new Key(target.getUUID(),slot));if(s==null||!blocking(s.known))return;
        double remaining=s.known.getMaxDamage()>0?Math.max(0,s.known.getMaxDamage()-s.known.getDamageValue()):Double.NaN;
        if(Double.isFinite(remaining))measure(target,slot,s,remaining);
        else create(target,Kind.BLOCKED,Signal.BREAK,slot);
        TRACKER.broken(target.getUUID());HITS.broken(target.getUUID());s.generation=new Object();s.detached=true;
        ShieldDebug.signal("physical shield break");
    }
    static void died(UUID id){
        if(visibleHit!=null&&visibleHit.attack.target.getUUID().equals(id)){visibleHit=null;hitTicks=0;}
        if(visibleTracker!=null&&visibleTracker.attack.target.getUUID().equals(id)){visibleTracker=null;trackerTicks=0;}
        contacts.remove(id);receipts.removeIf(r->r.attack.target.getUUID().equals(id));TRACKER.reset(id);HITS.reset(id);shields.keySet().removeIf(k->k.target.equals(id));}
    static void tick(){
        long now=CombatTiming.now();TRACKER.tick();HITS.tick();if(hitTicks>0)--hitTicks;if(trackerTicks>0)--trackerTicks;
        contacts.expire(now);for(var a:contacts.entries())a.value.samplePosition(now);
        var mc=Minecraft.getInstance();
        if(mc.level!=null&&mc.player!=null)for(var projectile:mc.level.getEntitiesOfClass(Projectile.class,mc.player.getBoundingBox().inflate(32))){
            if(projectile.getDeltaMovement().lengthSqr()<1e-4)continue;
            var swept=projectile.getBoundingBox().expandTowards(projectile.getDeltaMovement()).inflate(.25);
            for(var a:contacts.entries())if(!a.claimed&&swept.intersects(a.value.target.getBoundingBox())&&!contested(a.value.target,now))otherAttacker(a.value.target.getId());
        }
        for(var r:receipts){
            if(r.kind==Kind.BLOCKED&&r.selection.unique()&&!r.signals.contains(Signal.HEALTH)&&r.attack.before>r.attack.target.getHealth()&&!r.attack.contaminated
                    &&!contested(r.attack.target,now)&&r.settling(now)){
                r.kind=Kind.PARTIAL;r.signals.add(Signal.HEALTH);show(r);
            }
            settle(r,now);
        }
        receipts.removeIf(r->r.attack.target.isRemoved()||now-r.received>r.attack.retention
                &&!TRACKER.retains(r.attack.target.getUUID(),r.trackerReceipt)&&!HITS.retains(r.attack.target.getUUID(),r.hitReceipt));
        contestedUntil.values().removeIf(t->t<=now);sounds.values().removeIf(t->now-t>6000);
        var c=SylvyesPvPHud.DAMAGE_CONFIG.current();if(!c.enabled()){reset();return;}
        if(!c.shieldTrackerEnabled()){TRACKER.resetAll();visibleTracker=null;trackerTicks=0;}
        if(!c.hitEnabled()||!c.hitShieldEnabled()){HITS.resetAll();visibleHit=null;hitTicks=0;}
    }
    static boolean hitVisible(){return visibleHit!=null&&hitTicks>0&&visibleHit.kind==Kind.BLOCKED;}
    static double hitAmount(){return hitVisible()&&visibleHit.numeric?HITS.amount():Double.NaN;}
    static String hitText(DamageConfig c){return hitVisible()?(visibleHit.numeric?DamageText.format(c.hitShieldTemplate(),visibleHit.attack.blocks,HITS.amount(),HITS.estimated()):"Blocked"):"";}
    static String trackerText(DamageConfig c){return visibleTracker!=null&&trackerTicks>0&&!visibleTracker.numeric?visibleTracker.attack.target.getName().getString()+": "+(visibleTracker.kind==Kind.PARTIAL?"Partially blocked":"Blocked"):TRACKER.visible(c.shieldTrackerTemplate());}
    static double trackerOpacity(){return visibleTracker!=null&&trackerTicks>0&&!visibleTracker.numeric?1:TRACKER.opacity();}
    static void resetTracker(){TRACKER.resetAll();visibleTracker=null;trackerTicks=0;}
    static void reset(){contacts.clear();receipts.clear();shields.clear();contestedUntil.clear();sounds.clear();healthPackets.clear();TRACKER.resetAll();HITS.resetAll();visibleHit=visibleTracker=null;hitTicks=trackerTicks=0;}
}
