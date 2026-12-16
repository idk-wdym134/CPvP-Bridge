package dev.hafiz.rpc.core;

import dev.hafiz.rpc.wire.BridgeProtocol;
import java.io.*;
import java.net.*;
import java.util.Locale;

/** Android Java runtime talks only to a paired companion on the same phone. */
public final class AndroidBridge implements Transport {
    private final String app;
    private final byte[] key;
    public AndroidBridge(String app,String code){this.app=app;this.key=BridgeProtocol.key(code);}
    public static boolean isAndroid(){
        String vm=System.getProperty("java.vm.name","").toLowerCase(Locale.ROOT);
        String home=System.getProperty("java.home","");
        return System.getenv("ANDROID_ROOT")!=null||System.getenv("ANDROID_DATA")!=null||
                vm.contains("dalvik")||vm.contains("art ")||home.startsWith("/data/")||
                System.getenv("MOD_ANDROID_RUNTIME")!=null;
    }
    private void exchange(BridgeProtocol.Message m)throws IOException{
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress("127.0.0.1",BridgeProtocol.PORT),1500);
            socket.setSoTimeout(4500);
            DataInputStream in=new DataInputStream(socket.getInputStream());
            DataOutputStream out=new DataOutputStream(socket.getOutputStream());
            byte[] nonce=BridgeProtocol.clientHello(in,key);
            BridgeProtocol.send(out,key,nonce,m);
            int status=BridgeProtocol.readReply(in,key,nonce);
            if(status!=0)throw new IOException(switch(status){
                case 1->"Discord SDK rejected activity; check signed-in Discord and activity sharing";
                case 2->"Discord SDK callback timed out";
                case 3->"Application ID differs from Companion OAuth ID";
                case 5->"Authorize Discord in Alpha 4 Companion first";
                case 6->"Authenticated SDK clear call failed";
                default->"Android companion not ready";
            });
        }
    }
    @Override public void update(Presence p)throws IOException{
        exchange(new BridgeProtocol.Message(false,app,p.details(),p.state(),p.startedAt()));
    }
    @Override public void clear()throws IOException{
        exchange(new BridgeProtocol.Message(true,app,"","",0));
    }
    @Override public void close(){}
}
