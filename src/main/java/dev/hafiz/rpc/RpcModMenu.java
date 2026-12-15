package dev.hafiz.rpc;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Loaded only by optional Mod Menu. */
public final class RpcModMenu implements ModMenuApi {
    @Override public ConfigScreenFactory<?> getModConfigScreenFactory(){
        return parent->{
            RichPresenceClient rpc=RichPresenceClient.instance();
            return rpc==null?parent:rpc.control(parent);
        };
    }
}
