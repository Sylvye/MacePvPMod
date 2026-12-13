package dev.sylvyespvphud.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sylvyespvphud.*;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerOutlineModelMixin {
    @Inject(method="getModelTint", at=@At("RETURN"), cancellable=true)
    private void sylvyespvphud$tint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(PlayerOutlineConfig.multiply(cir.getReturnValue(), ((PlayerOutlineState)state).sylvyespvphud$tint()));
    }

    @WrapOperation(method="submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private <S> void sylvyespvphud$light(SubmitNodeCollector collector, Model<? super S> model, S state, PoseStack pose,
            RenderType type, int light, int overlay, int color, TextureAtlasSprite sprite,
            int outline, ModelFeatureRenderer.CrumblingOverlay crumbling, Operation<Void> original) {
        PlayerOutlineRenderer.glowModel(model, state, pose, type, sprite);
        original.call(collector, model, state, pose, type, light, overlay, color, sprite, outline, crumbling);
    }
}
