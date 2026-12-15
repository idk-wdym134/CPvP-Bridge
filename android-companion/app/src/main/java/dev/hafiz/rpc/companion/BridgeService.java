package dev.hafiz.rpc.companion;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import dev.hafiz.rpc.wire.BridgeProtocol;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-started foreground service; socket thread is separate from the SDK callback loop. */
public final class BridgeService extends Service {
    private static final String TAG="MinecraftRPC";
    private static final int NOTIFICATION=42719;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean running=new AtomicBoolean();
    private volatile ServerSocket listener;
    private volatile Socket activeSocket;
    private volatile long lastHeartbeat;
    private boolean sdkReady,activityLive;
    private BridgeProtocol.Message lastActivity;
    private long lastNativeUpdate;
    private NotificationManager notifications;
    private String lastStatus="";
    private final Runnable pump=new Runnable(){
        @Override public void run(){
            if(!running.get())return;
            try{
                NativeRpc.pump();
                if(activityLive&&SystemClock.elapsedRealtime()-lastHeartbeat>35000){
                    clearActivity();status("Waiting for Minecraft (activity cleared)");
                }
            }catch(Throwable e){Log.e(TAG,"SDK callback failure",e);stopSelf();return;}
            main.postDelayed(this,100);
        }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("rpc","Minecraft Rich Presence",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(running.get())return START_NOT_STICKY;
        startForeground(NOTIFICATION,notification("Starting Discord SDK"));
        try{
            NativeRpc.init();sdkReady=true;
            byte[] key=BridgeProtocol.key(MainActivity.pairingCode(this));
            running.set(true);main.post(pump);
            new Thread(()->serve(key),"minecraft-rpc-listener").start();
        }catch(Throwable e){Log.e(TAG,"SDK initialization failed",e);status("SDK initialization failed");stopSelf();}
        return START_NOT_STICKY;
    }
    private Notification notification(String state){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"rpc").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Minecraft RPC Companion").setContentText(state).setOngoing(true).setContentIntent(open).build();
    }
    private void status(String text){
        if(!text.equals(lastStatus)){lastStatus=text;Log.i(TAG,text);notifications.notify(NOTIFICATION,notification(text));}
    }
    private void serve(byte[] key){
        try(ServerSocket server=new ServerSocket()){
            listener=server;
            if(!running.get())return;
            server.bind(new InetSocketAddress("127.0.0.1",BridgeProtocol.PORT),4);
            main.post(()->{if(running.get())status("Waiting for Minecraft");});
            while(running.get()){
                try(Socket socket=server.accept()){
                    activeSocket=socket;
                    socket.setSoTimeout(2500);
                    DataInputStream in=new DataInputStream(socket.getInputStream());
                    DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                    byte[] nonce=BridgeProtocol.serverHello(out,key);
                    BridgeProtocol.Message msg=BridgeProtocol.receive(in,key,nonce);
                    CompletableFuture<Integer> done=new CompletableFuture<>();
                    main.post(()->apply(msg,done));
                    int result;
                    try{result=done.get(3900,TimeUnit.MILLISECONDS);}
                    catch(Exception e){result=2;done.cancel(false);}
                    BridgeProtocol.reply(out,key,nonce,result);
                }catch(IOException e){if(running.get())Log.d(TAG,"Local connection ended or invalid pairing");}
                finally{activeSocket=null;}
            }
        }catch(IOException e){
            if(running.get())main.post(()->{status("Bridge port unavailable");stopSelf();});
        }finally{listener=null;}
    }
    private static boolean same(BridgeProtocol.Message a,BridgeProtocol.Message b){
        return a!=null&&b!=null&&a.app.equals(b.app)&&a.details.equals(b.details)&&a.state.equals(b.state)&&a.started==b.started;
    }
    private void apply(BridgeProtocol.Message msg,CompletableFuture<Integer> done){
        if(!running.get()||!sdkReady||done.isDone()){done.complete(4);return;}
        try{
            if(msg.clear){clearActivity();status("Activity cleared");done.complete(0);return;}
            try{Long.parseUnsignedLong(msg.app);}catch(NumberFormatException e){done.complete(3);return;}
            long now=SystemClock.elapsedRealtime();
            lastHeartbeat=now;
            if(activityLive&&same(lastActivity,msg)&&now-lastNativeUpdate<25000){
                done.complete(0);return;
            }
            if(activityLive&&lastActivity!=null&&!lastActivity.app.equals(msg.app))clearActivity();
            lastHeartbeat=now;
            NativeRpc.update(msg.app,msg.details.getBytes(StandardCharsets.UTF_8),msg.state.getBytes(StandardCharsets.UTF_8),msg.started);
            // Clear even on timeout or game kill, since SDK could have queued an update.
            activityLive=true;lastActivity=null;
            long deadline=now+3300;
            main.post(new Runnable(){
                @Override public void run(){
                    if(!running.get()||done.isDone()){if(running.get())clearActivity();return;}
                    try{
                        int result=NativeRpc.result();
                        if(result==0&&SystemClock.elapsedRealtime()<deadline){main.postDelayed(this,100);return;}
                        if(result==1){
                            lastActivity=msg;lastNativeUpdate=SystemClock.elapsedRealtime();
                            status("Discord SDK acknowledged activity");done.complete(0);
                        }else{
                            clearActivity();status(result==0?"Discord SDK timeout":"Discord SDK rejected activity");
                            done.complete(result==0?2:1);
                        }
                    }catch(Throwable e){clearActivity();status("SDK update failed");done.complete(1);}
                }
            });
        }catch(Throwable e){Log.e(TAG,"Activity update failed",e);clearActivity();done.complete(1);}
    }
    private void clearActivity(){
        if(sdkReady&&activityLive)try{NativeRpc.clear();}catch(Throwable e){Log.w(TAG,"Clear failed",e);}
        activityLive=false;lastActivity=null;
    }
    @Override public void onDestroy(){
        running.set(false);
        main.removeCallbacksAndMessages(null);
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(activeSocket!=null)activeSocket.close();}catch(IOException ignored){}
        clearActivity();
        if(sdkReady)try{NativeRpc.shutdown();}catch(Throwable e){Log.w(TAG,"Shutdown failed",e);}
        sdkReady=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
