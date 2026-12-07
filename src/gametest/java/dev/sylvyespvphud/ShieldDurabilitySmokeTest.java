package dev.sylvyespvphud;

import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import static dev.sylvyespvphud.ShieldDamageSmokeTest.*;

public final class ShieldDurabilitySmokeTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context){
        var original=context.computeOnClient(mc->SylvyesPvPHud.DAMAGE_CONFIG.current());
        try(var world=context.worldBuilder().create()){
            world.getConnection().waitForChunksRender();context.runOnClient(mc->{
                DamageHud.tick(mc);try(var clock=new CombatTestClock()){
                    var t=new Target(mc.level);t.setId(2000095);t.setPos(mc.player.position().add(0,0,2));mc.level.addEntity(t);
                    for(boolean calculated:new boolean[]{false,true})for(boolean equipmentFirst:new boolean[]{false,true}){
                        configure(mc,calculated,true);fresh(t);sent(mc,t);
                        if(equipmentFirst){equip(mc,t,3);sound(mc,t);}else{sound(mc,t);equip(mc,t,3);}
                        clock.settle(mc);near(calculated?7:3,ShieldDamageHud.TRACKER.total(t.getUUID()),"Sound/equipment order cannot duplicate a hit");
                        equip(mc,t,3);clock.tick(mc);near(calculated?7:3,ShieldDamageHud.TRACKER.total(t.getUUID()),"Repeated equipment is not another hit");
                        near(0,CumulativeDamageTracker.total(t.getUUID()),"Wear/block evidence cannot become health damage");
                    }
                    configure(mc,false,true);fresh(t);t.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);sent(mc,t);
                    var used=shield(1);used.setDamageValue(100);
                    mc.getConnection().handleSetEquipment(new ClientboundSetEquipmentPacket(t.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.OFFHAND,used))));clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(t.getUUID()),"Equipping a used shield cannot count its existing damage as a block");check(DamageHud.visibleHit().isEmpty(),"Used shield equip is not impact evidence");
                    t.setHealth(14);health(mc,t);clock.settle(mc);near(6,CumulativeDamageTracker.total(t.getUUID()),"Body hit during used-shield equip follows health path");

                    configure(mc,false,true);fresh(t);sent(mc,t);sound(mc,t);equip(mc,t,3);clock.settle(mc);
                    var oldOff=t.getOffhandItem().copy();var oldMain=t.getMainHandItem().copy();
                    mc.getConnection().handleSetEquipment(new ClientboundSetEquipmentPacket(t.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.MAINHAND,oldOff),com.mojang.datafixers.util.Pair.of(EquipmentSlot.OFFHAND,oldMain))));
                    near(3,ShieldDamageHud.TRACKER.total(t.getUUID()),"Moving the same shield between hands preserves its generation and sum");
                    sent(mc,t);var wornMain=t.getMainHandItem().copy();wornMain.setDamageValue(7);
                    mc.getConnection().handleSetEquipment(new ClientboundSetEquipmentPacket(t.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.MAINHAND,wornMain))));clock.settle(mc);
                    near(7,ShieldDamageHud.TRACKER.total(t.getUUID()),"Post-swap wear is measured from the preserved baseline");t.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);

                    configure(mc,false,true);fresh(t);t.setItemSlot(EquipmentSlot.MAINHAND,shield(1));sent(mc,t);
                    var captured=DamageHud.HISTORY.entries().stream().filter(e->e.value.target==t).findFirst().orElseThrow().value;
                    mc.getConnection().handleSetEquipment(new ClientboundSetEquipmentPacket(t.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.MAINHAND,t.getMainHandItem().copy()),com.mojang.datafixers.util.Pair.of(EquipmentSlot.OFFHAND,t.getOffhandItem().copy()))));
                    check(captured.currentShieldSlot(EquipmentSlot.MAINHAND)==EquipmentSlot.MAINHAND,"Identical equipment replay is not a hand swap");t.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);

                    configure(mc,false,true);fresh(t);sent(mc,t);sound(mc,t);sent(mc,t);sound(mc,t);equip(mc,t,9);clock.settle(mc);
                    near(9,ShieldDamageHud.TRACKER.total(t.getUUID()),"Coalesced wear is one exact aggregate, not guessed per-swing costs");
                    equip(mc,t,11);near(11,ShieldDamageHud.TRACKER.total(t.getUUID()),"Split measurement updates aggregate once");
                    equip(mc,t,9);equip(mc,t,11);near(11,ShieldDamageHud.TRACKER.total(t.getUUID()),"Replayed lower wear cannot double count");
                    for(int i=0;i<21;i++)clock.tick(mc);check(!ShieldDamageHud.hitVisible(),"Measurement correction cannot extend HUD deadline");
                    equip(mc,t,12);check(!ShieldDamageHud.hitVisible(),"Late measurement cannot revive expired HUD");near(12,ShieldDamageHud.TRACKER.total(t.getUUID()),"Retained tracker can reconcile independently");
                    configure(mc,false,true);fresh(t);sent(mc,t);
                    var block=t.getOffhandItem().get(DataComponents.BLOCKS_ATTACKS).blockSound().orElseThrow();
                    var packet=new ClientboundSoundEntityPacket(block,t.getSoundSource(),t,1,1,987654321);
                    mc.getConnection().handleSoundEntityEvent(packet);mc.getConnection().handleSoundEntityEvent(packet);clock.settle(mc);
                    near(7,ShieldDamageHud.TRACKER.total(t.getUUID()),"Duplicate sound seed contributes once");
                    mc.getConnection().handleEntityEvent(new ClientboundEntityEventPacket(t,(byte)29));equip(mc,t,4);clock.settle(mc);
                    near(4,ShieldDamageHud.TRACKER.total(t.getUUID()),"Status corroborates the existing block");
                    mc.getConnection().handleEntityEvent(new ClientboundEntityEventPacket(t,(byte)30));near(4,ShieldDamageHud.TRACKER.total(t.getUUID()),"Shield disable is not a physical break");

                    for(boolean wearFirst:new boolean[]{false,true}){
                        configure(mc,false,true);fresh(t);sent(mc,t);
                        if(wearFirst){equip(mc,t,3);t.setHealth(18);health(mc,t);}else{t.setHealth(18);health(mc,t);equip(mc,t,3);}
                        clock.settle(mc);near(3,ShieldDamageHud.TRACKER.total(t.getUUID()),"Wear-only partial block retains measured shield amount in both orders");
                        near(2,CumulativeDamageTracker.total(t.getUUID()),"Wear-only partial block reports the observed health loss");
                    }
                    configure(mc,true,true);fresh(t);t.getOffhandItem().set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);sent(mc,t);sound(mc,t);clock.settle(mc);
                    check(ShieldDamageHud.hitVisible(),"Confirmed zero-cost block stays visible");near(0,DamageHud.visibleHitAmount(),"Known unbreakable shield costs zero");
                    check(DamageHud.visibleHit().contains("0.0")&&ShieldDamageHud.trackerText(SylvyesPvPHud.DAMAGE_CONFIG.current()).contains("0.0"),"A quantified zero-cost block remains visible in both normal shield outputs");
                    configure(mc,true,true);fresh(t);t.getOffhandItem().remove(DataComponents.BLOCKS_ATTACKS);t.getOffhandItem().remove(DataComponents.MAX_DAMAGE);t.getOffhandItem().remove(DataComponents.DAMAGE);
                    sent(mc,t);check(DamageHud.visibleHit().isEmpty(),"Missing item components do not prove a block");sound(mc,t);clock.settle(mc);
                    check(ShieldDamageHud.TRACKER.total(t.getUUID())>0&&DamageHud.visibleHit().contains("~"),"A proved block can estimate hidden durability using shield identity");

                    configure(mc,false,true);fresh(t);t.getOffhandItem().setDamageValue(335);sent(mc,t);sound(mc,t);
                    mc.getConnection().handleEntityEvent(new ClientboundEntityEventPacket(t,(byte)48));clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(t.getUUID()),"Physical break closes aggregate ownership");near(1,ShieldDamageHud.TRACKER.amount(),"Final remaining wear remains visible");
                    t.setItemSlot(EquipmentSlot.OFFHAND,shield(1));sent(mc,t);equip(mc,t,4);clock.settle(mc);
                    near(4,ShieldDamageHud.TRACKER.total(t.getUUID()),"Replacement generation starts a fresh aggregate");
                    configure(mc,false,true);fresh(t);sent(mc,t);sound(mc,t);equip(mc,t,4);clock.settle(mc);sent(mc,t);clock.advance(50);health(mc,t);clock.settle(mc);
                    equip(mc,t,5);check(!ShieldDamageHud.hitVisible(),"Old block correction cannot replace newer landed display");
                    mc.level.removeEntity(t.getId(),Entity.RemovalReason.DISCARDED);
                }
            });
        } finally {context.runOnClient(mc->{CombatTestClock.reset(mc);SylvyesPvPHud.DAMAGE_CONFIG.activate(original);});}
    }
}
