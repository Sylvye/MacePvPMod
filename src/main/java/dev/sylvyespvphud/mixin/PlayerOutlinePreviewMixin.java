package dev.sylvyespvphud.mixin;

import com.mojang.blaze3d.textures.GpuTexture;
import dev.sylvyespvphud.PlayerOutlinePreview;
import dev.sylvyespvphud.PlayerOutlineRenderer;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PictureInPictureRenderer.class)
public abstract class PlayerOutlinePreviewMixin {
    @ModifyArg(method="prepareTexturesAndProjection", at=@At(value="INVOKE", ordinal=1,
            target="Lcom/mojang/blaze3d/systems/GpuDevice;createTexture(Ljava/util/function/Supplier;ILcom/mojang/blaze3d/GpuFormat;IIII)Lcom/mojang/blaze3d/textures/GpuTexture;"), index=1)
    private int sylvyespvphud$copyableDepth(int usage) {
        return (Object)this instanceof GuiEntityRenderer ? usage | GpuTexture.USAGE_COPY_SRC : usage;
    }

    @Unique
    private static int sylvyespvphud$previewRadius(PictureInPictureRenderState state) {
        return state instanceof GuiEntityRenderState entity && entity.renderState() instanceof PlayerOutlinePreview.Sample sample
                ? sample.outlineRadius : 0;
    }

    @Inject(method="prepare", at=@At(value="INVOKE", target="Lnet/minecraft/client/gui/render/pip/PictureInPictureRenderer;renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/PictureInPictureRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void sylvyespvphud$begin(PictureInPictureRenderState state, GuiRenderState gui, FeatureRenderDispatcher dispatcher, int scale, CallbackInfo ci) {
        int radius = sylvyespvphud$previewRadius(state);
        if (radius > 0) PlayerOutlineRenderer.beginPreview(radius);
    }

    @Inject(method="prepare", at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderAllFeatures(Lnet/minecraft/client/renderer/SubmitNodeStorage;)V", shift=At.Shift.AFTER))
    private void sylvyespvphud$finish(PictureInPictureRenderState state, GuiRenderState gui, FeatureRenderDispatcher dispatcher, int scale, CallbackInfo ci) {
        if (sylvyespvphud$previewRadius(state) > 0) PlayerOutlineRenderer.renderPreview();
    }
}
