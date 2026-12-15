package dev.hafiz.rpc;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.logging.Logger;

final class Settings {
    private static final Path PATH=FabricLoader.getInstance().getConfigDir().resolve("hafiz-rich-presence.json");
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    boolean enabled=false;
    String applicationId="1582398046057140328";
    boolean cpvpHook=true;
    String bridgeKey="";
    static Settings load(){
        if(Files.isRegularFile(PATH)){
            try{
                Settings s=GSON.fromJson(Files.readString(PATH),Settings.class);
                if(s!=null){
                    if(s.applicationId==null)s.applicationId="";
                    if(s.bridgeKey==null)s.bridgeKey="";
                    return s;
                }
            }catch(Exception e){Logger.getLogger("Minecraft Rich Presence").warning("Invalid RPC config; using disabled defaults.");}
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
