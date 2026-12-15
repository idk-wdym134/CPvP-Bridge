package dev.hafiz.rpc;

import com.google.gson.*;
import dev.hafiz.rpc.core.PresenceTemplates.Profile;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.logging.Logger;

final class Settings {
    private static final Path PATH=FabricLoader.getInstance().getConfigDir().resolve("hafiz-rich-presence.json");
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    transient boolean enabled=false; // Runtime only; startup policy is saved separately.
    boolean autoStart=true;
    String applicationId="1582398046057140328";
    boolean cpvpHook=true;
    String bridgeKey="";
    boolean showTimer=true;
    Profile menu=new Profile();
    Profile singleplayer=new Profile();
    Profile multiplayer=new Profile();
    Profile profile(int index){return index==0?menu:index==1?singleplayer:multiplayer;}

    static Settings load(){
        if(Files.isRegularFile(PATH)){
            try{
                Settings s=GSON.fromJson(Files.readString(PATH),Settings.class);
                if(s!=null){
                    if(s.applicationId==null)s.applicationId="";
                    if(s.bridgeKey==null)s.bridgeKey="";
                    s.menu=s.menu==null?new Profile():s.menu.copy();
                    s.singleplayer=s.singleplayer==null?new Profile():s.singleplayer.copy();
                    s.multiplayer=s.multiplayer==null?new Profile():s.multiplayer.copy();
                    return s;
                }
            }catch(Exception e){Logger.getLogger("Minecraft Rich Presence").warning("Invalid RPC config; using safe defaults (pairing must be configured).");}
            return new Settings();
        }
        Settings s=new Settings();try{s.save();}catch(IOException ignored){}return s;
    }
    void save()throws IOException{
        Files.createDirectories(PATH.getParent());
        Path tmp=Files.createTempFile(PATH.getParent(),"rpc-",".tmp");
        try{
            Files.writeString(tmp,GSON.toJson(this)+"\n");
            try{Files.move(tmp,PATH,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,PATH,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(tmp);}
    }
}
