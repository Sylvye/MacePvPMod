package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.PlayerOutlineRenderer;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
public abstract class PlayerOutlineReloadMixin {
    @Inject(method="apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",at=@At("HEAD"))
    private void sylvyespvphud$reload(CallbackInfo ci) { PlayerOutlineRenderer.reset(); }
}
