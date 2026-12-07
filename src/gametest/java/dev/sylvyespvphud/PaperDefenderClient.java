package dev.sylvyespvphud;

import java.nio.file.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.InteractionHand;

/** Second actual Minecraft connection. Shield use and movement use ordinary client inputs. */
final class PaperDefenderClient {
    static void run(ClientGameTestContext context)throws Exception{
        Path work=Path.of(System.getProperty("shield.fixture.defender"));
        String address=Files.readString(work.resolve("address.txt")).trim();
        context.runOnClient(mc->ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(address),new ServerData("Isolated defender",address,ServerData.Type.OTHER),false,null));
        context.waitFor(mc->mc.level!=null&&mc.player!=null&&mc.gui.screen()==null,2400);
        Files.writeString(work.resolve("defender-ready.txt"),"connected");String last="",phase="initial";
        while(!Files.exists(work.resolve("defender-stop.txt"))){
            Path command=work.resolve("defender-command.txt");
            if(Files.exists(command)){
                String value=Files.readString(command).trim();
                if(!value.equals(last)){
                    last=value;phase=value;
                    boolean use=!value.startsWith("idle")&&!value.startsWith("cancel")&&!value.startsWith("invulnerable")&&!value.startsWith("range");
                    context.runOnClient(mc->{
                        mc.options.keyUse.setDown(use);
                        if(mc.player.isUsingItem())mc.gameMode.releaseUsingItem(mc.player);
                        mc.player.setYRot(value.startsWith("rear")?0:180);mc.player.setYHeadRot(mc.player.getYRot());mc.player.setXRot(0);
                        if(use)mc.gameMode.useItem(mc.player,InteractionHand.OFF_HAND);
                    });
                    Files.writeString(work.resolve("defender-ack.txt"),value);
                }
            }
            final boolean move=phase.startsWith("movement");
            context.runOnClient(mc->{mc.options.keyLeft.setDown(move&&mc.player.tickCount%40<20);mc.options.keyRight.setDown(move&&mc.player.tickCount%40>=20);});
            context.waitTick();
        }
        context.runOnClient(mc->{mc.options.keyUse.setDown(false);mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Defender fixture complete"));});
        context.setScreen(TitleScreen::new);
    }
}
