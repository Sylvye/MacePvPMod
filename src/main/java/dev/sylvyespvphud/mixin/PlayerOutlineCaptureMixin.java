package dev.sylvyespvphud.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sylvyespvphud.PlayerOutlineRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public abstract class PlayerOutlineCaptureMixin {
    @WrapOperation(method="submit",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void sylvyespvphud$capture(EntityRenderer<?, ?> renderer, EntityRenderState state, PoseStack pose,
            SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original) {
        int previous = PlayerOutlineRenderer.push(state, camera);
        try { original.call(renderer, state, pose, collector, camera); }
        finally { PlayerOutlineRenderer.pop(previous); }
    }
}
