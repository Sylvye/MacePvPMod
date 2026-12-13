package dev.sylvyespvphud;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

final class PlayerOutlineListsScreen extends Screen {
    private final Screen parent;
    private UUID selected;
    private String listName = "", username = "", status = "";

    PlayerOutlineListsScreen(Screen parent) {
        super(Component.literal("Player lists"));
        this.parent = parent;
    }

    @Override protected void init() {
        int w = Math.min(360, width - 40);
        var rows = LinearLayout.vertical().spacing(4);
        var list = selected == null ? null : PlayerOutlines.WHITELIST.list(selected);
        if (list == null) overview(rows, w);
        else detail(rows, w, list);

        var scroll = new ScrollableLayout(minecraft, rows, Math.max(30, height - 104));
        scroll.setMinWidth(w);
        scroll.arrangeElements();
        scroll.setX((width - scroll.getWidth()) / 2);
        scroll.setY(34);
        scroll.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(button(Component.literal(list == null ? "Done" : "Back to lists"), 100, b -> onClose()))
                .setPosition(width / 2 - 50, height - 28);
    }

    private void overview(LinearLayout rows, int w) {
        fields(rows, w, "New list name", listName, PlayerOutlineWhitelist.MAX_LIST_NAME, value -> listName = value,
                "Create list", b -> createList());
        for (var list : PlayerOutlines.WHITELIST.lists()) {
            Component label = swatch(list.color(),
                    list.name() + " (" + list.players().size() + ")");
            rows.addChild(button(label, w, b -> select(list, "")));
        }
    }

    private void detail(LinearLayout rows, int w, PlayerOutlineWhitelist.PlayerList list) {
        int color = list.color();
        fields(rows, w, "List name", listName, PlayerOutlineWhitelist.MAX_LIST_NAME, value -> listName = value,
                "Rename", b -> save(() -> PlayerOutlines.WHITELIST.rename(list.id(), listName), "List renamed."));
        var actions = LinearLayout.horizontal().spacing(4);
        actions.addChild(button(swatch(color, "Color " + String.format("#%06X", color)), w - 92,
                b -> minecraft.gui.setScreen(new ColorPickerScreen(this, color, value ->
                        save(() -> PlayerOutlines.WHITELIST.recolor(list.id(), value), "Color saved.")))));
        actions.addChild(button(Component.literal("Delete list"), 88, b -> confirmDelete(list)));
        rows.addChild(actions);
        fields(rows, w, "Java username", username, 16, value -> username = value,
                "Add player", b -> PlayerOutlines.add(username, list.id(), this::feedback));
        if (list.players().isEmpty()) rows.addChild(new StringWidget(Component.literal("This list is empty."), font));
        for (var entry : list.players()) {
            var line = LinearLayout.horizontal().spacing(4);
            line.addChild(new MemberHead(entry));
            line.addChild(new StringWidget(w - 112, 20, Component.literal(entry.name()), font));
            line.addChild(button(Component.literal("Remove"), 88, b -> save(
                    () -> PlayerOutlines.WHITELIST.remove(list.id(), entry.uuid()), "Removed " + entry.name() + ".")));
            rows.addChild(line);
        }
    }

    final class MemberHead extends AbstractWidget {
        private final UUID playerId;
        private final ResolvableProfile profile;
        private final PlayerSkin fallback;

        MemberHead(PlayerOutlineWhitelist.Entry entry) {
            super(0, 0, 16, 20, Component.literal(entry.name()));
            playerId = entry.uuid();
            profile = ResolvableProfile.createUnresolved(playerId);
            fallback = DefaultPlayerSkin.get(playerId);
            active = false;
        }

        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY() + 2;
            if (!g.containsPointInScissor(x + 8, y) && !g.containsPointInScissor(x + 8, y + 15)) return;
            var connection = minecraft.getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(playerId);
            if (info != null) {
                PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, 16);
                return;
            }
            var lookup = minecraft.playerSkinRenderCache().lookup(profile);
            var skin = lookup.state() == Future.State.SUCCESS
                    ? lookup.resultNow().map(PlayerSkinRenderCache.RenderInfo::playerSkin).orElse(fallback)
                    : fallback;
            PlayerFaceExtractor.extractRenderState(g, skin, x, y, 16);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {}
    }

    private void fields(LinearLayout rows, int w, String label, String value, int maxLength,
                        Consumer<String> changed, String action, Button.OnPress onPress) {
        var line = LinearLayout.horizontal().spacing(4);
        var input = new EditBox(font, 0, 0, w - 92, 20, Component.literal(label));
        input.setHint(Component.literal(label));
        input.setMaxLength(maxLength);
        input.setValue(value);
        input.setResponder(changed);
        line.addChild(input);
        line.addChild(button(Component.literal(action), 88, onPress));
        rows.addChild(line);
    }

    private void createList() {
        String name = listName;
        if (name.isBlank()) {
            feedback("Enter a list name.");
            return;
        }
        minecraft.gui.setScreen(new ColorPickerScreen(this, PlayerOutlineWhitelist.STARTER_COLOR, color -> {
            try { select(PlayerOutlines.WHITELIST.create(name, color), "List created."); }
            catch (IOException | IllegalArgumentException error) { saveError(error); }
        }));
    }

    private void confirmDelete(PlayerOutlineWhitelist.PlayerList list) {
        minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) save(() -> {
                PlayerOutlines.WHITELIST.delete(list.id());
                select(null, "");
            }, "List deleted.");
            minecraft.gui.setScreen(this);
        }, Component.literal("Delete " + list.name() + "?"),
                Component.literal("Players in this list will lose their highlight assignments."), Component.literal("Delete"), Component.literal("Cancel")));
    }

    private void select(PlayerOutlineWhitelist.PlayerList list, String message) {
        selected = list == null ? null : list.id();
        listName = list == null ? "" : list.name();
        username = "";
        feedback(message);
    }

    @FunctionalInterface private interface SaveAction { void run() throws IOException; }

    private void save(SaveAction action, String success) {
        try { action.run(); feedback(success); }
        catch (IOException | IllegalArgumentException error) { saveError(error); }
    }
    private void saveError(Exception error) {
        feedback(error instanceof IOException ? "Could not save player lists. " + error.getMessage() : error.getMessage());
    }
    private void feedback(String message) {
        status = message;
        if (minecraft.gui.screen() == this) rebuildWidgets();
    }
    private static Button button(Component label, int width, Button.OnPress onPress) {
        return Button.builder(label, onPress).bounds(0, 0, width, 20).build();
    }
    private static Component swatch(int color, String label) {
        return Component.literal("■").withColor(color).append(Component.literal(" " + label).withColor(0xffffff));
    }

    @Override public void onClose() {
        if (selected != null) select(null, "");
        else minecraft.gui.setScreen(parent);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xff0e141b);
        super.extractRenderState(g, mx, my, delta);
        var list = selected == null ? null : PlayerOutlines.WHITELIST.list(selected);
        g.centeredText(font, list == null ? title : Component.literal(list.name()), width / 2, 14, 0xffffffff);
        var lines = font.split(Component.literal(status.isEmpty() ? "List changes save immediately for all profiles." : status), width - 32);
        for (int i = 0; i < Math.min(3, lines.size()); i++) g.text(font, lines.get(i), 16, height - 64 + i * 10, 0xffaaddff);
    }
}
