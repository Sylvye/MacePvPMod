package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.ShieldPacketFaults;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ClientPacketListener.class,priority=2000)
public abstract class ShieldFaultMixin {
    @Inject(method="handleSetEquipment",at=@At("HEAD"),cancellable=true)
    private void wear(ClientboundSetEquipmentPacket p,CallbackInfo ci){if(p.getEntity()==ShieldPacketFaults.target&&ShieldPacketFaults.intercept(p))ci.cancel();}
    @Inject(method="handleSoundEvent",at=@At("HEAD"),cancellable=true)
    private void sound(ClientboundSoundPacket p,CallbackInfo ci){if(ShieldPacketFaults.target>=0&&p.getSound().value().location().toString().contains("shield")&&ShieldPacketFaults.intercept(p))ci.cancel();}
    @Inject(method="handleSoundEntityEvent",at=@At("HEAD"),cancellable=true)
    private void soundEntity(ClientboundSoundEntityPacket p,CallbackInfo ci){if(p.getId()==ShieldPacketFaults.target&&ShieldPacketFaults.intercept(p))ci.cancel();}
    @Inject(method="handleEntityEvent",at=@At("HEAD"),cancellable=true)
    private void status(ClientboundEntityEventPacket p,CallbackInfo ci){if(ShieldPacketFaults.target>=0&&(p.getEventId()==29||p.getEventId()==30)&&ShieldPacketFaults.intercept(p))ci.cancel();}
    @Inject(method="handleSetEntityData",at=@At("HEAD"),cancellable=true)
    private void use(ClientboundSetEntityDataPacket p,CallbackInfo ci){if(p.id()==ShieldPacketFaults.target&&ShieldPacketFaults.hideUse)ci.cancel();}
}
