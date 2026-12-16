package dev.hafiz.rpc.companion;

final class NativeRpc {
    static {System.loadLibrary("minecraft_rpc");}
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
