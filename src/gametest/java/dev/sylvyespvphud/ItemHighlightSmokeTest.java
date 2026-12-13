package dev.sylvyespvphud;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.Blocks;

public final class ItemHighlightSmokeTest implements FabricClientGameTest {
    private static void check(boolean valid, String message) { if (!valid) throw new AssertionError(message); }
    private static java.util.stream.Stream<GuiEventListener> descendants(ContainerEventHandler parent) {
        return parent.children().stream().flatMap(c -> java.util.stream.Stream.concat(java.util.stream.Stream.of(c),
                c instanceof ContainerEventHandler container ? descendants(container) : java.util.stream.Stream.empty()));
    }
    private static Button button(Minecraft mc, String label) {
        String compact = label.replace("Dropped: On", "Drop ✓").replace("Dropped: Off", "Drop —").replace("Inventory: On", "Inv ✓").replace("Inventory: Off", "Inv —");
        return descendants(mc.gui.screen()).filter(w -> w instanceof Button b && (b.getMessage().getString().equals(label) || b.getMessage().getString().equals(compact)))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("Missing button: " + label));
    }
    private static void click(Minecraft mc, String label) { button(mc, label).onPress(null); }
    private static AbstractScrollArea itemScroll(Minecraft mc) {
        return descendants(mc.gui.screen()).filter(w -> w instanceof AbstractContainerWidget area
                && area.children().stream().anyMatch(c -> c instanceof Button b && b.getMessage().getString().equals("■")))
                .map(AbstractScrollArea.class::cast).findFirst().orElseThrow();
    }
    private static EditBox search(Minecraft mc) { return descendants(mc.gui.screen()).filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow(); }
    private static ItemHighlightEntry entry(String id, int color, boolean dropped, boolean inventory) {
        return new ItemHighlightEntry(new SurvivalItemRule("minecraft:" + id, null), color, dropped, inventory);
    }
    private static BufferedImage screenshot(ClientGameTestContext context, String name) {
        Path path = context.takeScreenshot(name);
        try { return javax.imageio.ImageIO.read(path.toFile()); } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    private static int outlinePixels(ClientGameTestContext context, String name) {
        var image = screenshot(context, name); int count = 0;
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int c = image.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if (g > 220 && r >= 60 && r <= 130 && b >= 60 && b <= 130) count++;
        }
        return count;
    }
    private static void cursor(ClientGameTestContext context, double x, double y) {
        double[] raw = context.computeOnClient(mc -> new double[]{x * mc.getWindow().getScreenWidth() / mc.gui.screen().width,
                y * mc.getWindow().getScreenHeight() / mc.gui.screen().height});
        context.getInput().setCursorPos(raw[0], raw[1]); context.waitTick();
    }
    private static final class TestItem extends ItemEntity {
        TestItem(Minecraft mc, ItemStack stack, double x) {
            super(mc.level, mc.player.getX() + x, mc.player.getEyeY() - .3, mc.player.getZ() + 3, stack);
            setNoGravity(true); setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
        void nativeGlow(boolean value) { setSharedFlag(6, value); }
    }
    private static final class ChestScreen extends ContainerScreen {
        ChestScreen(Minecraft mc) { super(ChestMenu.threeRows(0, mc.player.getInventory(), new SimpleContainer(27)), mc.player.getInventory(), Component.literal("Highlight test")); }
        int[] sample() { var s = menu.slots.getFirst(); return new int[]{leftPos + s.x, topPos + s.y}; }
    }
    private static int sample(BufferedImage image, int[] point) {
        return image.getRGB((int)((point[0] + .5) * image.getWidth() / point[2]), (int)((point[1] + .5) * image.getHeight() / point[3])) & 0xffffff;
    }
    @Override public void runTest(ClientGameTestContext context) {
        var original = new AtomicReference<ProfileSettings>();
        UUID teammateId = UUID.randomUUID(); String teammateName = "ItemOutlineTest";
        var teammateList = new AtomicReference<UUID>();
        int guiScale = context.computeOnClient(mc -> { original.set(ProfileSettings.current()); return mc.options.guiScale().get(); });
        try {
            context.runOnClient(mc -> {
                ItemHighlights.activate(ItemHighlightConfig.defaults());
                mc.gui.setScreen(new SettingsScreen(null, 10)); search(mc).setValue("mace");
                click(mc, "Dropped: On"); click(mc, "Inventory: On");
                check(ItemHighlights.config().entries().stream().filter(e -> e.rule().item().equals("minecraft:mace")).findFirst().orElseThrow().droppedEnabled(), "Draft leaked to runtime");
                click(mc, "■");
                descendants(mc.gui.screen()).filter(w -> w instanceof Button b && b.getMessage().getString().equals("■")
                        && b.getMessage().getStyle().getColor().getValue() == ItemHighlightConfig.GOLD).map(Button.class::cast).findFirst().orElseThrow().onPress(null);
                click(mc, "Use color");
                check(search(mc).getValue().equals("mace"), "Color picker lost search");
                check(button(mc, "Dropped: Off") != null && button(mc, "Inventory: Off") != null, "Color picker lost item flags");
                click(mc, "Apply");
                var mace = ItemHighlights.entry(new ItemStack(Items.MACE));
                check(mace.color() == ItemHighlightConfig.GOLD && !mace.droppedEnabled() && !mace.inventoryEnabled(), "Apply lost color or flags");
                click(mc, "Add items"); search(mc).setValue("minecraft:diamond");
                descendants(mc.gui.screen()).filter(w -> w instanceof SurvivalItemButton b && b.getMessage().getString().equals("Diamond"))
                        .map(Button.class::cast).findFirst().orElseThrow().onPress(null);
                click(mc, "Done"); check(ItemHighlights.entry(new ItemStack(Items.DIAMOND)) == null, "Selector leaked draft");
                search(mc).setValue("diamond"); check(button(mc, "Dropped: On") != null, "New entry not editable");
                mc.gui.screen().onClose(); click(mc, "Discard");
                check(ItemHighlights.entry(new ItemStack(Items.DIAMOND)) == null, "Discard applied an added item");
                ItemHighlights.activate(ItemHighlightConfig.defaults());
            });
            context.setScreen(() -> new SettingsScreen(null,10));
            double[] listPoint = context.computeOnClient(mc -> {var area=itemScroll(mc);return new double[]{area.getX()+area.getWidth()/2.0,area.getY()+area.getHeight()/2.0};});
            cursor(context,listPoint[0],listPoint[1]);context.getInput().scroll(-4);context.waitTick();
            check(context.computeOnClient(mc -> itemScroll(mc).scrollAmount())>0,"Mouse wheel did not scroll item list");
            context.runOnClient(mc -> {
                var area = itemScroll(mc); area.setScrollAmount(Math.min(70,area.maxScrollAmount()));
                double offset = area.scrollAmount(); click(mc,"■"); click(mc,"Use color");
                check(itemScroll(mc).scrollAmount() == offset,"Color picker lost list scroll");
                long before = descendants(mc.gui.screen()).filter(w -> w instanceof Button b && b.getMessage().getString().equals("×")).count();
                click(mc,"×");
                check(descendants(mc.gui.screen()).filter(w -> w instanceof Button b && b.getMessage().getString().equals("×")).count() == before-1,"Remove did not refresh list");
                check(ItemHighlights.config().entries().size()==22,"Remove leaked draft");
                mc.gui.screen().onClose();click(mc,"Discard");
            });
            for (int scale : new int[]{1, 2, 3}) {
                context.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeGui(); mc.gui.setScreen(new SettingsScreen(null, 10)); });
                context.waitTick(); context.takeScreenshot("item-highlight-items-scale-" + scale);
                context.runOnClient(mc -> click(mc, "Dropped")); context.waitTick(); context.takeScreenshot("item-highlight-dropped-scale-" + scale);
                context.runOnClient(mc -> click(mc, "Inventory")); context.waitTick(); context.takeScreenshot("item-highlight-inventory-scale-" + scale);
            }
            // Exercise actual held-button movement through Minecraft's mouse handler.
            context.runOnClient(mc -> { mc.options.guiScale().set(1); mc.resizeGui(); });
            context.setScreen(() -> new ColorPickerScreen(null, 0xff0000, List.of(0xffaa00, 0xaa00aa, 0x5555ff, 0x55ff55), c -> {}));
            double[] bounds = context.computeOnClient(mc -> {
                var plane = descendants(mc.gui.screen()).filter(w -> w instanceof AbstractWidget a && a.getMessage().getString().equals("Saturation and brightness"))
                        .map(AbstractWidget.class::cast).findFirst().orElseThrow();
                return new double[]{plane.getX(), plane.getY(), plane.getWidth(), plane.getHeight(), mc.gui.screen().width, mc.gui.screen().height};
            });
            context.waitTick();
            var planeImage = screenshot(context, "item-highlight-color-picker-gradient");
            int pale = planeSample(planeImage,bounds,.08,.06), saturated = planeSample(planeImage,bounds,.92,.06);
            int dark = planeSample(planeImage,bounds,.5,.92);
            check((pale >> 8 & 255) > 200 && (saturated >> 16) > 220 && (saturated >> 8 & 255) < 40 && (dark >> 16) < 40,
                    "Picker gradients differ from their HSV coordinates: " + List.of(pale,saturated,dark));
            cursor(context, bounds[0] + 4, bounds[1] + 4); context.getInput().holdMouse(0);
            String initial = context.computeOnClient(mc -> search(mc).getValue());
            cursor(context, bounds[0] + bounds[2] * .8, bounds[1] + bounds[3] * .6);
            check(!initial.equals(context.computeOnClient(mc -> search(mc).getValue())), "Held cursor movement did not update color");
            cursor(context, bounds[0] + bounds[2] + 30, bounds[1] + bounds[3] + 30);
            check(context.computeOnClient(mc -> search(mc).getValue()).equals("000000"), "Drag outside plane did not clamp");
            context.getInput().releaseMouse(0);
            cursor(context, bounds[0] + 4, bounds[1] + 4);
            check(context.computeOnClient(mc -> search(mc).getValue()).equals("000000"), "Released cursor still changed color");
            context.runOnClient(mc -> search(mc).setValue("FF0000"));
            double[] hue = context.computeOnClient(mc -> {
                var slider = descendants(mc.gui.screen()).filter(AbstractSliderButton.class::isInstance).map(AbstractWidget.class::cast).findFirst().orElseThrow();
                return new double[]{slider.getX(), slider.getY(), slider.getWidth()};
            });
            cursor(context, hue[0] + 5, hue[1] + 10); context.getInput().holdMouse(0);
            cursor(context, hue[0] + hue[2] * .65, hue[1] + 10); context.getInput().releaseMouse(0);
            check(!context.computeOnClient(mc -> search(mc).getValue()).equals("FF0000"), "Hue slider did not drag");
            context.takeScreenshot("item-highlight-color-picker-dragged");
            context.runOnClient(mc -> { click(mc, "Cancel"); mc.options.guiScale().set(guiScale); mc.resizeGui(); });

            try (var world = context.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                var target = new AtomicReference<TestItem>();
                context.runOnClient(mc -> {
                    mc.player.setYRot(0); mc.player.setXRot(0); mc.player.getAbilities().flying = true;
                    PlayerOutlines.activate(PlayerOutlineConfig.defaults().withEnabled(false));
                    ItemHighlights.activate(new ItemHighlightConfig(true, true, 2, true, true, 1, List.of(entry("elytra", 0x55ff55, true, true))));
                    var item = new TestItem(mc, new ItemStack(Items.ELYTRA, 4), 0); item.setId(2000220); mc.level.addEntity(item); target.set(item);
                    var other = new TestItem(mc, new ItemStack(Items.MACE), .8); other.setId(2000221); mc.level.addEntity(other);
                    var state = mc.getEntityRenderDispatcher().extractEntity(item, 1);
                    check(((DroppedItemState)state).sylvyespvphud$itemScale() == 2, "Dropped scale missing");
                    check(((PlayerOutlineState)state).sylvyespvphud$outline() == 0xff55ff55, "Dropped outline missing");
                    check(((DroppedItemState)mc.getEntityRenderDispatcher().extractEntity(other, 1)).sylvyespvphud$itemScale() == 1, "Unlisted item scaled");
                    item.nativeGlow(true); state = mc.getEntityRenderDispatcher().extractEntity(item, 1);
                    check(state.outlineColor != 0 && ((PlayerOutlineState)state).sylvyespvphud$outline() == 0, "Native glow lost priority"); item.nativeGlow(false);
                    var potionRule = new SurvivalItemRule("minecraft:splash_potion", "minecraft:strong_healing");
                    ItemHighlights.activate(ItemHighlights.config().withEntries(List.of(entry("elytra",0x55ff55,true,true),new ItemHighlightEntry(potionRule,0x123456,false,true))));
                    check(ItemHighlights.entry(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING)) != null, "Potion variant not matched");
                    check(ItemHighlights.entry(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.POISON)) == null, "Wrong potion variant matched");
                });
                context.waitTicks(3); int enlarged = outlinePixels(context, "item-highlight-ground-pile"); check(enlarged > 20, "No item outline pixels: " + enlarged);
                context.runOnClient(mc -> ItemHighlights.activate(new ItemHighlightConfig(true,true,1,true,true,1,ItemHighlights.config().entries())));
                context.waitTicks(3); int regular = outlinePixels(context, "item-highlight-ground-normal-scale"); check(regular > 0 && regular < enlarged, "Scale did not enlarge outlined geometry: " + regular + "/" + enlarged);
                context.runOnClient(mc -> {
                    try {
                        var list = PlayerOutlines.WHITELIST.create(teammateName, 0xffaa00);
                        teammateList.set(list.id());
                        PlayerOutlines.WHITELIST.assign(list.id(), new PlayerOutlineWhitelist.Entry(teammateId,teammateName));
                    }
                    catch(java.io.IOException e){throw new RuntimeException(e);}
                    var teammate = new net.minecraft.client.player.RemotePlayer(mc.level,new com.mojang.authlib.GameProfile(teammateId,teammateName));
                    teammate.setId(2000222);teammate.setPos(mc.player.position().add(-1,0,4));teammate.setNoGravity(true);mc.level.addEntity(teammate);
                    PlayerOutlines.activate(new PlayerOutlineConfig(true,true,false,0xffaa00,4,0,100));
                });
                context.waitTicks(3);check(outlinePixels(context,"item-highlight-with-player-outlines")>0,"Enabling player outlines lost item outline");
                context.runOnClient(mc -> PlayerOutlines.activate(PlayerOutlineConfig.defaults().withEnabled(false)));
                var reload = new AtomicReference<java.util.concurrent.CompletableFuture<Void>>();
                context.runOnClient(mc -> reload.set(mc.reloadResourcePacks())); context.waitFor(mc -> reload.get().isDone() && mc.gui.overlay() == null);
                context.runOnClient(mc -> reload.get().join()); context.waitTicks(3); check(outlinePixels(context, "item-highlight-ground-reloaded") > 0, "Item outline lost on reload");
                context.runOnClient(mc -> {
                    var pos = mc.player.blockPosition().south(2);
                    for (int x=-1;x<=1;x++) for(int y=0;y<4;y++) mc.level.setBlock(pos.offset(x,y,0), Blocks.STONE.defaultBlockState(),3);
                });
                context.waitTicks(3); check(outlinePixels(context, "item-highlight-ground-occluded") == 0, "Item outlined through wall");
                context.runOnClient(mc -> {
                    target.get().discard(); mc.player.getInventory().clearContent();
                    ItemHighlights.activate(new ItemHighlightConfig(true,true,1.5,true,true,1,List.of(entry("elytra",0xffaa00,true,true))));
                    mc.player.getInventory().setItem(0,new ItemStack(Items.ELYTRA));
                    mc.player.getInventory().setItem(1,new ItemStack(Items.DIRT));
                    mc.gui.setScreen(new InventoryScreen(mc.player));
                });
                context.waitTick(); context.takeScreenshot("item-highlight-player-inventory");
                context.runOnClient(mc -> {
                    var screen = new ChestScreen(mc); screen.getMenu().slots.getFirst().set(new ItemStack(Items.ELYTRA)); mc.gui.setScreen(screen);
                });
                context.waitTick();
                int[] point = context.computeOnClient(mc -> { int[] p = ((ChestScreen)mc.gui.screen()).sample(); return new int[]{p[0],p[1],mc.gui.screen().width,mc.gui.screen().height}; });
                var filled = screenshot(context, "item-highlight-chest-opaque");
                check(sample(filled,point) == 0xffaa00, "Slot background color missing: " + Integer.toHexString(sample(filled,point)));
                context.runOnClient(mc -> ItemHighlights.activate(new ItemHighlightConfig(true,true,1.5,true,true,0,ItemHighlights.config().entries())));
                context.waitTick(); var clear = screenshot(context, "item-highlight-chest-transparent");
                check(sample(clear,point) != 0xffaa00, "Zero intensity retained fill");
                context.runOnClient(mc -> {
                    ItemHighlights.activate(ItemHighlightConfig.defaults());
                    mc.gui.setScreen(new CreativeModeInventoryScreen(mc.player, mc.level.enabledFeatures(), true));
                });
                context.waitTick(); context.takeScreenshot("item-highlight-creative-inventory"); context.setScreen(() -> null);
            }
        } finally {
            context.runOnClient(mc -> {
                mc.gui.setScreen(null); mc.options.guiScale().set(guiScale); mc.resizeGui();
                try {
                    if (teammateList.get() != null) PlayerOutlines.WHITELIST.delete(teammateList.get());
                    SylvyesPvPHud.PROFILES.updateActive(original.get());
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
            });
        }
    }
    private static int planeSample(BufferedImage image, double[] bounds, double x, double y) {
        return sample(image,new int[]{(int)(bounds[0]+x*bounds[2]),(int)(bounds[1]+y*bounds[3]),(int)bounds[4],(int)bounds[5]});
    }
}
