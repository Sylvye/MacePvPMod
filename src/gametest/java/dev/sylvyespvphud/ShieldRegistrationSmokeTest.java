package dev.sylvyespvphud;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static dev.sylvyespvphud.ShieldDamageSmokeTest.*;

/** Positive outcome registration and, equally importantly, absence of false registrations. */
public final class ShieldRegistrationSmokeTest implements FabricClientGameTest {
    static void basic(ClientGameTestContext context){
        var original=new AtomicReference<DamageConfig>();
        try(var world=context.worldBuilder().create()){
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc->{
                original.set(SylvyesPvPHud.DAMAGE_CONFIG.current());DamageHud.tick(mc);
                try(var clock=new CombatTestClock()){
                    var target=new Target(mc.level);target.setId(2000090);target.setPos(mc.player.position().add(0,0,2));mc.level.addEntity(target);
                    var other=new Target(mc.level);other.setId(2000092);other.setPos(mc.player.position().add(2,0,2));mc.level.addEntity(other);
                    for(boolean calculated:new boolean[]{false,true})for(int delay:new int[]{100,300,800}){
                        configure(mc,calculated,true);fresh(target);sent(mc,target);
                        check(DamageHud.visibleHit().isEmpty(),"A carried shield cannot produce immediate shield feedback");
                        near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"A carried shield cannot change totals");
                        clock.advance(delay);target.setHealth(14);health(mc,target);
                        check(DamageHud.visibleHit().equals("Hit landed"),"Owned damage event must immediately identify landed hit");
                        clock.settle(mc);near(6,CumulativeDamageTracker.total(target.getUUID()),"Landed hit contributes health damage once");
                        near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Landed hit with offhand shield has no shield cost");
                        check(!ShieldDamageHud.hitVisible(),"Health outcome cannot leave a shield display");

                        configure(mc,calculated,true);fresh(target);target.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);sent(mc,target);
                        clock.advance(delay);check(DamageHud.visibleHit().isEmpty(),"Raised shield without impact evidence is still unconfirmed");
                        sound(mc,target);check(DamageHud.visibleHit().equals("Blocked"),"Block evidence produces immediate outcome before amount settles");
                        clock.settle(mc);near(7,ShieldDamageHud.TRACKER.total(target.getUUID()),"Saved vanilla block estimate");
                        near(0,CumulativeDamageTracker.total(target.getUUID()),"Full block never contributes health damage");
                    }
                    configure(mc,true,true);fresh(target);target.setYHeadRot(0);sent(mc,target);clock.settle(mc);
                    check(DamageHud.visibleHit().isEmpty(),"Unconfirmed rear contact is silent");
                    health(mc,target);clock.settle(mc);near(6,CumulativeDamageTracker.total(target.getUUID()),"Rear health hit registers normally");

                    configure(mc,true,true);fresh(target);sent(mc,target);sound(mc,target);sent(mc,target);clock.advance(50);health(mc,target);clock.settle(mc);
                    near(7,ShieldDamageHud.TRACKER.total(target.getUUID()),"Prior block remains independent of adjacent landed hit");
                    near(6,CumulativeDamageTracker.total(target.getUUID()),"Adjacent landed hit is not swallowed by block receipt");
                    check(!ShieldDamageHud.hitVisible(),"Later landed hit selects health display");

                    configure(mc,true,true);fresh(target);target.setItemSlot(EquipmentSlot.OFFHAND,shield(.5f));sent(mc,target);sound(mc,target);target.setHealth(17);health(mc,target);clock.settle(mc);
                    near(3,CumulativeDamageTracker.total(target.getUUID()),"Confirmed partial block applies reduced health damage once");
                    near(4,ShieldDamageHud.TRACKER.total(target.getUUID()),"Confirmed partial block contributes shield cost once");

                    configure(mc,true,true);fresh(target);mc.player.fallDistance=3;sent(mc,target);
                    mc.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(target,mc.player.damageSources().playerAttack(mc.player)));clock.settle(mc);
                    check(DamageHud.visibleHit().equals("Hit landed"),"Server ordinary-melee classification cannot inherit a client smash amount");
                    near(0,CumulativeDamageTracker.total(target.getUUID()),"Contradicting damage type withholds amount, not outcome");

                    configure(mc,true,true);fresh(target);fresh(other);other.setPos(target.position());sent(mc,target);sent(mc,other);sound(mc,target);
                    check(DamageHud.visibleHit().isEmpty(),"Ambiguous positional sound cannot choose between two pending targets");
                    var entityBlock=target.getOffhandItem().get(DataComponents.BLOCKS_ATTACKS).blockSound().orElseThrow();
                    mc.getConnection().handleSoundEntityEvent(new ClientboundSoundEntityPacket(entityBlock,target.getSoundSource(),other,1,1,88776655));clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Entity sound cannot count the other target");near(7,ShieldDamageHud.TRACKER.total(other.getUUID()),"Entity-bound sound confirms its exact target");
                    other.setPos(mc.player.position().add(2,0,2));

                    configure(mc,true,true);fresh(target);sent(mc,target);
                    mc.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(target,mc.player.getMainHandItem().getDamageSource(other)));
                    sound(mc,target);equip(mc,target,7);clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Another attacker’s evidence cannot register a local block");
                    near(0,CumulativeDamageTracker.total(target.getUUID()),"Another attacker’s hit is not ours");
                    configure(mc,true,true);fresh(target);sent(mc,target);
                    mc.getConnection().handleAnimate(new ClientboundAnimatePacket(other,ClientboundAnimatePacket.SWING_MAIN_HAND));sound(mc,target);clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Another attacker’s shielded swing also contaminates anonymous evidence");

                    configure(mc,true,true);fresh(target);sent(mc,target);
                    mc.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(target,mc.player.damageSources().thorns(mc.player)));clock.settle(mc);
                    near(0,CumulativeDamageTracker.total(target.getUUID()),"Own Thorns damage is not a melee confirmation");check(DamageHud.visibleHit().isEmpty(),"Thorns cannot claim an attempted melee contact");
                    configure(mc,true,true);fresh(target);sent(mc,target);sound(mc,target);
                    mc.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(target,mc.player.damageSources().thorns(mc.player)));target.setHealth(17);clock.tick(mc);clock.settle(mc);
                    near(0,CumulativeDamageTracker.total(target.getUUID()),"Passive Thorns health loss cannot turn a full block into our partial hit");
                    check(ShieldDamageHud.hitVisible(),"Passive damage must preserve the independently confirmed block");
                    configure(mc,true,false);fresh(target);sent(mc,target);sound(mc,target);clock.settle(mc);
                    near(0,CumulativeDamageTracker.total(target.getUUID()),"Disabled shield HUD cannot convert blocks to health hits");
                    check(DamageHud.visibleHit().isEmpty(),"Disabled shield outputs stay hidden");

                    configure(mc,true,true);fresh(target);mc.player.fallDistance=8;CombatTestClock.charge(mc);double smash=MaceDamageCalculator.atAttack(mc.player,target);
                    mc.gameMode.attack(mc.player,target);clock.advance(50);mc.player.fallDistance=0;sent(mc,target);sound(mc,target);
                    check(DamageHud.visibleHit().equals("Blocked"),"Ambiguous amount must not suppress known block outcome");clock.settle(mc);
                    check(DamageHud.visibleHit().equals("Blocked"),"Different pending estimates cannot invent a damage amount");
                    near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Ambiguous calculation does not change numerical totals");check(smash>6,"Smash fixture must differ materially");

                    configure(mc,true,true);fresh(target);sent(mc,target);clock.settle(mc);clock.advance(7000);sound(mc,target);health(mc,target);clock.settle(mc);
                    check(DamageHud.visibleHit().isEmpty(),"Expired attempts cannot be revived by unrelated late packets");
                    configure(mc,true,true);fresh(target);sent(mc,target);sound(mc,target);DamageHud.playerDied(target.getUUID());clock.settle(mc);
                    check(DamageHud.visibleHit().isEmpty(),"Death clears outcome ownership");
                    mc.level.removeEntity(target.getId(),Entity.RemovalReason.DISCARDED);mc.level.removeEntity(other.getId(),Entity.RemovalReason.DISCARDED);
                }
            });
        } finally {context.runOnClient(mc->{CombatTestClock.reset(mc);if(original.get()!=null)SylvyesPvPHud.DAMAGE_CONFIG.activate(original.get());});}
    }
    @Override public void runTest(ClientGameTestContext context){
        var original=context.computeOnClient(mc->SylvyesPvPHud.DAMAGE_CONFIG.current());
        try(var world=context.worldBuilder().create()){
            world.getConnection().waitForChunksRender();
            var target=new AtomicReference<Target>();
            context.runOnClient(mc->{
                configure(mc,true,true);var t=new Target(mc.level);t.setId(2000094);t.setPos(mc.player.position().add(0,0,2));mc.level.addEntity(t);fresh(t);target.set(t);
                sent(mc,t);check(DamageHud.visibleHit().isEmpty(),"Idle shield must remain silent in actual sending frame");
                ShieldDebug.developer(true);check(ShieldDebug.feedback().contains("Unconfirmed"),"Developer feedback explains an unresolved attempt");
                check(DamageHud.visibleHit().isEmpty(),"Developer feedback cannot become combat damage");
            });
            context.waitTick();context.takeScreenshot("shield-idle-unconfirmed-developer");
            context.runOnClient(mc->{ShieldDebug.developer(false);check(ShieldDebug.feedback().isEmpty(),"Developer mode turns off");});
            context.waitTick();context.takeScreenshot("shield-idle-no-false-damage");
            context.runOnClient(mc->{sound(mc,target.get());check(DamageHud.visibleHit().equals("Blocked"),"Actual evidence produces visible block");});
            context.waitTick();context.takeScreenshot("shield-confirmed-block");
            context.runOnClient(mc->{
                configure(mc,true,true);fresh(target.get());sent(mc,target.get());health(mc,target.get());
                check(DamageHud.visibleHit().equals("Hit landed"),"Actual damage event produces visible health outcome");
            });
            context.waitTick();context.takeScreenshot("shield-carried-hit-landed");
        } finally {context.runOnClient(mc->{ShieldDebug.developer(false);CombatTestClock.reset(mc);SylvyesPvPHud.DAMAGE_CONFIG.activate(original);});}
    }
}
