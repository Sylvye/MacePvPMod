package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.*;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class PlayerOutlineExtractMixin {
    @Inject(method="extractRenderState", at=@At("TAIL"))
    private void sylvyespvphud$extract(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        ((PlayerOutlineState)state).sylvyespvphud$tint(PlayerOutlines.tint(entity));
        ((PlayerOutlineState)state).sylvyespvphud$outline(
                PlayerOutlines.outline(entity) && !state.appearsGlowing() && !state.isInvisible
                        ? 0xff000000 | PlayerOutlines.config().color() : 0);
    }
}
