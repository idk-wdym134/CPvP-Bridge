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
    private boolean sdkReady,activityLive,stopping;
    private String lastApp="";
    private int clearGeneration;
    static final String STOP_AND_CLEAR="dev.hafiz.rpc.STOP_AND_CLEAR";
    private BridgeProtocol.Message lastActivity;
    private long lastNativeUpdate;
    private NotificationManager notifications;
    private String lastStatus="";
    private final Runnable pump=new Runnable(){
        @Override public void run(){
            if(!running.get())return;
            try{
                NativeRpc.pump();
                if(activityLive&&SystemClock.elapsedRealtime()-lastHeartbeat>20000){
                    clearActivity();status("Heartbeat expired; clear requested");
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
        boolean stop=intent!=null&&STOP_AND_CLEAR.equals(intent.getAction());
        if(running.get()){if(stop)gracefulStop();return START_NOT_STICKY;}
        startForeground(NOTIFICATION,notification("Starting Discord SDK"));
        try{
            NativeRpc.init();sdkReady=true;
            byte[] key=BridgeProtocol.key(MainActivity.pairingCode(this));
            running.set(true);main.post(pump);
            lastApp=getSharedPreferences("rpc_cleanup",MODE_PRIVATE).getString("last_app","");
            if(stop){gracefulStop();return START_NOT_STICKY;}
            if(!lastApp.isEmpty()){clearActivity();status("Previous activity clear requested");}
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
            if(running.get())main.post(()->{if(!stopping){status("Bridge port unavailable");stopSelf();}});
        }finally{listener=null;}
    }
    private static boolean same(BridgeProtocol.Message a,BridgeProtocol.Message b){
        return a!=null&&b!=null&&a.app.equals(b.app)&&a.details.equals(b.details)&&a.state.equals(b.state)&&a.started==b.started;
    }
    private void apply(BridgeProtocol.Message msg,CompletableFuture<Integer> done){
        if(!running.get()||stopping||!sdkReady||done.isDone()){done.complete(4);return;}
        try{
            try{Long.parseUnsignedLong(msg.app);}catch(NumberFormatException e){done.complete(3);return;}
            if(msg.clear){
                if(lastApp.isEmpty())rememberApp(msg.app);
                clearActivity();status("Clear requested (Discord unverified)");done.complete(0);return;
            }
            long now=SystemClock.elapsedRealtime();
            lastHeartbeat=now;
            if(activityLive&&same(lastActivity,msg)&&now-lastNativeUpdate<25000){
                done.complete(0);return;
            }
            if(activityLive&&lastActivity!=null&&!lastActivity.app.equals(msg.app))clearActivity();
            ++clearGeneration; // Cancel old delayed clear attempts before a new update.
            rememberApp(msg.app);
            lastHeartbeat=now;
            NativeRpc.update(msg.app,msg.details.getBytes(StandardCharsets.UTF_8),msg.state.getBytes(StandardCharsets.UTF_8),msg.started);
            // Clear even on timeout or game kill, since SDK could have queued an update.
            activityLive=true;lastActivity=null;
            long deadline=now+3300;
            main.post(new Runnable(){
                @Override public void run(){
                    if(!running.get()||stopping||done.isDone()){if(running.get()&&!stopping)clearActivity();done.complete(4);return;}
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
    private void rememberApp(String app){
        if(!app.equals(lastApp)){
            lastApp=app;
            getSharedPreferences("rpc_cleanup",MODE_PRIVATE).edit().putString("last_app",app).apply();
        }
    }
    private void sendClear(String app){
        if(!sdkReady||app.isEmpty())return;
        try{NativeRpc.clearForApp(app);Log.i(TAG,"SDK clear requested; no remote acknowledgement API");}
        catch(Throwable e){Log.w(TAG,"SDK clear call failed",e);}
    }
    private void clearActivity(){
        activityLive=false;lastActivity=null;
        int generation=++clearGeneration;
        String app=lastApp;
        sendClear(app);
        // Bounded best-effort retry; the SDK does not return a clear acknowledgement.
        for(long delay:new long[]{1000L,2500L})main.postDelayed(()->{
            if(running.get()&&generation==clearGeneration)sendClear(app);
        },delay);
    }
    private void gracefulStop(){
        if(stopping)return;
        stopping=true;
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(activeSocket!=null)activeSocket.close();}catch(IOException ignored){}
        clearActivity();status("Stopping: clear requested");
        // Keep the SDK and its callback pump alive while the clear is dispatched.
        main.postDelayed(()->{if(running.get())stopSelf();},3500);
    }
    @Override public void onDestroy(){
        running.set(false);
        main.removeCallbacksAndMessages(null);
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(activeSocket!=null)activeSocket.close();}catch(IOException ignored){}
        ++clearGeneration;
        if(!stopping&&activityLive)sendClear(lastApp);
        if(sdkReady)try{NativeRpc.shutdown();}catch(Throwable e){Log.w(TAG,"Shutdown failed",e);}
        sdkReady=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
