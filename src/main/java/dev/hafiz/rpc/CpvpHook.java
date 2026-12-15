package dev.hafiz.rpc;

import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Method;
import java.util.Map;

/** Optional, read-only API. The CPvP provider itself belongs in a future CPvP release. */
final class CpvpHook {
    private static Method snapshot;
    private static boolean checked;
    static Map<?,?> read(){
        if(!checked){
            checked=true;
            if(FabricLoader.getInstance().isModLoaded("cpvp_bridge")){
                try{
                    Class<?> cls=Class.forName("dev.hafiz.cpvp.PresenceHook");
                    if(cls.getField("API_VERSION").getInt(null)==1)
                        snapshot=cls.getMethod("snapshot");
                }catch(ReflectiveOperationException|LinkageError|RuntimeException ignored){}
            }
        }
        if(snapshot!=null){
            try{
                Object data=snapshot.invoke(null);
                if(data instanceof Map<?,?> m)return m;
            }catch(ReflectiveOperationException|LinkageError|RuntimeException e){snapshot=null;}
        }
        return Map.of();
    }
    static String field(Map<?,?> m,String k,String fallback){
        Object o=m.get(k);return o instanceof String s&&!s.isBlank()?s:fallback;
    }
}
