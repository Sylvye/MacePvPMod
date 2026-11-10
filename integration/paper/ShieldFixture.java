package fixture;

import java.nio.file.*;
import java.util.*;
import com.mojang.authlib.GameProfile;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.plugin.java.JavaPlugin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.GameType;

/** Disposable loopback opponent. Ground truth is written to disk, never sent to the HUD. */
public final class ShieldFixture extends JavaPlugin {
    ServerPlayer target,attacker;
    int contacts,blocks,healthHits,wear,ticks;
    String phase="initial";
    final Path command=Path.of("fixture-command.txt"),truth=Path.of("fixture-truth.json");
    @Override public void onEnable() {
        if(!Bukkit.getServer().getIp().equals("127.0.0.1"))throw new IllegalStateException("Fixture requires private loopback server");
        Bukkit.getScheduler().runTaskTimer(this,()->{
            try {
                if(attacker==null&&!Bukkit.getOnlinePlayers().isEmpty())setup();
                if(target==null)return;
                ticks++;
                if(phase.startsWith("movement"))target.setPos(Math.sin(ticks*.2)*.35,64,2);
                if(Files.exists(command)){
                    String value=Files.readString(command).trim();Files.delete(command);configure(value);
                }
                writeTruth();
            }catch(Exception e){throw new RuntimeException(e);}
        },1,1);
    }
    void setup() {
        var server=((CraftServer)Bukkit.getServer()).getServer();
        attacker=((CraftPlayer)Bukkit.getOnlinePlayers().iterator().next()).getHandle();
        attacker.setGameMode(GameType.SURVIVAL);attacker.setNoGravity(true);
        for(int x=-4;x<=4;x++)for(int z=-4;z<=6;z++)attacker.getBukkitEntity().getWorld().getBlockAt(x,63,z).setType(org.bukkit.Material.STONE);
        attacker.connection.teleport(0,64,0,0,0);
        attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.MACE));
        attacker.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(8);
        var profile=new GameProfile(UUID.nameUUIDFromBytes("PaperShieldFixture".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"PaperShield");
        target=new ServerPlayer(server,server.overworld(),profile,ClientInformation.createDefault()) {
            @Override public void tick(){super.doTick();}
            @Override public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel level,net.minecraft.world.damagesource.DamageSource source){return false;}
            @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel level,net.minecraft.world.damagesource.DamageSource source,float amount) {
                contacts++;float hp=getHealth();int before=getOffhandItem().getDamageValue();
                boolean result=super.hurtServer(level,source,amount);
                int delta=getOffhandItem().isEmpty()?Math.max(0,336-before):Math.max(0,getOffhandItem().getDamageValue()-before);
                wear+=delta;if(delta>0)blocks++;if(getHealth()<hp)healthHits++;
                return result;
            }
        };
        target.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),target,CommonListenerCookie.createInitial(profile,false));
        target.setPos(0,64,2);target.setNoGravity(true);target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        attacker.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(target)));
        server.overworld().addNewPlayer(target);configure("initial");
    }
    void configure(String value) {
        phase=value;contacts=blocks=healthHits=wear=0;
        target.invulnerableTime=0;target.setHealth(20);target.stopUsingItem();
        target.setPos(0,64,2);target.setYRot(value.startsWith("rear")?0:180);target.setYHeadRot(target.getYRot());
        var shield=new ItemStack(Items.SHIELD);
        if(value.startsWith("partial")||value.startsWith("zero")) {
            var b=shield.get(DataComponents.BLOCKS_ATTACKS);
            var reductions=value.startsWith("partial")?List.of(new BlocksAttacks.DamageReduction(90,Optional.empty(),0,.5f)):b.damageReductions();
            var itemDamage=value.startsWith("zero")?new BlocksAttacks.ItemDamageFunction(1000,0,0):b.itemDamage();
            shield.set(DataComponents.BLOCKS_ATTACKS,new BlocksAttacks(0,b.disableCooldownScale(),reductions,itemDamage,b.bypassedBy(),b.blockSound(),b.disableSound()));
        }
        if(value.startsWith("break"))shield.setDamageValue(shield.getMaxDamage()-1);
        target.setItemSlot(EquipmentSlot.OFFHAND,shield);
        if(!value.startsWith("idle"))target.startUsingItem(InteractionHand.OFF_HAND);
        attacker.setHealth(20);attacker.fallDistance=0;attacker.setNoGravity(!value.startsWith("smash"));
        attacker.connection.teleport(0,value.startsWith("smash")?67.5:64,0,0,0);
        attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.MACE));
    }
    void writeTruth() throws Exception {
        var config=io.papermc.paper.configuration.GlobalConfiguration.get();
        String json="{\"phase\":\""+phase+"\",\"contacts\":"+contacts+",\"blocks\":"+blocks+",\"healthHits\":"+healthHits+",\"wear\":"+wear+",\"damage\":"+target.getOffhandItem().getDamageValue()+",\"health\":"+target.getHealth()+",\"obfuscation\":"+config.anticheat.obfuscation.items.enableItemObfuscation+",\"suppression\":"+config.unsupportedSettings.skipVanillaDamageTickWhenShieldBlocked+"}";
        Path temp=Path.of("fixture-truth.tmp");Files.writeString(temp,json);Files.move(temp,truth,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
}
