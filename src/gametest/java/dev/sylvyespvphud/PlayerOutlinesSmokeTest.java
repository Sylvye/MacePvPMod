package dev.sylvyespvphud;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.*;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

public final class PlayerOutlinesSmokeTest implements FabricClientGameTest {
    private static final class TestPlayer extends RemotePlayer {
        private boolean fullbright;
        TestPlayer(net.minecraft.client.multiplayer.ClientLevel level,GameProfile profile) { super(level,profile); }
        void nativeGlow(boolean value) { setSharedFlag(6,value); }
        @Override public boolean isOnFire() { return fullbright || super.isOnFire(); }
        @Override public boolean displayFireAnimation() { return !fullbright && super.displayFireAnimation(); }
    }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
    private static java.util.stream.Stream<GuiEventListener> descendants(ContainerEventHandler p) {
        return p.children().stream().flatMap(c->java.util.stream.Stream.concat(java.util.stream.Stream.of(c),c instanceof ContainerEventHandler h?descendants(h):java.util.stream.Stream.empty()));
    }
    private static void click(net.minecraft.client.gui.screens.Screen screen,String label) {
        descendants(screen).filter(w->w instanceof Button b&&b.getMessage().getString().equals(label)).map(Button.class::cast).findFirst().orElseThrow(()->new AssertionError("Missing "+label)).onPress(null);
    }
    private record ModelSample(int light, int color) {}
    private static List<ModelSample> submittedModels(net.minecraft.client.Minecraft mc,RemotePlayer player) {
        var models=new ArrayList<ModelSample>();
        var collector=(SubmitNodeCollector)Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(),new Class<?>[]{SubmitNodeCollector.class},(proxy,method,args)->{
            if(method.getName().equals("order"))return proxy;
            if(method.getName().equals("submitModel")&&args.length==10)models.add(new ModelSample((Integer)args[4],(Integer)args[6]));
            if(method.getName().equals("submitItem"))check((Integer)args[2]==0,"Shader changed held item lighting");
            return null;
        });
        var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(player,1);
        state.nameTag=null;state.scoreText=null;state.lightCoords=0;
        var camera=new CameraRenderState();camera.pos=mc.player.getEyePosition();camera.orientation=new org.joml.Quaternionf();
        mc.getEntityRenderDispatcher().getPlayerRenderer(player).submit(state,new PoseStack(),collector,camera);
        return models;
    }
    private static int outlinePixels(ClientGameTestContext context,String name) {
        return outlinePixels(context,name,false);
    }
    private static int outlinePixels(ClientGameTestContext context,String name,boolean magenta) {
        return outlinePixels(screenshot(context,name),magenta);
    }
    private static int outlinePixels(BufferedImage image,boolean magenta) {
        int pixels=0;
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++) {
            int rgb=image.getRGB(x,y),r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
            if(magenta ? g>=60&&g<=130&&r>220&&b>220 : g>220&&r>=60&&r<=130&&b>=60&&b<=130)pixels++;
        }
        return pixels;
    }
    private static BufferedImage screenshot(ClientGameTestContext context,String name) {
        try {
            return javax.imageio.ImageIO.read(context.takeScreenshot(name).toFile());
        } catch(java.io.IOException error) { throw new AssertionError(error); }
    }
    private static long brightness(BufferedImage image,int x0,int y0,int x1,int y1) {
        long sum=0;
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++) {
            int color=image.getRGB(x,y);
            sum+=(color>>16&255)+(color>>8&255)+(color&255);
        }
        return sum;
    }
    private static long targetBrightness(BufferedImage image) {
        int x=image.getWidth()/2,y=image.getHeight()/2;
        return brightness(image,x-15,y-8,x+15,y+32);
    }
    @Override public void runTest(ClientGameTestContext context) {
        var original=new AtomicReference<ProfileSettings>();var target=new AtomicReference<RemotePlayer>();
        UUID id=UUID.randomUUID();String name="OutlineTest";
        UUID rivalId=UUID.randomUUID();String rivalName="OutlineRival";
        String listName="Rivals "+rivalId.toString().substring(0,8);
        var listId=new AtomicReference<UUID>();var rival=new AtomicReference<RemotePlayer>();
        var occluder=new AtomicReference<RemotePlayer>();
        var windowSize=new AtomicReference<int[]>();
        context.runOnClient(mc->{
            original.set(ProfileSettings.current());
            windowSize.set(new int[]{mc.getWindow().getScreenWidth(),mc.getWindow().getScreenHeight(),mc.options.guiScale().get()});
            mc.gui.setScreen(new SettingsScreen(null,9));
            click(mc.gui.screen(),"Manage lists");
            check(mc.gui.screen() instanceof PlayerOutlineListsScreen,"Player lists unavailable outside a world");
            descendants(mc.gui.screen()).filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue(listName);
            click(mc.gui.screen(),"Create list");
            descendants(mc.gui.screen()).filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("FF55FF");
            click(mc.gui.screen(),"Use color");
            var list=PlayerOutlines.WHITELIST.lists().stream().filter(group->group.name().equals(listName)).findFirst().orElseThrow();
            listId.set(list.id());check(list.color()==0xff55ff,"List color did not save");
            click(mc.gui.screen(),"Back to lists");
            click(mc.gui.screen(),"Done");
            var session=new SettingsSession();session.playerOutlines("shaderEnabled",true);
            session.playerOutlines("outlineThickness",4);
            check(PlayerOutlines.config().equals(original.get().playerOutlines()),"Draft leaked before Apply");
            session.discard();check(PlayerOutlines.config().equals(original.get().playerOutlines()),"Cancel changed config");
            session=new SettingsSession();session.playerOutlines("shaderEnabled",true);
            session.playerOutlines("outlineThickness",3);session.playerOutlines("glowIntensity",65);session.playerOutlines("colorIntensity",35);
            try { session.apply(); } catch(Exception e) { throw new RuntimeException(e); }
            check(PlayerOutlines.config().outlineEnabled() && PlayerOutlines.config().shaderEnabled() && PlayerOutlines.config().outlineThickness()==3
                    && PlayerOutlines.config().glowIntensity()==65 && PlayerOutlines.config().colorIntensity()==35,"Apply failed");
            original.get().activate();mc.gui.setScreen(null);
            try { PlayerOutlines.WHITELIST.add(new PlayerOutlineWhitelist.Entry(id,name)); } catch(Exception e) { throw new RuntimeException(e); }
        });
        int[] previewBounds=context.computeOnClient(mc->{
            mc.options.guiScale().set(1);mc.resizeGui();mc.gui.setScreen(new SettingsScreen(null,9));
            click(mc.gui.screen(),"Off");
            var preview=descendants(mc.gui.screen()).filter(PlayerOutlinePreview.class::isInstance).map(PlayerOutlinePreview.class::cast).findFirst().orElseThrow();
            return new int[]{preview.getX(),preview.getY(),preview.getWidth(),preview.getHeight()};
        });
        context.waitTicks(2);var previewBefore=screenshot(context,"player-outlines-preview-before");
        context.runOnClient(mc->{
            var glow=descendants(mc.gui.screen()).filter(AbstractSliderButton.class::isInstance).map(AbstractSliderButton.class::cast).skip(1).findFirst().orElseThrow();
            glow.onClick(new MouseButtonEvent(glow.getX()+glow.getWidth()-2,glow.getY()+10,new MouseButtonInfo(0,0)),false);
            check(PlayerOutlines.config().equals(original.get().playerOutlines()),"Preview slider applied globally");
        });
        context.waitTicks(2);var previewAfter=screenshot(context,"player-outlines-preview-after");
        int px=previewBounds[0],py=previewBounds[1],pw=previewBounds[2],ph=previewBounds[3];
        check(brightness(previewAfter,px+pw/2+5,py+17,px+pw-5,py+ph-2)
                > brightness(previewBefore,px+pw/2+5,py+17,px+pw-5,py+ph-2)+5000,"Fullbright preview did not respond to Glow");
        check(brightness(previewAfter,px+5,py+17,px+pw/2-5,py+ph-2)
                == brightness(previewBefore,px+5,py+17,px+pw/2-5,py+ph-2),"Preview changed the comparison player");
        check(outlinePixels(previewAfter.getSubimage(px+pw/2+5,py+17,pw/2-10,ph-19),false)>15,
                "Preview Glow replaced the outline");
        context.runOnClient(mc->{mc.gui.setScreen(null);mc.options.guiScale().set(windowSize.get()[2]);mc.resizeGui();});
        try(var world=context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc->{
                mc.player.setYRot(0);mc.player.setXRot(0);mc.player.getAbilities().flying=true;
                var player=new TestPlayer(mc.level,new GameProfile(id,name));player.setId(2000110);
                player.setPos(mc.player.position().add(0,0,4));player.setYRot(180);player.setYHeadRot(180);
                player.setNoGravity(true);mc.level.addEntity(player);target.set(player);
                player.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
                check(!mc.shouldEntityAppearGlowing(player),"Custom outline forced native glow");
                check(!mc.shouldEntityAppearGlowing(mc.player),"Local player highlighted");
                var state=mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.outlineColor==0,"Custom outline entered native glow pass");
                check(((PlayerOutlineState)state).sylvyespvphud$outline()==0xff55ff55,"Custom outline color missing");
                player.nativeGlow(true);state=mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.outlineColor==(0xff000000|player.getTeamColor()),"Vanilla glow lost priority");
                check(((PlayerOutlineState)state).sylvyespvphud$outline()==0,"Native glow did not suppress custom outline");
                player.nativeGlow(false);
            });
            context.waitTicks(3);int exposed=outlinePixels(context,"player-outlines-outline");
            check(exposed>50,"No visible custom outline pixels: "+exposed);
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,true,false,0x55ff55,1,0,100)));
            context.waitTicks(3);int thin=outlinePixels(context,"player-outlines-thin");
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,true,false,0x55ff55,4,0,100)));
            context.waitTicks(3);int thick=outlinePixels(context,"player-outlines-thick");
            check(thin>0&&thin<exposed&&thick>exposed,"Outline did not scale with thickness: "+thin+" / "+exposed+" / "+thick);
            context.runOnClient(mc->target.get().setPos(mc.player.position().add(0,0,1.6)));
            context.waitTicks(3);int nearby=outlinePixels(context,"player-outlines-near");
            check(nearby>thick*2,"Nearby outline did not grow: "+nearby+" / "+thick);
            context.runOnClient(mc->{
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
                target.get().setPos(mc.player.position().add(0,0,4));
                try { PlayerOutlines.WHITELIST.assign(listId.get(),new PlayerOutlineWhitelist.Entry(rivalId,rivalName)); }
                catch(java.io.IOException error) { throw new RuntimeException(error); }
                var player=new TestPlayer(mc.level,new GameProfile(rivalId,rivalName));player.setId(2000112);
                player.setPos(target.get().position().add(1.25,0,0));player.setNoGravity(true);mc.level.addEntity(player);rival.set(player);
            });
            context.waitTicks(3);
            check(outlinePixels(context,"player-outlines-rival-color",true)>50,"Custom list color missing from outline");
            context.runOnClient(mc->{
                PlayerOutlines.activate(new PlayerOutlineConfig(true,false,true,0x55ff55,2,0,100));
                check(submittedModels(mc,rival.get()).stream().allMatch(sample->sample.color()==0xffff55ff),"Custom list color missing from Shader");
                rival.get().discard();
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
            });
            context.runOnClient(mc->{
                var front=new TestPlayer(mc.level,new GameProfile(UUID.randomUUID(),"Occluder"));
                front.setId(2000111);front.setPos(target.get().position().add(0,0,-.75));
                front.setYRot(180);front.setYHeadRot(180);front.setNoGravity(true);
                front.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
                front.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
                mc.level.addEntity(front);occluder.set(front);
            });
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-overlap")<exposed,"Outline ignored a nearer player");
            context.runOnClient(mc->occluder.get().discard());
            context.waitTicks(3);
            var reload=new AtomicReference<java.util.concurrent.CompletableFuture<Void>>();
            context.runOnClient(mc->reload.set(mc.reloadResourcePacks()));
            context.waitFor(mc->reload.get().isDone()&&mc.gui.overlay()==null);
            context.runOnClient(mc->reload.get().join());
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-reloaded")>50,"Outline lost after resource reload");
            context.runOnClient(mc->mc.getWindow().setWindowed(windowSize.get()[0]+160,windowSize.get()[1]+90));
            context.waitFor(mc->mc.gameRenderer.mainRenderTarget().width!=windowSize.get()[0]);
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-resized")>50,"Outline lost after resize");
            context.runOnClient(mc->mc.getWindow().setWindowed(windowSize.get()[0],windowSize.get()[1]));
            context.waitTicks(3);
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=0;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.STONE.defaultBlockState(),3);
            });
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-outline-wall")==0,"Custom outline visible through full wall");
            context.runOnClient(mc->mc.player.setYRot(10));
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-wall-camera-moved")==0,"Camera movement revealed a hidden player");
            context.runOnClient(mc->mc.player.setYRot(0));
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=1;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.AIR.defaultBlockState(),3);
            });
            context.waitTicks(3);int partial=outlinePixels(context,"player-outlines-outline-partial");
            check(partial>10&&partial<exposed,"Partial cover did not clip outline: "+partial+" / "+exposed);
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=0;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.STONE.defaultBlockState(),3);
                ((TestPlayer)target.get()).nativeGlow(true);
            });
            context.waitTicks(3);context.takeScreenshot("player-outlines-native-glow-wall");
            context.runOnClient(mc->((TestPlayer)target.get()).nativeGlow(false));
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-outline-wall-after-glow")==0,"Expired native glow revealed custom outline through wall");
            context.runOnClient(mc->{
                var player=target.get();
                for (int flags=0;flags<4;flags++) {
                    boolean glow=(flags&1)!=0,color=(flags&2)!=0;
                    PlayerOutlines.activate(new PlayerOutlineConfig(true,true,true,0x55ff55,2,glow?70:0,color?50:0));
                    check(!mc.shouldEntityAppearGlowing(player),"Shader forced native glowing effect");
                    var models=submittedModels(mc,player);
                    check(models.size()>=2,"Player and armor submissions missing");
                    var expected=new ModelSample(0,color?0xffaaffaa:-1);
                    check(models.stream().allMatch(expected::equals),"Unexpected skin or armor shader: "+models+" expected "+expected);
                }
            });
            context.waitTicks(3);var wallWithBoth=screenshot(context,"player-outlines-shader-wall");
            long wallGlow=targetBrightness(wallWithBoth);
            check(outlinePixels(wallWithBoth,false)==0,"Combined outline visible through wall");
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,false,true,0x55ff55,2,0,50)));
            context.waitTicks(3);long wallUnmodified=targetBrightness(screenshot(context,"player-outlines-shader-wall-unmodified"));
            check(Math.abs(wallGlow-wallUnmodified)<1000,"Glow visible through wall");
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=0;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.AIR.defaultBlockState(),3);
                target.get().setPos(mc.player.position().add(0,0,20));
                ((TestPlayer)target.get()).fullbright=true;
                var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(target.get(),1);
                check(state.lightCoords==LightCoordsUtil.FULL_BRIGHT,"Distant model fixture did not have full light");
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
            });
            context.waitTicks(3);check(outlinePixels(context,"player-outlines-at-range")>0,"Distant player lost outline");
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,true,true,0x55ff55,2,0,50)));
            context.waitTicks(3);long dim=targetBrightness(screenshot(context,"player-outlines-shader-zero"));
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,true,true,0x55ff55,2,50,50)));
            context.waitTicks(3);long medium=targetBrightness(screenshot(context,"player-outlines-shader-medium"));
            context.runOnClient(mc->PlayerOutlines.activate(new PlayerOutlineConfig(true,true,true,0x55ff55,2,100,50)));
            context.waitTicks(3);var both=screenshot(context,"player-outlines-shader-full");
            long bright=targetBrightness(both);
            check(outlinePixels(both,false)>15,"Glow replaced the outline");
            check(medium>dim+1200&&bright>medium+1200,"Distant player did not get brighter across the slider: "+List.of(dim,medium,bright));
            context.runOnClient(mc->{
                var player=target.get();
                player.setInvisible(true);var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.isInvisibleToPlayer,"Shader bypassed invisibility");player.setInvisible(false);
                PlayerOutlines.activate(PlayerOutlineConfig.defaults().withEnabled(false));
                check(!mc.shouldEntityAppearGlowing(player),"Disabled module still glowing");
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
                try { PlayerOutlines.WHITELIST.remove(name); } catch(Exception e) { throw new RuntimeException(e); }
                check(!mc.shouldEntityAppearGlowing(player),"Removed player still glowing");
                PlayerOutlines.activate(new PlayerOutlineConfig(true,false,true,0x55ff55,2,100,100));
                check(submittedModels(mc,player).stream().allMatch(new ModelSample(0,-1)::equals),"Removed player still highlighted");
            });
        } finally {
            context.runOnClient(mc->{
                mc.getWindow().setWindowed(windowSize.get()[0],windowSize.get()[1]);
                try {
                    PlayerOutlines.WHITELIST.remove(name);PlayerOutlines.WHITELIST.remove(rivalName);
                    if(listId.get()!=null)PlayerOutlines.WHITELIST.delete(listId.get());
                    SylvyesPvPHud.PROFILES.updateActive(original.get());
                }
                catch(Exception e) { throw new RuntimeException(e); }
            });
        }
    }
}
