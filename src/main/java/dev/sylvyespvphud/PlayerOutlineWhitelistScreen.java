package dev.sylvyespvphud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Global membership editor also available from Mod Menu before joining a world. */
public final class PlayerOutlineWhitelistScreen extends Screen {
    private final Screen parent;
    private String username = "", status = "";
    public PlayerOutlineWhitelistScreen(Screen parent) { super(Component.literal("Player Outlines whitelist")); this.parent=parent; }
    protected void init() {
        int w=Math.min(360,width-32), x=(width-w)/2;
        var input=new EditBox(font,x,36,w-74,20,Component.literal("Java username"));
        input.setMaxLength(16);input.setValue(username);input.setResponder(v->username=v);addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("Add"),b->PlayerOutlines.add(username,this::feedback)).bounds(x+w-68,36,68,20).build());
        var rows=LinearLayout.vertical().spacing(4);
        for(var entry:PlayerOutlines.WHITELIST.entries()) {
            var line=LinearLayout.horizontal().spacing(6);
            line.addChild(new StringWidget(w-80,20,Component.literal(entry.name()),font));
            line.addChild(Button.builder(Component.literal("Remove"),b->PlayerOutlines.remove(entry.name(),this::feedback)).bounds(0,0,74,20).build());
            rows.addChild(line);
        }
        if(PlayerOutlines.WHITELIST.entries().isEmpty())rows.addChild(new StringWidget(Component.literal("Whitelist is empty."),font));
        var scroll=new ScrollableLayout(minecraft,rows,Math.max(30,height-140));scroll.setMinWidth(w);scroll.arrangeElements();scroll.setX(x);scroll.setY(66);scroll.visitWidgets(this::addRenderableWidget);
        addRenderableWidget(Button.builder(Component.literal("Done"),b->onClose()).bounds(width/2-40,height-28,80,20).build());
    }
    private void feedback(String message) {
        status=message;
        if(minecraft.gui.screen()==this)rebuildWidgets();
    }
    public void onClose() { minecraft.gui.setScreen(parent); }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xff0e141b);super.extractRenderState(g,mx,my,delta);
        g.centeredText(font,title,width/2,14,0xffffffff);
        var lines=font.split(Component.literal(status.isEmpty()?"Changes save immediately for all profiles.":status),width-32);
        for(int i=0;i<Math.min(3,lines.size());i++)g.text(font,lines.get(i),16,height-66+i*10,0xffaaddff);
    }
}
