package dev.sylvyespvphud.mixin;

import dev.sylvyespvphud.PlayerOutlineState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class PlayerOutlineStateMixin implements PlayerOutlineState {
    @Unique private int sylvyespvphud$outline;
    public int sylvyespvphud$outline() { return sylvyespvphud$outline; }
    public void sylvyespvphud$outline(int color) { sylvyespvphud$outline = color; }
    @Unique private int sylvyespvphud$tint = -1;
    public int sylvyespvphud$tint() { return sylvyespvphud$tint; }
    public void sylvyespvphud$tint(int color) { sylvyespvphud$tint = color; }
    @Unique private int sylvyespvphud$glow;
    public int sylvyespvphud$glow() { return sylvyespvphud$glow; }
    public void sylvyespvphud$glow(int value) { sylvyespvphud$glow = value; }
}
