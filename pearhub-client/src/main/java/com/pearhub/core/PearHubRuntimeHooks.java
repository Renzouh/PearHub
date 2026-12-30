package com.pearhub.core;

import com.pearhub.core.fps.FpsRenderHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.*;
import io.netty.channel.*;
import io.netty.channel.socket.SocketChannel;
import java.lang.reflect.Field;

public final class PearHubRuntimeHooks extends FpsRenderHooks {
    private PearHubRuntimeHooks() {}
    public static void onClientInit(){ PearHub.bootstrapClient(); }
    public static void onClientTick(){ PearHubUIHooks.dispatchClientTick(); }
    public static void onRenderFrame(){ PearHubUIHooks.dispatchRenderFrame(); }
    public static void onKeyEvent(int code,boolean pressed){
        PearHub hub=PearHub.getInstance();
        KeyBinding key=hub==null?null:hub.getOpenGuiKey();
        if(pressed && key!=null && code==key.getKeyCode() && Minecraft.getMinecraft().currentScreen==null)
            PearHubUIHooks.openMainScreen();
        PearHubUIHooks.dispatchKeyInput(code,pressed);
    }
    public static void onMouseEvent(int button,boolean pressed){ PearHubUIHooks.dispatchMouseButton(button,pressed); }
    public static void onRenderOverlayPre(float t){ PearHubUIHooks.dispatchRenderOverlayPre(t); }
    public static void onRenderOverlayPost(float t){ PearHubUIHooks.dispatchRenderOverlayPost(t); }
    public static boolean shouldCancelVanillaCrosshair(){ return PearHubUIHooks.shouldCancelVanillaCrosshair(); }
    public static float fixLookPartialTicks(Object entity,float t){
        return entity instanceof EntityPlayerSP && PearHub.fps().mouseDelayFix?1F:t;
    }
    public static int getMissPenaltyDelay(int delay){ return PearHub.fps().hitDelayFix?0:delay; }

    private static class Network {
        static final Field CHANNEL=find();
        static Field find(){
            for(String name:new String[]{"m","field_150746_k","channel"}){
                try {
                    Field field=NetworkManager.class.getDeclaredField(name);
                    if(!Channel.class.isAssignableFrom(field.getType())) continue;
                    field.setAccessible(true);
                    return field;
                } catch(ReflectiveOperationException | SecurityException ignored){}
            }
            System.out.println("[PearHub] Network channel unavailable");
            return null;
        }
    }
    public static void onChannelActive(ChannelHandlerContext ctx){
        Channel channel=ctx.channel();
        if(PearHub.fps().tcpNoDelay && channel instanceof SocketChannel){
            try { channel.config().setOption(ChannelOption.TCP_NODELAY,true); }
            catch(ChannelException ignored){}
        }
    }
    public static void onPacketDispatched(NetworkManager nm,Packet packet){
        if(packet instanceof C02PacketUseEntity){
            C02PacketUseEntity use=(C02PacketUseEntity)packet;
            Enum<?> action=use.getAction();
            if(action!=null && "ATTACK".equals(action.name())){
                Minecraft mc=Minecraft.getMinecraft();
                if(mc!=null && mc.theWorld!=null)
                    PearHubUIHooks.dispatchEntityAttack(use.getEntityFromWorld(mc.theWorld));
            }
        }
        if(!PearHub.fps().fastPacketFlush || !(packet instanceof C02PacketUseEntity || packet instanceof C03PacketPlayer)
            || Network.CHANNEL==null) return;
        try {
            Channel ch=(Channel)Network.CHANNEL.get(nm);
            if(ch!=null && ch.isActive()) ch.flush();
        } catch(IllegalAccessException | ChannelException ignored){}
    }
}
