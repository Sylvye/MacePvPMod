package dev.sylvyespvphud;

import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Test-mod-only network faults. Never packaged in the production mod. */
public final class ShieldPacketFaults {
    public static volatile int target=-1,delay;
    public static volatile boolean drop,hideUse,duplicates,reorder;
    private static boolean replaying;
    private record Pending(long due,Packet<ClientGamePacketListener> packet) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Pending> queue=new java.util.concurrent.ConcurrentLinkedQueue<>();
    static {ClientTickEvents.END_CLIENT_TICK.register(mc->flush());}
    public static boolean intercept(Packet<ClientGamePacketListener> packet) {
        if(replaying&&Minecraft.getInstance().isSameThread())return false;
        if(drop)return true;
        if(delay<=0)return false;
        queue.add(new Pending(System.nanoTime()/1_000_000+delay,packet));return true;
    }
    public static void flush() {
        var mc=Minecraft.getInstance();if(mc.getConnection()==null){queue.clear();return;}
        long now=System.nanoTime()/1_000_000;
        var ready=queue.stream().filter(p->p.due<=now).toList();queue.removeAll(ready);
        if(reorder)ready=ready.reversed();
        replaying=true;
        try{for(var p:ready){p.packet.handle(mc.getConnection());if(duplicates)p.packet.handle(mc.getConnection());}}
        finally{replaying=false;}
    }
    public static void reset(){target=-1;delay=0;drop=hideUse=duplicates=reorder=false;queue.clear();}
}
