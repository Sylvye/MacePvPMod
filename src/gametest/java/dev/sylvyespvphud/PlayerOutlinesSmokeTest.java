package dev.sylvyespvphud;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

public final class PlayerOutlinesSmokeTest implements FabricClientGameTest {
    private static final class TestPlayer extends RemotePlayer {
        TestPlayer(net.minecraft.client.multiplayer.ClientLevel level,GameProfile profile) { super(level,profile); }
        void nativeGlow(boolean value) { setSharedFlag(6,value); }
    }
    private static void check(boolean value,String message) { if(!value)throw new AssertionError(message); }
    private static java.util.stream.Stream<GuiEventListener> descendants(ContainerEventHandler p) {
        return p.children().stream().flatMap(c->java.util.stream.Stream.concat(java.util.stream.Stream.of(c),c instanceof ContainerEventHandler h?descendants(h):java.util.stream.Stream.empty()));
    }
    private static void click(net.minecraft.client.gui.screens.Screen screen,String label) {
        descendants(screen).filter(w->w instanceof Button b&&b.getMessage().getString().equals(label)).map(Button.class::cast).findFirst().orElseThrow(()->new AssertionError("Missing "+label)).onPress(null);
    }
    private static List<Integer> submittedColors(net.minecraft.client.Minecraft mc,RemotePlayer player) {
        var colors=new ArrayList<Integer>();
        var collector=(SubmitNodeCollector)Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(),new Class<?>[]{SubmitNodeCollector.class},(proxy,method,args)->{
            if(method.getName().equals("order"))return proxy;
            if(method.getName().equals("submitModel")&&args.length==10)colors.add((Integer)args[6]);
            return null;
        });
        var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(player,1);
        state.nameTag=null;state.scoreText=null;
        var camera=new CameraRenderState();camera.pos=mc.player.getEyePosition();camera.orientation=new org.joml.Quaternionf();
        mc.getEntityRenderDispatcher().getPlayerRenderer(player).submit(state,new PoseStack(),collector,camera);
        return colors;
    }
    @Override public void runTest(ClientGameTestContext context) {
        var original=new AtomicReference<ProfileSettings>();var target=new AtomicReference<RemotePlayer>();
        UUID id=UUID.randomUUID();String name="OutlineTest";
        context.runOnClient(mc->{
            original.set(ProfileSettings.current());
            mc.gui.setScreen(new SettingsScreen(null,9));
            click(mc.gui.screen(),"Manage whitelist");
            check(mc.gui.screen() instanceof PlayerOutlineWhitelistScreen,"Whitelist unavailable outside a world");
            click(mc.gui.screen(),"Done");
            var session=new SettingsSession();session.playerOutlines("mode",PlayerOutlineConfig.Mode.SHADER);
            check(PlayerOutlines.config().equals(original.get().playerOutlines()),"Draft leaked before Apply");
            session.discard();check(PlayerOutlines.config().equals(original.get().playerOutlines()),"Cancel changed config");
            session=new SettingsSession();session.playerOutlines("mode",PlayerOutlineConfig.Mode.SHADER);
            try { session.apply(); } catch(Exception e) { throw new RuntimeException(e); }
            check(PlayerOutlines.config().mode()==PlayerOutlineConfig.Mode.SHADER,"Apply failed");
            original.get().activate();mc.gui.setScreen(null);
            try { PlayerOutlines.WHITELIST.add(new PlayerOutlineWhitelist.Entry(id,name)); } catch(Exception e) { throw new RuntimeException(e); }
        });
        try(var world=context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc->{
                mc.player.setYRot(0);mc.player.setXRot(0);mc.player.getAbilities().flying=true;
                var player=new TestPlayer(mc.level,new GameProfile(id,name));player.setId(2000110);
                player.setPos(mc.player.position().add(0,0,4));player.setYRot(180);player.setYHeadRot(180);
                player.setNoGravity(true);mc.level.addEntity(player);target.set(player);
                player.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_SWORD));
                PlayerOutlines.activate(new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.VANILLA_GLOW,0x55ff55,.5));
                check(mc.shouldEntityAppearGlowing(player),"Custom glow missing");
                check(!mc.shouldEntityAppearGlowing(mc.player),"Local player highlighted");
                var state=mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.outlineColor==0xff55ff55,"Custom glow color missing");
                player.nativeGlow(true);state=mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.outlineColor==(0xff000000|player.getTeamColor()),"Vanilla glow lost priority");
                player.nativeGlow(false);
            });
            context.waitTicks(3);context.takeScreenshot("player-outlines-glow");
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=0;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.STONE.defaultBlockState(),3);
            });
            context.waitTicks(3);context.takeScreenshot("player-outlines-glow-wall");
            context.runOnClient(mc->{
                var player=target.get();PlayerOutlines.activate(new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.SHADER,0x55ff55,1));
                check(!mc.shouldEntityAppearGlowing(player),"Shader forced glow");
                var colors=submittedColors(mc,player);
                check(colors.size()>=2,"Player and armor submissions missing");
                check(colors.stream().allMatch(c->c==0xff55ff55),"Player or armor tint missing: "+colors);
            });
            context.waitTicks(3);context.takeScreenshot("player-outlines-shader-wall");
            context.runOnClient(mc->{
                var pos=mc.player.blockPosition().south(2);
                for(int x=-1;x<=1;x++)for(int y=0;y<3;y++)mc.level.setBlock(pos.offset(x,y,0),Blocks.AIR.defaultBlockState(),3);
            });
            context.waitTicks(3);context.takeScreenshot("player-outlines-shader");
            context.runOnClient(mc->{
                var player=target.get();PlayerOutlines.activate(new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.SHADER,0x55ff55,0));
                check(submittedColors(mc,player).stream().allMatch(c->c==-1),"Zero intensity changed colors");
                player.setInvisible(true);var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(player,1);
                check(state.isInvisibleToPlayer,"Shader bypassed invisibility");player.setInvisible(false);
                PlayerOutlines.activate(PlayerOutlineConfig.defaults().withEnabled(false));
                check(!mc.shouldEntityAppearGlowing(player),"Disabled module still glowing");
                PlayerOutlines.activate(PlayerOutlineConfig.defaults());
                try { PlayerOutlines.WHITELIST.remove(name); } catch(Exception e) { throw new RuntimeException(e); }
                check(!mc.shouldEntityAppearGlowing(player),"Removed player still glowing");
                PlayerOutlines.activate(new PlayerOutlineConfig(true,PlayerOutlineConfig.Mode.SHADER,0x55ff55,1));
                check(submittedColors(mc,player).stream().allMatch(c->c==-1),"Removed player still tinted");
            });
        } finally {
            context.runOnClient(mc->{
                try { PlayerOutlines.WHITELIST.remove(name);SylvyesPvPHud.PROFILES.updateActive(original.get()); }
                catch(Exception e) { throw new RuntimeException(e); }
            });
        }
    }
}
