package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.DroppedItemState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public abstract class ItemHighlightStateMixin implements DroppedItemState {
    @Unique private float sylvyespvphud$itemScale = 1;
    public float sylvyespvphud$itemScale() { return sylvyespvphud$itemScale; }
    public void sylvyespvphud$itemScale(float scale) { sylvyespvphud$itemScale = scale; }
}
