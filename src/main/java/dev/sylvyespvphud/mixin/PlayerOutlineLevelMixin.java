package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.PlayerOutlineRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class PlayerOutlineLevelMixin {
    @Inject(method="render",at=@At("HEAD"))
    private void sylvyespvphud$begin(CallbackInfo ci) { PlayerOutlineRenderer.beginFrame(); }
    @Inject(method="render",at=@At(value="INVOKE",target="Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;"))
    private void sylvyespvphud$render(CallbackInfo ci) { PlayerOutlineRenderer.render(); }
    @Inject(method={"close","resize"},at=@At("HEAD"))
    private void sylvyespvphud$release(CallbackInfo ci) { PlayerOutlineRenderer.reset(); }
}
