package dev.sylvyespvphud;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;

/** Delayed and contradictory evidence through the actual client packet hooks. */
public final class ShieldDamageSmokeTest implements FabricClientGameTest {
    private static long soundSequence;
    static final class Target extends RemotePlayer {
        Target(net.minecraft.client.multiplayer.ClientLevel level){super(level,new GameProfile(UUID.randomUUID(),"LagShield"));}
        @Override public void startUsingItem(InteractionHand hand){setLivingEntityFlag(2,hand==InteractionHand.OFF_HAND);setLivingEntityFlag(1,true);}
        @Override public void stopUsingItem(){super.stopUsingItem();setLivingEntityFlag(1,false);}
    }
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void near(double expected,double actual,String message){check(Math.abs(expected-actual)<.001,message+": expected "+expected+", got "+actual);}
    static ItemStack shield(float factor) {
        var item=new ItemStack(Items.SHIELD);var b=item.get(DataComponents.BLOCKS_ATTACKS);
        item.set(DataComponents.BLOCKS_ATTACKS,new BlocksAttacks(0,b.disableCooldownScale(),List.of(new BlocksAttacks.DamageReduction(90,Optional.empty(),0,factor)),b.itemDamage(),b.bypassedBy(),b.blockSound(),b.disableSound()));
        return item;
    }
    static void configure(Minecraft mc,boolean calculated,boolean displays) {
        CombatTestClock.reset(mc);var gson=new com.google.gson.Gson();var json=gson.toJsonTree(DamageConfig.defaults()).getAsJsonObject();
        json.addProperty("calculatedDamage",calculated);json.addProperty("shieldTrackerEnabled",displays);json.addProperty("hitShieldEnabled",displays);
        mc.player.fallDistance=0;json.addProperty("trackerEnabled",true);json.addProperty("hitSeconds",1);json.addProperty("trackerSeconds",10);
        SylvyesPvPHud.DAMAGE_CONFIG.activate(gson.fromJson(json,DamageConfig.class));
    }
    static void equip(Minecraft mc,Target target,int damage) {
        var next=target.getOffhandItem().copy();next.setDamageValue(damage);
        mc.getConnection().handleSetEquipment(new ClientboundSetEquipmentPacket(target.getId(),List.of(com.mojang.datafixers.util.Pair.of(EquipmentSlot.OFFHAND,next))));
    }
    static void sound(Minecraft mc,Target target) {
        var component=target.getOffhandItem().get(DataComponents.BLOCKS_ATTACKS);
        if(component==null)component=new ItemStack(Items.SHIELD).get(DataComponents.BLOCKS_ATTACKS);
        var sound=component.blockSound().orElseThrow();
        mc.getConnection().handleSoundEvent(new ClientboundSoundPacket(sound,target.getSoundSource(),target.getX(),target.getY(),target.getZ(),1,1,++soundSequence));
    }
    static void health(Minecraft mc,Target target) {
        mc.getConnection().handleDamageEvent(new ClientboundDamageEventPacket(target,mc.player.getMainHandItem().getDamageSource(mc.player)));
    }
    static void fresh(Target target) {
        target.stopUsingItem();target.setHealth(20);target.setItemSlot(EquipmentSlot.OFFHAND,shield(1));target.setYHeadRot(180);
    }
    static void sent(Minecraft mc,Target target){CombatTestClock.charge(mc);mc.gameMode.attack(mc.player,target);}
    @Override public void runTest(ClientGameTestContext context) {
        ShieldRegistrationSmokeTest.basic(context);
    }
}
