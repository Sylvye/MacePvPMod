package dev.sylvyespvphud.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.sylvyespvphud.PlayerOutlineRenderer;
import java.util.List;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SubmitNodeCollection.class)
public abstract class PlayerOutlineSubmitMixin {
    @Inject(method="submitModel",at=@At("HEAD"))
    private <S> void sylvyespvphud$model(Model<? super S> model, S state, PoseStack pose, RenderType type, int light,
            int overlay, int color, TextureAtlasSprite sprite, int outline, ModelFeatureRenderer.CrumblingOverlay crumbling, CallbackInfo ci) {
        PlayerOutlineRenderer.model(model, state, pose, type, sprite);
    }
    @Inject(method="submitItem",at=@At("HEAD"))
    private void sylvyespvphud$item(PoseStack pose, ItemDisplayContext display, int light, int overlay, int outline,
            int[] tints, List<BakedQuad> quads, ItemStackRenderState.FoilType foil, CallbackInfo ci) {
        PlayerOutlineRenderer.item(pose, quads);
    }
    @Inject(method="submitBlockModel",at=@At("HEAD"))
    private void sylvyespvphud$block(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints,
            int light, int overlay, int outline, CallbackInfo ci) {
        PlayerOutlineRenderer.block(pose, type, parts);
    }
}
