package dev.sylvyespvphud;

import java.awt.Color;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class ColorPickerScreen extends Screen {
    private final Screen parent;
    private final IntConsumer apply;
    private final List<Integer> palette;
    private float hue, saturation, brightness;
    private int left, top, side;
    private HueSlider hueSlider;
    private boolean syncing;
    private EditBox hex;
    private Button done;

    ColorPickerScreen(Screen parent, int color, IntConsumer apply) { this(parent, color, List.of(), apply); }
    ColorPickerScreen(Screen parent, int color, List<Integer> palette, IntConsumer apply) {
        super(Component.literal("Choose color"));
        this.parent = parent; this.apply = apply; this.palette = palette.stream().distinct().toList();
        setColor(color);
    }
    private void setColor(int color) {
        float[] hsb = Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        hue = hsb[0]; saturation = hsb[1]; brightness = hsb[2];
    }
    private int color() { return Color.HSBtoRGB(hue, saturation, brightness) & 0xffffff; }
    @Override protected void init() {
        side = Math.max(50, Math.min(150, height - 180)); left = width / 2 - side / 2; top = 30;
        addRenderableWidget(new SaturationPicker());
        hueSlider = new HueSlider(); hueSlider.setPosition(left, top + side + 5); addRenderableWidget(hueSlider);
        hex = new EditBox(font, left, top + side + 30, side, 20, Component.literal("Hex RGB"));
        hex.setMaxLength(6); hex.setValue(String.format("%06X", color()));
        hex.setResponder(value -> {
            if (syncing) return;
            boolean valid = value.matches("[0-9a-fA-F]{6}");
            if (valid) { setColor(Integer.parseInt(value, 16)); hueSlider.refresh(); }
            hex.setTextColor(valid ? 0xffffffff : 0xffff7777);
            done.active = valid;
        });
        addRenderableWidget(hex);
        var rows = LinearLayout.vertical().spacing(3);
        if (!palette.isEmpty()) {
            rows.addChild(new StringWidget(Component.literal("Item colors"), font));
            swatches(rows, palette);
        }
        rows.addChild(new StringWidget(Component.literal("Presets"), font));
        swatches(rows, List.of(0xffffff, 0xff5555, 0xffaa00, 0xffff55, 0x55ff55, 0x55ffff, 0x5555ff, 0xff55ff));
        int paletteY = top + side + 55;
        var scroll = new ScrollableLayout(minecraft, rows, Math.max(24, height - paletteY - 34));
        scroll.setMinWidth(208); scroll.arrangeElements(); scroll.setX(width / 2 - scroll.getWidth() / 2); scroll.setY(paletteY);
        scroll.visitWidgets(this::addRenderableWidget);
        done = addRenderableWidget(Button.builder(Component.literal("Use color"), b -> { apply.accept(color()); onClose(); })
                .bounds(width / 2 - 104, height - 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
                .bounds(width / 2 + 4, height - 26, 100, 20).build());
    }
    private void swatches(LinearLayout rows, List<Integer> colors) {
        LinearLayout row = null;
        for (int i = 0; i < colors.size(); i++) {
            if (i % 8 == 0) { row = LinearLayout.horizontal().spacing(1); rows.addChild(row); }
            int color = colors.get(i);
            var button = Button.builder(Component.literal("■").withColor(color), b -> { setColor(color); sync(); })
                    .bounds(0, 0, 24, 20).build();
            button.setTooltip(Tooltip.create(Component.literal(String.format("#%06X", color))));
            row.addChild(button);
        }
    }
    private final class HueSlider extends AbstractSliderButton {
        HueSlider() { super(0, 0, side, 20, Component.empty(), hue); updateMessage(); }
        void refresh() { value = hue; updateMessage(); }
        @Override protected void updateMessage() { setMessage(Component.literal("Hue: " + Math.round(value * 360))); }
        @Override protected void applyValue() { hue = (float)value; sync(); }
    }
    /** A real child widget lets Screen keep focus and deliver every held-button move. */
    private final class SaturationPicker extends AbstractWidget {
        SaturationPicker() { super(left, top, side, side, Component.literal("Saturation and brightness")); }
        @Override public void onClick(MouseButtonEvent event, boolean doubleClick) { pick(event.x(), event.y()); }
        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) { pick(event.x(), event.y()); }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            // Render the saturation gradient horizontally, then darken it from top to bottom.
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(left, top + side).rotate((float)(-Math.PI / 2));
            g.fillGradient(0, 0, side, side, 0xffffffff, Color.HSBtoRGB(hue, 1, 1));
            pose.popMatrix();
            g.fillGradient(left, top, left + side, top + side, 0x00000000, 0xff000000);
            int x = left + Math.round(saturation * (side - 1)), y = top + Math.round((1 - brightness) * (side - 1));
            g.fill(x - 2, y - 2, x + 3, y + 3, 0xff000000); g.fill(x - 1, y - 1, x + 2, y + 2, 0xffffffff);
        }
    }
    private void sync() {
        syncing = true; hex.setValue(String.format("%06X", color())); syncing = false;
        hueSlider.refresh(); hex.setTextColor(0xffffffff); if (done != null) done.active = true;
    }
    private void pick(double x, double y) {
        saturation = (float)Math.clamp((x - left) / (side - 1), 0, 1);
        brightness = 1 - (float)Math.clamp((y - top) / (side - 1), 0, 1);
        sync();
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        super.extractRenderState(g, mx, my, dt); g.centeredText(font, title, width / 2, 10, 0xffffffff);
        g.fill(left + side + 8, top, left + side + 28, top + side, 0xff000000 | color());
    }
    @Override public void removed() { setDragging(false); setFocused(null); super.removed(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
