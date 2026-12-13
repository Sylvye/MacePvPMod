package dev.sylvyespvphud.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.sylvyespvphud.*;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(EquipmentLayerRenderer.class)
public abstract class PlayerOutlineArmorMixin {
    @Redirect(method="renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private <S> void sylvyespvphud$armor(OrderedSubmitNodeCollector collector, Model<? super S> model, S state,
            PoseStack pose, RenderType type, int light, int overlay, int color, TextureAtlasSprite sprite,
            int outline, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        if (state instanceof PlayerOutlineState highlight) {
            color = PlayerOutlineConfig.multiply(color, highlight.sylvyespvphud$tint());
        }
        PlayerOutlineRenderer.glowModel(model, state, pose, type, sprite);
        collector.submitModel(model, state, pose, type, light, overlay, color, sprite, outline, crumbling);
    }
}
