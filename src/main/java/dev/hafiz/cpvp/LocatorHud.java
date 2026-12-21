package dev.hafiz.cpvp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import java.util.*;

public final class LocatorHud implements ClientModInitializer {
    private record Marker(UUID uuid,String name,double x,double z,boolean ally){}
    private record Plotted(Marker marker,double angle){}
    private List<Marker> markers=List.of();
    private boolean namedSkins=true;
    private long lastPacket;
    @Override public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(Training.CHANNEL,(client,handler,buf,response)->{
            int count=buf.readVarInt();
            if(count<0||count>8)return;
            List<Marker> next=new ArrayList<>(count);
            for(int i=0;i<count;i++)next.add(new Marker(buf.readUuid(),buf.readString(32),buf.readDouble(),buf.readDouble(),buf.readBoolean()));
            boolean useNamedSkins=!buf.isReadable()||buf.readBoolean();
            client.execute(()->{markers=List.copyOf(next);namedSkins=useNamedSkins;lastPacket=System.nanoTime();});
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{markers=List.of();namedSkins=true;lastPacket=0;});
        HudRenderCallback.EVENT.register(this::render);
    }
    private void render(MatrixStack matrices,float tickDelta){
        MinecraftClient mc=MinecraftClient.getInstance();
        if(mc.player==null||mc.world==null||mc.options.hudHidden||markers.isEmpty()||System.nanoTime()-lastPacket>2_000_000_000L)return;
        int cx=mc.getWindow().getScaledWidth()/2;
        int half=Math.min(90,Math.max(30,cx-10)),y=16;
        DrawableHelper.fill(matrices,cx-half,y-1,cx+half,y+3,0xB0000000);
        DrawableHelper.fill(matrices,cx-1,y-3,cx+1,y+5,0xFFFFFFFF);
        int[] ends={-10000,-10000,-10000};
        List<Plotted> ordered=new ArrayList<>(markers.size());
        for(Marker m:markers)ordered.add(new Plotted(m,angle(mc,m)));
        ordered.sort(Comparator.comparingDouble(Plotted::angle));
        var handler=mc.getNetworkHandler();
        RenderSystem.enableBlend();
        for(Plotted plot:ordered){
            Marker m=plot.marker();
            double angle=plot.angle();
            int x=cx+(int)Math.round(MathHelper.clamp(angle/90.0,-1.0,1.0)*half);
            int lane=0;while(lane<2&&ends[lane]+12>x)lane++;
            ends[lane]=x;
            int top=y+6+lane*21;
            int color=m.ally?0xFF55FF55:0xFFFF5555;
            DrawableHelper.fill(matrices,x-6,top-1,x+6,top+11,color);
            var entry=!namedSkins||handler==null?null:handler.getPlayerListEntry(m.uuid);
            Identifier skin=entry==null?DefaultSkinHelper.getTexture(m.uuid):entry.getSkinTexture();
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.setShaderTexture(0,skin);
            DrawableHelper.drawTexture(matrices,x-5,top,10,10,8,8,8,8,64,64);
            DrawableHelper.drawTexture(matrices,x-5,top,10,10,40,8,8,8,64,64);
            int distance=(int)Math.round(Math.hypot(m.x-mc.player.getX(),m.z-mc.player.getZ()));
            String label=(Math.abs(angle)>90?(angle<0?"<":">"):"")+distance+"m";
            mc.textRenderer.drawWithShadow(matrices,label,x-mc.textRenderer.getWidth(label)/2f,top+11,color);
        }
        RenderSystem.disableBlend();
    }
    private double angle(MinecraftClient mc,Marker m){
        double dx=m.x-mc.player.getX(),dz=m.z-mc.player.getZ();
        return MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(-dx,dz))-mc.player.getYaw());
    }
}
