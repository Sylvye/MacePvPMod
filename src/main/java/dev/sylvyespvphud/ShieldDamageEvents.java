package dev.sylvyespvphud;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Client-thread entry points for the packet mixin. */
public final class ShieldDamageEvents {
    public static void sound(ClientboundSoundPacket packet) {
        ShieldDamageHud.blockSound(packet.getSound(), new Vec3(packet.getX(),packet.getY(),packet.getZ()), null,packet.getSeed());
    }
    public static void sound(ClientboundSoundEntityPacket packet) {
        ShieldDamageHud.blockSound(packet.getSound(), null, packet.getId(),packet.getSeed());
    }
    public static void equipment(ClientboundSetEquipmentPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(packet.getEntity()) instanceof LivingEntity target)) return;
        var main=packet.getSlots().stream().filter(p->p.getFirst()==net.minecraft.world.entity.EquipmentSlot.MAINHAND).findFirst();
        var off=packet.getSlots().stream().filter(p->p.getFirst()==net.minecraft.world.entity.EquipmentSlot.OFFHAND).findFirst();
        if(main.isPresent()&&off.isPresent()
                &&(!net.minecraft.world.item.ItemStack.matches(main.get().getSecond(),target.getMainHandItem())||!net.minecraft.world.item.ItemStack.matches(off.get().getSecond(),target.getOffhandItem()))
                &&net.minecraft.world.item.ItemStack.matches(main.get().getSecond(),target.getOffhandItem())
                &&net.minecraft.world.item.ItemStack.matches(off.get().getSecond(),target.getMainHandItem())){
            ShieldDamageHud.swapped(target);return;
        }
        for (var update : packet.getSlots())
            ShieldDamageHud.equipment(target,update.getFirst(),target.getItemBySlot(update.getFirst()),update.getSecond());
    }
    private ShieldDamageEvents() {}
}
