package dev.sylvyespvphud;

import java.util.*;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Refreshes only list contents, so typing and inline toggles keep focus and scroll. */
final class ItemHighlightList implements Layout {
    private final Minecraft minecraft;
    private final int rowWidth;
    private final Supplier<List<ItemHighlightEntry>> entries;
    private final Consumer<List<ItemHighlightEntry>> change;
    private final Consumer<ItemHighlightEntry> chooseColor;
    private final Rows content = new Rows();
    private final ScrollableLayout scroll;
    private String query = "";

    ItemHighlightList(Minecraft minecraft, int width, int height, Supplier<List<ItemHighlightEntry>> entries,
                      Consumer<List<ItemHighlightEntry>> change, Consumer<ItemHighlightEntry> chooseColor) {
        this.minecraft = minecraft; this.rowWidth = width - 10;
        this.entries = entries; this.change = change; this.chooseColor = chooseColor;
        scroll = new ScrollableLayout(minecraft, content, height); scroll.setMinWidth(width);
        refresh();
    }
    void filter(String value) { query = value; refresh(); }
    double scrollAmount() {
        double[] amount = {0}; scroll.visitWidgets(w -> { if (w instanceof AbstractScrollArea area) amount[0] = area.scrollAmount(); });
        return amount[0];
    }
    void scrollAmount(double value) { scroll.visitWidgets(w -> { if (w instanceof AbstractScrollArea area) area.setScrollAmount(value); }); }
    private ItemHighlightEntry current(SurvivalItemRule rule) { return entries.get().stream().filter(e -> e.rule().equals(rule)).findFirst().orElseThrow(); }
    private void update(ItemHighlightEntry entry) {
        change.accept(entries.get().stream().map(e -> e.rule().equals(entry.rule()) ? entry : e).toList());
    }
    private Button toggle(SurvivalItemRule rule, boolean dropped, int width) {
        var button = Button.builder(Component.empty(), b -> {
            var entry = current(rule);
            update(dropped ? entry.withDropped(!entry.droppedEnabled()) : entry.withInventory(!entry.inventoryEnabled()));
            b.setMessage(toggleLabel(current(rule), dropped, width < 80));
        }).bounds(0, 0, width, 18).build();
        button.setMessage(toggleLabel(current(rule), dropped, width < 80));
        button.setTooltip(Tooltip.create(Component.literal(dropped ? "Scale and outline this item on the ground" : "Color this item's inventory slots")));
        return button;
    }
    private static Component toggleLabel(ItemHighlightEntry entry, boolean dropped, boolean compact) {
        boolean on = dropped ? entry.droppedEnabled() : entry.inventoryEnabled();
        String label = compact ? (dropped ? "Drop " : "Inv ") + (on ? "✓" : "—")
                : (dropped ? "Dropped: " : "Inventory: ") + (on ? "On" : "Off");
        return Component.literal(label).withColor(on ? 0xff88eeaa : 0xffaab6c2);
    }
    private void refresh() {
        double offset = scrollAmount(); int x = getX(), y = getY();
        content.rows = LinearLayout.vertical().spacing(5);
        String term = query.strip().toLowerCase(Locale.ROOT);
        int count = 0;
        for (var entry : entries.get()) {
            if (!(SurvivalItems.name(entry.rule()) + " " + entry.rule().item()).toLowerCase(Locale.ROOT).contains(term)) continue;
            count++;
            boolean wide = rowWidth >= 430, compact = rowWidth >= 230 && !wide;
            var group = LinearLayout.vertical().spacing(2);
            var header = LinearLayout.horizontal().spacing(3);
            header.addChild(new ItemName(entry.rule(), wide ? rowWidth - 256 : compact ? rowWidth - 142 : rowWidth - 70));
            var color = Button.builder(Component.literal("■").withColor(entry.color()), b -> chooseColor.accept(current(entry.rule())))
                    .bounds(0, 0, compact ? 22 : 42, 18).build();
            color.setTooltip(Tooltip.create(Component.literal(String.format("Change color · #%06X", entry.color()))));
            header.addChild(color);
            var remove = Button.builder(Component.literal("×"), b -> {
                change.accept(entries.get().stream().filter(e -> !e.rule().equals(entry.rule())).toList()); refresh();
            }).bounds(0, 0, compact ? 18 : 22, 18).build();
            remove.setTooltip(Tooltip.create(Component.literal("Remove " + SurvivalItems.name(entry.rule()))));
            if (wide || compact) {
                header.addChild(toggle(entry.rule(), true, compact ? 44 : 88)); header.addChild(toggle(entry.rule(), false, compact ? 44 : 92));
                header.addChild(remove);group.addChild(header);
            } else {
                header.addChild(remove);group.addChild(header);
                var controls = LinearLayout.horizontal().spacing(4);
                controls.addChild(toggle(entry.rule(), true, (rowWidth - 4) / 2));
                controls.addChild(toggle(entry.rule(), false, (rowWidth - 4) / 2));
                group.addChild(controls);
            }
            content.rows.addChild(group);
        }
        if (count == 0) content.rows.addChild(new StringWidget(Component.literal("No matching items"), minecraft.font));
        scroll.arrangeElements(); scroll.setX(x); scroll.setY(y); scrollAmount(offset);
    }
    private final class ItemName extends AbstractWidget {
        private final net.minecraft.world.item.ItemStack icon;
        ItemName(SurvivalItemRule rule, int width) {
            super(0, 0, Math.max(40, width), 18, Component.literal(SurvivalItems.name(rule))); this.icon = SurvivalItems.icon(rule);
            setTooltip(Tooltip.create(Component.literal(SurvivalItems.name(rule) + "\n" + rule.item())));
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            g.item(icon, getX(), getY() + 1);
            g.text(minecraft.font, minecraft.font.plainSubstrByWidth(getMessage().getString(), getWidth() - 23), getX() + 22, getY() + 5, 0xffffffff);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
    private static final class Rows implements Layout {
        LinearLayout rows = LinearLayout.vertical();
        public void visitChildren(Consumer<LayoutElement> visitor) { rows.visitChildren(visitor); }
        public void removeChildren() { rows.removeChildren(); }
        public void arrangeElements() { rows.arrangeElements(); }
        public void setX(int x) { rows.setX(x); }
        public void setY(int y) { rows.setY(y); }
        public int getX() { return rows.getX(); }
        public int getY() { return rows.getY(); }
        public int getWidth() { return rows.getWidth(); }
        public int getHeight() { return rows.getHeight(); }
    }
    public void visitChildren(Consumer<LayoutElement> visitor) { scroll.visitChildren(visitor); }
    public void removeChildren() { scroll.removeChildren(); }
    public void arrangeElements() { scroll.arrangeElements(); }
    public void setX(int x) { scroll.setX(x); }
    public void setY(int y) { scroll.setY(y); }
    public int getX() { return scroll.getX(); }
    public int getY() { return scroll.getY(); }
    public int getWidth() { return scroll.getWidth(); }
    public int getHeight() { return scroll.getHeight(); }
}
