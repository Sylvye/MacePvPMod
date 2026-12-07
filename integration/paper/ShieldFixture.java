package fixture;

import java.nio.file.*;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.GameType;

/** Ground truth for two ordinary connected clients. Never sends private outcome data. */
public final class ShieldFixture extends JavaPlugin implements Listener {
    ServerPlayer target,attacker;
    int contacts,blocks,healthHits,wear,lastDamage;double minX,maxX;
    String phase="initial";
    final Path command=Path.of("fixture-command.txt"),truth=Path.of("fixture-truth.json");
    @Override public void onEnable(){
        if(!Bukkit.getServer().getIp().equals("127.0.0.1"))throw new IllegalStateException("Private loopback fixture only");
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getScheduler().runTaskTimer(this,()->{
            try{
                if(target==null){
                    var a=Bukkit.getPlayerExact("Player0");var d=Bukkit.getPlayerExact("ShieldDefender");
                    if(a==null||d==null)return;
                    attacker=((CraftPlayer)a).getHandle();target=((CraftPlayer)d).getHandle();
                    for(int x=-5;x<=5;x++)for(int z=-18;z<=10;z++)a.getWorld().getBlockAt(x,63,z).setType(org.bukkit.Material.STONE);
                    attacker.setGameMode(GameType.SURVIVAL);target.setGameMode(GameType.SURVIVAL);
                    attacker.setNoGravity(true);target.setNoGravity(true);target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                    attacker.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(8);configure("initial");
                }
                if(Files.exists(command)){String value=Files.readString(command).trim();Files.delete(command);configure(value);}
                int current=target.getOffhandItem().getDamageValue();
                if(!target.getOffhandItem().isEmpty())wear+=Math.max(0,current-lastDamage);
                else if(lastDamage>0)wear+=Math.max(0,336-lastDamage);
                lastDamage=current;minX=Math.min(minX,target.getX());maxX=Math.max(maxX,target.getX());writeTruth();
            }catch(Exception e){throw new RuntimeException(e);}
        },1,1);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void cancel(EntityDamageByEntityEvent e){if(target!=null&&e.getEntity().getUniqueId().equals(target.getUUID())&&phase.startsWith("cancel"))e.setCancelled(true);}
    @SuppressWarnings("deprecation")
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=false)
    public void damage(EntityDamageByEntityEvent e){
        if(target==null||!e.getEntity().getUniqueId().equals(target.getUUID())||!e.getDamager().getUniqueId().equals(attacker.getUUID()))return;
        contacts++;if(e.isCancelled())return;
        if(e.isApplicable(org.bukkit.event.entity.EntityDamageEvent.DamageModifier.BLOCKING)&&e.getDamage(org.bukkit.event.entity.EntityDamageEvent.DamageModifier.BLOCKING)<0)blocks++;
        if(e.getFinalDamage()>0)healthHits++;
    }
    void configure(String value){
        phase=value;contacts=blocks=healthHits=wear=lastDamage=0;minX=maxX=0;
        target.setInvulnerable(value.startsWith("invulnerable"));target.invulnerableTime=0;target.setHealth(20);target.stopUsingItem();
        target.connection.teleport(0,64,value.startsWith("range")?8:2,value.startsWith("rear")?0:180,0);
        var shield=new ItemStack(Items.SHIELD);
        if(value.startsWith("partial")||value.startsWith("zero")){
            var b=shield.get(DataComponents.BLOCKS_ATTACKS);
            var reductions=value.startsWith("partial")?List.of(new BlocksAttacks.DamageReduction(90,Optional.empty(),0,.5f)):b.damageReductions();
            shield.set(DataComponents.BLOCKS_ATTACKS,new BlocksAttacks(0,b.disableCooldownScale(),reductions,value.startsWith("zero")?new BlocksAttacks.ItemDamageFunction(1000,0,0):b.itemDamage(),b.bypassedBy(),b.blockSound(),b.disableSound()));
        }
        if(value.startsWith("break")){shield.setDamageValue(335);lastDamage=335;}
        target.setItemSlot(EquipmentSlot.OFFHAND,shield);
        attacker.setHealth(20);attacker.fallDistance=0;attacker.setNoGravity(!value.startsWith("smash"));
        attacker.removeEffect(net.minecraft.world.effect.MobEffects.SPEED);
        if(value.startsWith("spearcharge"))attacker.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED,1000,4));
        attacker.connection.teleport(0,value.startsWith("smash")?67.5:64,value.startsWith("spearcharge")?-14:0,0,0);
        attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(value.startsWith("spear")?Items.IRON_SPEAR:Items.MACE));
    }
    void writeTruth() throws Exception{
        var c=io.papermc.paper.configuration.GlobalConfiguration.get();
        String json="{\"phase\":\""+phase+"\",\"connectedClients\":"+Bukkit.getOnlinePlayers().size()+",\"contacts\":"+contacts+",\"blocks\":"+blocks+",\"healthHits\":"+healthHits+",\"wear\":"+wear+",\"damage\":"+target.getOffhandItem().getDamageValue()+",\"health\":"+target.getHealth()+",\"raised\":"+target.isUsingItem()+",\"movement\":"+(maxX-minX)+",\"obfuscation\":"+c.anticheat.obfuscation.items.enableItemObfuscation+",\"suppression\":"+c.unsupportedSettings.skipVanillaDamageTickWhenShieldBlocked+"}";
        Path temp=Path.of("fixture-truth.tmp");Files.writeString(temp,json);Files.move(temp,truth,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
}
