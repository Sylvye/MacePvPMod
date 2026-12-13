package dev.sylvyespvphud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class PlayerOutlinePreview extends AbstractWidget {
    private final SettingsSession draft;
    private java.util.UUID listId;

    PlayerOutlinePreview(int width, SettingsSession draft, java.util.UUID listId) {
        super(0, 0, width, 84, Component.literal("Player appearance comparison"));
        this.draft = draft;
        this.listId = listId;
        active = false;
    }

    void previewList(java.util.UUID id) { listId = id; }

    public static final class Sample extends AvatarRenderState {
        public final int outlineRadius;

        Sample(int outlineRadius) {
            this.outlineRadius = outlineRadius;
            skin = DefaultPlayerSkin.getDefaultSkin();
            scale = 1;
            ageScale = 1;
            boundingBoxHeight = 1.8f;
            lightCoords = LightCoordsUtil.FULL_BRIGHT;
            showHat = showJacket = showLeftPants = showRightPants = showLeftSleeve = showRightSleeve = true;
            // Minecraft binds item components when its registries load for the first world.
            if (Items.IRON_CHESTPLATE.builtInRegistryHolder().areComponentsBound()) {
                chestEquipment = new ItemStack(Items.IRON_CHESTPLATE);
            }
        }
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int left = getX(), top = getY(), half = getWidth() / 2;
        var font = Minecraft.getInstance().font;
        g.fill(left, top, left + getWidth(), top + getHeight(), 0xff19212b);
        g.fill(left + half, top + 4, left + half + 1, top + getHeight() - 4, 0xff303a46);
        g.centeredText(font, Component.literal("Unmodified"), left + half / 2, top + 5, 0xffc4ccd5);
        g.centeredText(font, Component.literal("Highlighted"), left + half + half / 2, top + 5, 0xffc4ccd5);

        var config = draft.playerOutlines;
        var list = PlayerOutlines.WHITELIST.list(listId);
        int color = list == null ? config.color() : list.displayColor(config.color());
        float scale = 30;
        int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        var highlighted = new Sample(config.outlineRadius(1.8 * scale * guiScale));
        PlayerOutlines.style(highlighted, config, color);
        draw(g, new Sample(0), scale, left, top, half);
        draw(g, highlighted, scale, left + half + 1, top, half - 1);
    }

    private void draw(GuiGraphicsExtractor g, Sample state, float scale, int x, int top, int width) {
        var rotation = new Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.PI + .35f);
        g.entity(state, scale, new Vector3f(0, .9f, 0), rotation, null,
                x + 3, top + 14, x + width - 3, top + getHeight() - 2);
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
