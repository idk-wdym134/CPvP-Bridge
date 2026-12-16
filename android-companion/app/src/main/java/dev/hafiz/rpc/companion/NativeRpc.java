package dev.hafiz.rpc.companion;

final class NativeRpc {
    static {
        DiagnosticLog.note("JNI: loading libminecraft_rpc.so");
        try{
            System.loadLibrary("minecraft_rpc");
            DiagnosticLog.note("JNI: library loaded");
        }catch(UnsatisfiedLinkError|RuntimeException e){
            DiagnosticLog.failure("JNI library load failed",e);throw e;
        }
    }
    private static void recordStage(String stage){DiagnosticLog.note("JNI: "+stage);}
    private static android.content.Context context;
    private static boolean remember;
    static void init(android.content.Context c){
        context=c.getApplicationContext();remember=true;
        OAuthStore.Session saved=null;
        try{saved=OAuthStore.load(context);}
        catch(Exception e){
            DiagnosticLog.failure("Saved OAuth session unreadable; use Unlink Discord",e);
            throw new IllegalStateException("Saved OAuth session unreadable");
        }
        DiagnosticLog.note(saved==null?"OAuth: no saved login":"OAuth: restoring saved login");
        nativeInit(saved==null?"":saved.usableAccess(),saved==null?"":saved.refresh);
    }
    private static boolean saveSession(String access,String refresh,int expires){
        if(!remember||context==null)return false;
        try{
            boolean ok=OAuthStore.save(context,access,refresh,expires);
            DiagnosticLog.note(ok?"OAuth: encrypted session saved":"OAuth: session storage failed");
            return ok;
        }catch(Exception e){DiagnosticLog.failure("OAuth session storage failed",e);return false;}
    }
    static boolean forget(android.content.Context c){
        remember=false;
        try{return OAuthStore.forget(c);}
        catch(Exception e){DiagnosticLog.failure("OAuth local unlink failed",e);return false;}
    }
    private static native void nativeInit(String access,String refresh);
    static native void retryConnection();
    static native boolean tokenBusy();
    static native void pump();
    static native int authState();
    static native void disconnect();
    static native boolean disconnected();
    static native void update(String app,byte[] details,byte[] state,long started);
    static native int result();
    static native void clearForApp(String app);
    static native void shutdown();
}
