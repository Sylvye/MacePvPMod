package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.DamageHud;
import dev.sylvyespvphud.ShieldDebug;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The vanilla send is reached after attack callbacks, before local combat resets the snapshot. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class AttackPacketMixin {
    @Inject(method="send",at=@At("HEAD"))
    private void sylvyespvphud$sentAttack(Packet<?> packet,CallbackInfo ci) {
        var mc=Minecraft.getInstance();
        if(!mc.isSameThread()||mc.level==null||mc.player==null||mc.getConnection()!=(Object)this)return;
        if(packet instanceof ServerboundAttackPacket attack) {
            ShieldDebug.transmitted("melee",attack.entityId());DamageHud.attacked(mc.level.getEntity(attack.entityId()));
        } else if(packet instanceof ServerboundPlayerActionPacket action&&action.getAction()==ServerboundPlayerActionPacket.Action.STAB) {
            var piercing=mc.player.getMainHandItem().get(DataComponents.PIERCING_WEAPON);
            if(piercing!=null){ShieldDebug.transmitted("spear jab",-1);DamageHud.spearJab(piercing);}
        }
    }
}
