package dev.sylvyespvphud;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import static dev.sylvyespvphud.ShieldDamageSmokeTest.*;

/** Liveness must not depend on any optional incoming packet. */
public final class ShieldPredictionSmokeTest implements FabricClientGameTest {
    static void sent(Minecraft mc,Target target){CombatTestClock.charge(mc);mc.gameMode.attack(mc.player,target);}
    @Override public void runTest(ClientGameTestContext context) {
        var original=new AtomicReference<DamageConfig>();
        try(var world=context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc->{
                original.set(SylvyesPvPHud.DAMAGE_CONFIG.current());DamageHud.tick(mc);
                try(var clock=new CombatTestClock()) {
                    var target=new Target(mc.level);target.setId(2000090);target.setPos(mc.player.position().add(0,0,2));mc.level.addEntity(target);
                    for(boolean calculated:new boolean[]{false,true})for(int delay:new int[]{100,300,800}) {
                        configure(mc,calculated,true);fresh(target);
                        // Ordinary item identity survives complete component/use-flag obfuscation.
                        target.getOffhandItem().remove(DataComponents.BLOCKS_ATTACKS);
                        target.getOffhandItem().remove(DataComponents.MAX_DAMAGE);
                        target.getOffhandItem().remove(DataComponents.DAMAGE);
                        mc.player.fallDistance=3;sent(mc,target);
                        check(ShieldDamageHud.hitVisible()&&DamageHud.visibleHit().contains("~"),"Missing signals/components must immediately produce marked shield estimate");
                        check(ShieldDamageHud.TRACKER.total(target.getUUID())>0,"Unknown durability cannot mean broken shield");
                        double prediction=ShieldDamageHud.TRACKER.total(target.getUUID());
                        clock.advance(delay);DamageHud.tick(mc);
                        near(prediction,ShieldDamageHud.TRACKER.total(target.getUUID()),"No confirmation may cancel prediction");
                        clock.advance(7000);DamageHud.tick(mc);
                        near(prediction,ShieldDamageHud.TRACKER.total(target.getUUID()),"Retention expiry freezes unverified estimate");
                    }
                    configure(mc,true,true);fresh(target);target.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);target.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
                    sent(mc,target);var worn=target.getMainHandItem().copy();worn.setDamageValue(7);
                    mc.getConnection().handleSetEquipment(new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(target.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.MAINHAND,worn))));
                    check(!ShieldDamageHud.hitVisible(),"Opponent weapon wear is not shield evidence");
                    target.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
                    configure(mc,false,true);fresh(target);sent(mc,target);double estimate=ShieldDamageHud.TRACKER.total(target.getUUID());
                    equip(mc,target,2);near(2,ShieldDamageHud.TRACKER.total(target.getUUID()),"Wear replaces prediction");
                    check(!ShieldDamageHud.TRACKER.estimated(),"Measured batch loses estimate marker");
                    equip(mc,target,2);near(2,ShieldDamageHud.TRACKER.total(target.getUUID()),"Duplicate wear ignored");
                    sent(mc,target);check(ShieldDamageHud.TRACKER.estimated(),"Mixed measured/estimated sum stays marked");
                    equip(mc,target,5);near(5,ShieldDamageHud.TRACKER.total(target.getUUID()),"Second batch reconciles once");
                    equip(mc,target,2);equip(mc,target,5);near(5,ShieldDamageHud.TRACKER.total(target.getUUID()),"Reordered stale wear cannot double count");
                    check(estimate>0,"Initial estimate must be nonzero");

                    configure(mc,false,true);fresh(target);sent(mc,target);sent(mc,target);equip(mc,target,9);
                    near(9,ShieldDamageHud.TRACKER.total(target.getUUID()),"Coalesced wear replaces batch subtotal");
                    sound(mc,target);sound(mc,target);near(9,ShieldDamageHud.TRACKER.total(target.getUUID()),"Sounds never add extra contributions");
                    mc.getConnection().handleEntityEvent(new ClientboundEntityEventPacket(target,(byte)29));
                    mc.getConnection().handleEntityEvent(new ClientboundEntityEventPacket(target,(byte)30));
                    near(9,ShieldDamageHud.TRACKER.total(target.getUUID()),"Legacy disable is not item breakage");

                    configure(mc,false,true);fresh(target);sent(mc,target);sent(mc,target);equip(mc,target,9);health(mc,target);clock.settle(mc);
                    near(9,ShieldDamageHud.TRACKER.total(target.getUUID()),"Owned health cannot erase exact coalesced shield wear");
                    check(CumulativeDamageTracker.total(target.getUUID())>0,"Measured block plus owned health supports partial outcomes");
                    configure(mc,true,true);fresh(target);sent(mc,target);DamageHud.playerDied(target.getUUID());target.setHealth(20);target.setYHeadRot(0);sent(mc,target);
                    check(!ShieldDamageHud.hitVisible(),"Death clears the previous life’s front-facing pose history");
                    configure(mc,true,true);fresh(target);target.setYHeadRot(0);sent(mc,target);clock.advance(1001);sound(mc,target);
                    check(!ShieldDamageHud.hitVisible(),"Late proof of an unpredicted contact cannot restart an expired hit deadline");
                    configure(mc,true,true);fresh(target);target.setYHeadRot(0);sent(mc,target);
                    check(!ShieldDamageHud.hitVisible(),"Clearly rear contact excluded");
                    target.setYHeadRot(180);ShieldPoses.sample(target);clock.advance(100);target.setYHeadRot(0);sent(mc,target);
                    check(ShieldDamageHud.hitVisible(),"Recent front pose permits a rapid turn");
                    configure(mc,true,true);fresh(target);sent(mc,target);double saved=ShieldDamageHud.TRACKER.total(target.getUUID());
                    ShieldDamageHud.otherAttacker(target.getId());near(saved,ShieldDamageHud.TRACKER.total(target.getUUID()),"Other attackers never wipe prediction");
                    configure(mc,true,true);fresh(target);sent(mc,target);health(mc,target);sound(mc,target);clock.settle(mc);
                    near(0,ShieldDamageHud.TRACKER.total(target.getUUID()),"Attributed health hit retracts provisional shield amount");
                    check(CumulativeDamageTracker.total(target.getUUID())>0,"Attributed health hit follows normal health path");
                    configure(mc,true,true);fresh(target);
                    var b=target.getOffhandItem().get(DataComponents.BLOCKS_ATTACKS);
                    target.getOffhandItem().set(DataComponents.BLOCKS_ATTACKS,new BlocksAttacks(0,b.disableCooldownScale(),b.damageReductions(),new BlocksAttacks.ItemDamageFunction(1000,0,0),b.bypassedBy(),b.blockSound(),b.disableSound()));
                    sent(mc,target);check(ShieldDamageHud.hitVisible(),"Zero-cost block still visible");near(0,DamageHud.visibleHitAmount(),"Zero-cost amount");
                    configure(mc,true,true);fresh(target);target.getOffhandItem().set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
                    sent(mc,target);check(ShieldDamageHud.hitVisible(),"Visible unbreakable shield still gives feedback");near(0,DamageHud.visibleHitAmount(),"Visible unbreakable shield costs zero");
                    configure(mc,true,true);fresh(target);mc.player.setYRot(0);mc.player.setYHeadRot(0);mc.player.setXRot(0);
                    mc.player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SPEAR));
                    mc.gameMode.piercingAttack(mc.player.getMainHandItem().get(DataComponents.PIERCING_WEAPON));
                    check(ShieldDamageHud.hitVisible(),"Actual transmitted spear jab predicts immediately");
                    check(DamageHud.HISTORY.entries().stream().filter(e->e.value.target==target).count()==1,"One outgoing jab has one attack ID per contact");
                    configure(mc,true,true);fresh(target);
                    var g=new com.google.gson.Gson();var enabled=g.toJsonTree(SylvyesPvPHud.DAMAGE_CONFIG.current()).getAsJsonObject();enabled.addProperty("swordAxeEnabled",true);
                    SylvyesPvPHud.DAMAGE_CONFIG.activate(g.fromJson(enabled,DamageConfig.class));mc.player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.NETHERITE_SWORD));
                    sent(mc,target);check(ShieldDamageHud.hitVisible(),"Enabled ordinary melee weapon uses same shield path");
                    mc.level.removeEntity(target.getId(),Entity.RemovalReason.DISCARDED);CombatTestClock.reset(mc);
                }
            });
            context.runOnClient(mc->{
                configure(mc,false,true);var target=new Target(mc.level);target.setId(2000091);target.setPos(mc.player.position().add(0,0,2));mc.level.addEntity(target);fresh(target);
                sent(mc,target);mc.gui.setScreen(null);
            });
            context.waitTick();context.takeScreenshot("shield-estimate-no-confirmation");
            context.runOnClient(mc->check(ShieldDebug.status().contains("render=hit=true, tracker=true"),"Both HUD outputs must reach rendering"));
        } finally {context.runOnClient(mc->{CombatTestClock.reset(mc);if(original.get()!=null)SylvyesPvPHud.DAMAGE_CONFIG.activate(original.get());});}
    }
}
