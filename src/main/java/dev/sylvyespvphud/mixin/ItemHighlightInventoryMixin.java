package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.ItemHighlights;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ItemHighlightInventoryMixin {
    @Inject(method="extractSlot", at=@At("HEAD"))
    private void sylvyespvphud$background(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (!slot.isActive()) return;
        int color = ItemHighlights.slotColor(slot.getItem());
        if ((color >>> 24) != 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
    }
}
