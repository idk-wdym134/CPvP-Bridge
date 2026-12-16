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
    static native void init();
    static native void pump();
    static native int authState();
    static native void disconnect();
    static native boolean disconnected();
    static native void update(String app,byte[] details,byte[] state,long started);
    static native int result();
    static native void clearForApp(String app);
    static native void shutdown();
}
