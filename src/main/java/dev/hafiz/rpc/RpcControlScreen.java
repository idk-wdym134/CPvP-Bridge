package dev.hafiz.rpc;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/** A lightweight Mod Menu configuration screen; no I/O on the render thread. */
final class RpcControlScreen extends Screen {
    private final Screen parent;
    private final RichPresenceClient rpc;
    private ButtonWidget session, automatic;
    private String error="";
    private int top,left,panel;
    RpcControlScreen(Screen parent,RichPresenceClient rpc){
        super(Text.literal("Minecraft Rich Presence"));
        this.parent=parent;this.rpc=rpc;
    }
    @Override protected void init(){
        panel=Math.min(300,width-16);left=(width-panel)/2;top=Math.max(4,(height-130)/2);
        session=addDrawableChild(new ButtonWidget(left,top+40,panel,20,Text.literal(""),b->{
            rpc.setSessionEnabled(!rpc.rpcEnabled());updateLabels();
        }));
        automatic=addDrawableChild(new ButtonWidget(left,top+64,panel,20,Text.literal(""),b->{
            error=rpc.setAutoStart(!rpc.autoStart())?"":"Could not save auto-start setting";
            updateLabels();
        }));
        int half=(panel-4)/2;
        addDrawableChild(new ButtonWidget(left,top+88,half,20,Text.literal("Edit presence"),b->client.setScreen(rpc.editor(this))));
        addDrawableChild(new ButtonWidget(left+half+4,top+88,half,20,Text.literal("Done"),b->close()));
        updateLabels();
    }
    private void updateLabels(){
        session.setMessage(Text.literal(rpc.rpcEnabled()?"RPC: ON / Stop":"RPC: OFF / Enable"));
        automatic.setMessage(Text.literal("Auto-start next launch: "+(rpc.autoStart()?"ON":"OFF")));
    }
    @Override public void tick(){updateLabels();}
    @Override public boolean shouldPause(){return false;}
    @Override public void close(){if(client!=null)client.setScreen(parent);}
    @Override public void render(MatrixStack matrices,int mouseX,int mouseY,float delta){
        renderBackground(matrices);
        drawCenteredText(matrices,textRenderer,title,width/2,top,0xffffff);
        String status=rpc.rpcStatus();
        drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth(status,panel),left,top+14,0xbcc9e5);
        if(status.startsWith("OFF:")){
            drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth("Start companion; press Enable to retry.",panel),left,top+26,0xffcc88);
        }else{
            drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth("One attempt per enable; no retry loop.",panel),left,top+26,0x9fc5a5);
        }
        if(!error.isEmpty())drawCenteredText(matrices,textRenderer,Text.literal(error),width/2,top+112,0xff6666);
        super.render(matrices,mouseX,mouseY,delta);
    }
}
