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
        var list = state.isInvisible ? null : PlayerOutlines.listFor(entity);
        var config = PlayerOutlines.config();
        PlayerOutlines.style(state, config, list == null ? null : list.displayColor(config.color()));
    }
}
