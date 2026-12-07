package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.*;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerOutlineModelMixin {
    @Inject(method="getModelTint", at=@At("RETURN"), cancellable=true)
    private void sylvyespvphud$tint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(PlayerOutlineConfig.multiply(cir.getReturnValue(), ((PlayerOutlineState)state).sylvyespvphud$tint()));
    }
}
