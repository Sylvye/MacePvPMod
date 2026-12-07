package dev.sylvyespvphud;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

/** The read-only part of LivingEntity.applyItemBlocking, captured before the server response. */
final class ShieldDamageCalculator {
    private ShieldDamageCalculator() {}

    record Snapshot(BlocksAttacks blocking, DamageSource source, double angle, ItemStack shield, boolean player,
                    net.minecraft.world.entity.EquipmentSlot slot, boolean active) {
        static final Snapshot NONE = new Snapshot(null, null, 0, ItemStack.EMPTY, false, net.minecraft.world.entity.EquipmentSlot.OFFHAND, false);

        /** Formula snapshot for an observation that supplies definite block evidence. */
        Snapshot confirmed() {
            return new Snapshot(blocking,source,active && remaining(10)<10 ? angle : 0,shield,player,slot,true);
        }

        Snapshot inSlot(net.minecraft.world.entity.EquipmentSlot slot){return new Snapshot(blocking,source,angle,shield,player,slot,active);}
        Snapshot frontal(){return new Snapshot(blocking,source,0,shield,player,slot,true);}
        double blockingAngle(){return blocking.damageReductions().stream().mapToDouble(BlocksAttacks.DamageReduction::horizontalBlockingAngle).max().orElse(90);}
        double durability(double damage, boolean useGear) {
            if (!Double.isFinite(damage) || damage <= 0 || blocking == null || !player || shield.has(DataComponents.UNBREAKABLE)) return 0;
            double blocked = damage - remaining(damage);
            if (blocked <= 0) return 0;
            int cost = blocking.itemDamage().apply((float) blocked);
            int unbreaking = useGear ? MaceDamageCalculator.enchantmentLevel(shield, Enchantments.UNBREAKING) : 0;
            int maximum=shield.getMaxDamage();
            if(maximum<=0&&shield.is(net.minecraft.world.item.Items.SHIELD))maximum=new ItemStack(net.minecraft.world.item.Items.SHIELD).getMaxDamage();
            return Math.max(0,Math.min(Math.max(0,maximum-shield.getDamageValue()),expectedDurability(cost, unbreaking)));
        }

        double remaining(double damage) {
            if (!active || blocking == null || damage <= 0) return damage;
            float incoming = (float) damage;
            float blocked = blocking.resolveBlockedDamage(source, incoming, angle);
            return blocked >= incoming ? 0 : Math.max(0, damage - blocked);
        }
    }

    static double expectedDurability(int cost, int unbreaking) {
        return Math.max(0, cost) / (1.0 + Math.max(0, unbreaking));
    }

    static Snapshot capture(LivingEntity target, DamageSource source) {
        var item=target.getItemBlockingWith();
        return item==null?Snapshot.NONE:snapshot(target,source,item,target.getUsedItemHand().asEquipmentSlot(),true);
    }

    static java.util.List<Snapshot> potential(LivingEntity target, DamageSource source) {
        var result=new java.util.ArrayList<Snapshot>();
        var active=target.getItemBlockingWith();
        for(var slot:java.util.List.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND,net.minecraft.world.entity.EquipmentSlot.OFFHAND)) {
            var item=target.getItemBySlot(slot);
            var snapshot=snapshot(target,source,item,slot,item==active);
            if(snapshot.blocking()!=null)result.add(snapshot);
        }
        return java.util.List.copyOf(result);
    }

    private static Snapshot snapshot(LivingEntity target,DamageSource source,ItemStack item,
                                     net.minecraft.world.entity.EquipmentSlot slot,boolean active) {
        var blocking=item.get(DataComponents.BLOCKS_ATTACKS);
        if(blocking==null&&item.is(net.minecraft.world.item.Items.SHIELD))blocking=new ItemStack(net.minecraft.world.item.Items.SHIELD).get(DataComponents.BLOCKS_ATTACKS);
        if(blocking==null||blocking.bypassedBy().map(types->types.contains(source.typeHolder())).orElse(false))return Snapshot.NONE;
        Vec3 origin=source.getSourcePosition();
        double angle=Double.NaN;
        if(origin!=null) {
            Vec3 offset=origin.subtract(target.position());
            Vec3 direction=new Vec3(offset.x,0,offset.z).normalize();
            Vec3 facing=target.calculateViewVector(0,target.getYHeadRot());
            angle=Math.acos(Math.clamp(direction.dot(facing),-1,1));
        }
        return new Snapshot(blocking,source,angle,item.copy(),target instanceof Player,slot,active);
    }
}
