package dev.sylvyespvphud.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sylvyespvphud.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public abstract class ItemHighlightDroppedMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V", at=@At("TAIL"))
    private void sylvyespvphud$extract(ItemEntity entity, ItemEntityRenderState state, float partialTick, CallbackInfo ci) {
        var entry = ItemHighlights.entry(entity.getItem());
        var config = ItemHighlights.config();
        ((DroppedItemState)state).sylvyespvphud$itemScale(config.scale(entry));
        ((PlayerOutlineState)state).sylvyespvphud$outline(!state.appearsGlowing() && !state.isInvisible ? config.outlineColor(entry) : 0);
    }

    @WrapOperation(method="submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/entity/ItemEntityRenderer;submitMultipleFromCount(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/ItemClusterRenderState;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/phys/AABB;)V"))
    private void sylvyespvphud$scale(PoseStack pose, SubmitNodeCollector collector, int light, ItemClusterRenderState state,
                                    RandomSource random, AABB bounds, Operation<Void> original) {
        float scale = ((DroppedItemState)state).sylvyespvphud$itemScale();
        pose.pushPose();
        try {
            // Keep the bottom of the model at its vanilla bob height as it grows.
            pose.translate(0, bounds.minY * (1 - scale), 0);
            pose.scale(scale, scale, scale);
            original.call(pose, collector, light, state, random, bounds);
        } finally { pose.popPose(); }
    }
}
