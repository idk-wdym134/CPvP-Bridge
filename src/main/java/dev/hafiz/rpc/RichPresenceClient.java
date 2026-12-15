package dev.hafiz.rpc;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.hafiz.rpc.core.*;
import dev.hafiz.rpc.wire.BridgeProtocol;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;

public final class RichPresenceClient implements ClientModInitializer {
    private static RichPresenceClient instance;
    static RichPresenceClient instance(){return instance;}
    private Settings settings;
    private long attempt;
    private PresenceWorker worker;
    private long started;
    private boolean inWorld;
    private int ticks;
    private int openConfig;
    @Override public void onInitializeClient(){
        settings=Settings.load();worker=new PresenceWorker();started=now();instance=this;
        ClientLifecycleEvents.CLIENT_STARTED.register(client->setSessionEnabled(settings.autoStart));
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            if(openConfig!=0){int mode=openConfig;openConfig=0;c.setScreen(mode==1?editor(c.currentScreen):control(c.currentScreen));}
            if(++ticks>=40){ticks=0;refresh(c);}
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(c->worker.stop());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->{
            var rpc=ClientCommandManager.literal("rpc");
            rpc.executes(c->{c.getSource().sendFeedback(Text.literal("[RPC] "+worker.status()));return 1;});
            rpc.then(ClientCommandManager.literal("config").executes(c->{openConfig=1;return 1;}));
            rpc.then(ClientCommandManager.literal("control").executes(c->{openConfig=2;return 1;}));
            rpc.then(ClientCommandManager.literal("status").executes(c->{c.getSource().sendFeedback(Text.literal("[RPC] "+worker.status()));return 1;}));
            rpc.then(ClientCommandManager.literal("on").executes(c->{setSessionEnabled(true);c.getSource().sendFeedback(Text.literal("[RPC] "+worker.status()));return 1;}));
            rpc.then(ClientCommandManager.literal("off").executes(c->{setSessionEnabled(false);c.getSource().sendFeedback(Text.literal("[RPC] Disabling for this session; check /rpc status for clear result."));return 1;}));
            rpc.then(ClientCommandManager.literal("appid").then(ClientCommandManager.argument("id",StringArgumentType.word()).executes(c->{
                String id=StringArgumentType.getString(c,"id");
                if(!id.matches("[0-9]{15,22}")){c.getSource().sendFeedback(Text.literal("[RPC] Enter a valid public Discord application ID."));return 0;}
                settings.applicationId=id;boolean ok=save();refresh(MinecraftClient.getInstance());
                c.getSource().sendFeedback(Text.literal("[RPC] Application ID set"+(ok?"":" (config save failed)")+"."));return 1;
            })));
            rpc.then(ClientCommandManager.literal("pair").then(ClientCommandManager.argument("code",StringArgumentType.word()).executes(c->{
                String code=StringArgumentType.getString(c,"code");
                try{BridgeProtocol.key(code);}catch(IllegalArgumentException e){
                    c.getSource().sendFeedback(Text.literal("[RPC] Enter the 32-character pairing code from the Android companion."));return 0;
                }
                settings.bridgeKey=code.toLowerCase(java.util.Locale.ROOT);
                boolean ok=save();refresh(MinecraftClient.getInstance());
                c.getSource().sendFeedback(Text.literal("[RPC] Android companion paired"+(ok?"":" (config save failed)")+". Use /rpc on, then /rpc status."));
                return 1;
            })));
            rpc.then(ClientCommandManager.literal("unpair").executes(c->{
                setSessionEnabled(false);settings.bridgeKey="";boolean ok=save();refresh(MinecraftClient.getInstance());
                c.getSource().sendFeedback(Text.literal("[RPC] Disabled and unpaired"+(ok?"":" (config save failed)")+"."));return 1;
            }));
            rpc.then(ClientCommandManager.literal("reconnect").executes(c->{
                setSessionEnabled(true);c.getSource().sendFeedback(Text.literal("[RPC] Manual retry requested. Check /rpc status."));return 1;
            }));
            dispatcher.register(rpc);
        });
    }
    boolean rpcEnabled(){return settings.enabled&&!worker.failed();}
    String rpcStatus(){return worker.status();}
    boolean autoStart(){return settings.autoStart;}
    boolean setAutoStart(boolean value){
        boolean previous=settings.autoStart;
        settings.autoStart=value;
        if(save())return true;
        settings.autoStart=previous;return false;
    }
    void setSessionEnabled(boolean enabled){
        attempt++;
        settings.enabled=enabled;
        if(enabled)started=now();
        refresh(MinecraftClient.getInstance());
    }
    Screen editor(Screen parent){
        return new PresenceConfigScreen(parent,settings,profileIndex(MinecraftClient.getInstance()),this::applyProfiles);
    }
    Screen control(Screen parent){return new RpcControlScreen(parent,this);}
    private boolean save(){try{settings.save();return true;}catch(IOException e){return false;}}
    private boolean applyProfiles(PresenceTemplates.Profile[] draft,Boolean timer){
        var menu=settings.menu;var single=settings.singleplayer;var multi=settings.multiplayer;
        boolean oldTimer=settings.showTimer;
        settings.menu=draft[0].copy();settings.singleplayer=draft[1].copy();settings.multiplayer=draft[2].copy();settings.showTimer=timer;
        if(!save()){
            settings.menu=menu;settings.singleplayer=single;settings.multiplayer=multi;settings.showTimer=oldTimer;
            return false;
        }
        refresh(MinecraftClient.getInstance());return true;
    }
    private static int profileIndex(MinecraftClient c){
        return c.world==null||c.player==null?0:c.isInSingleplayer()?1:2;
    }
    private static long now(){return Instant.now().getEpochSecond();}
    private void refresh(MinecraftClient c){
        boolean playing=c.world!=null&&c.player!=null;
        if(playing!=inWorld){inWorld=playing;started=now();}
        if(!settings.enabled){worker.request(settings.applicationId,settings.bridgeKey,null,false,attempt);return;}
        String details=playing?(c.isInSingleplayer()?"Playing Singleplayer":"Playing Multiplayer"):"In Main Menu";
        String state="Minecraft 1.19.2 | Quilt";
        String dimensionName="Menu";
        if(playing){
            String dimension=c.world.getRegistryKey().getValue().getPath();
            dimensionName=switch(dimension){
                case "overworld"->"Overworld";
                case "the_nether"->"Nether";
                case "the_end"->"The End";
                default->"Modded Dimension";
            };
            state="1.19.2 | "+dimensionName;
            if(settings.cpvpHook){
                Map<?,?> m=CpvpHook.read();
                details=CpvpHook.field(m,"details",details);
                state=CpvpHook.field(m,"state",state);
            }
        }
        int profile=profileIndex(c);
        String player=playing?c.player.getGameProfile().getName():"";
        String server=profile==2&&c.getCurrentServerEntry()!=null?c.getCurrentServerEntry().name:"";
        Map<String,String> values=Map.of("activity",details,"context",state,"version","1.19.2","loader","Quilt",
            "dimension",dimensionName,"mode",profile==0?"Menu":profile==1?"Singleplayer":"Multiplayer",
            "player",player,"server",server);
        worker.request(settings.applicationId,settings.bridgeKey,
            PresenceTemplates.create(settings.profile(profile),values,settings.showTimer,started),true,attempt);
    }
}
