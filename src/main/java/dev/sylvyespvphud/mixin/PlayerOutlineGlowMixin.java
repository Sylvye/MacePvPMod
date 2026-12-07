package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.PlayerOutlines;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class PlayerOutlineGlowMixin {
    @Inject(method="shouldEntityAppearGlowing", at=@At("RETURN"), cancellable=true)
    private void sylvyespvphud$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && PlayerOutlines.glow(entity)) cir.setReturnValue(true);
    }
}
