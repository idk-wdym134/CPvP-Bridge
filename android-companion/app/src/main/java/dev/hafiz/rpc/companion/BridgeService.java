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
    private final String lastApp=BridgeProtocol.OAUTH_APP_ID;
    private int lastAuth=-1;
    private long authDeadline,nextReconnect,connectingSince;
    private static final long[] RETRY_DELAYS={5000L,15000L,30000L,60000L};
    private int reconnectAttempts;
    private int clearGeneration;
    static final String STOP_AND_CLEAR="dev.hafiz.rpc.STOP_AND_CLEAR";
    static final String UNLINK="dev.hafiz.rpc.UNLINK";
    private BridgeProtocol.Message lastActivity;
    private long lastNativeUpdate;
    private NotificationManager notifications;
    private String lastStatus="";
    private final Runnable pump=new Runnable(){
        @Override public void run(){
            if(!running.get())return;
            try{
                NativeRpc.pump();
                if(!stopping){
                    int auth=NativeRpc.authState();
                    if(auth!=lastAuth){
                        int previous=lastAuth;lastAuth=auth;
                        DiagnosticLog.note("SDK auth state "+previous+" -> "+auth);
                        if(auth==6)connectingSince=SystemClock.elapsedRealtime();
                        if(auth==1){
                            // Clear any stale activity in this authenticated session.
                            reconnectAttempts=0;nextReconnect=0;connectingSince=0;
                            clearActivity();status("Discord authorized; waiting for Minecraft");
                        }else{
                            ++clearGeneration;activityLive=false;lastActivity=null;
                            status(switch(auth){
                                case 0->"Authorize CraftRelay in Discord";
                                case 2->"Authorization failed or denied; restart bridge";
                                case 3->"OAuth update failed; restart bridge";
                                case 4->"Discord connection lost; retrying saved login";
                                case 5->"Token refresh failed; restart bridge or forget login if revoked";
                                default->"Connecting or refreshing saved Discord session";
                            });
                            if(auth==4&&nextReconnect==0)nextReconnect=SystemClock.elapsedRealtime()+RETRY_DELAYS[0];
                        }
                    }
                    long now=SystemClock.elapsedRealtime();
                    // Let the SDK handle transient reconnects. Only intervene if disconnected
                    // or stuck connecting for two minutes; never interrupt rotating token storage.
                    boolean stalled=auth==6&&connectingSince>0&&now-connectingSince>=120000L;
                    if((auth==4||stalled)&&now>=nextReconnect&&!NativeRpc.tokenBusy()){
                        int index=Math.min(reconnectAttempts,RETRY_DELAYS.length-1);
                        nextReconnect=now+RETRY_DELAYS[index];
                        reconnectAttempts=Math.min(reconnectAttempts+1,RETRY_DELAYS.length-1);
                        DiagnosticLog.note("Connection watchdog retry; next delay ms="+RETRY_DELAYS[index]);
                        NativeRpc.retryConnection();
                    }
                    // Only initial interactive authorization has a fixed deadline.
                    // A saved headless session survives offline periods until explicit Stop.
                    if(auth==0&&now>authDeadline){
                        status("Authorization timed out; saved login retained");
                        setBridgeRequested(false);gracefulStop();
                    }
                }
                if(!stopping&&activityLive&&SystemClock.elapsedRealtime()-lastHeartbeat>20000){
                    clearActivity();status("Heartbeat expired; clear requested");
                }
            }catch(Throwable e){DiagnosticLog.failure("BridgeService: SDK callback failure",e);stopSelf();return;}
            main.postDelayed(this,100);
        }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();
        DiagnosticLog.note("BridgeService.onCreate");
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("rpc","Minecraft Rich Presence",NotificationManager.IMPORTANCE_LOW));
    }
    private void setBridgeRequested(boolean enabled){
        getSharedPreferences("bridge_lifecycle",MODE_PRIVATE).edit().putBoolean("requested",enabled).commit();
    }
    private boolean bridgeRequested(){return getSharedPreferences("bridge_lifecycle",MODE_PRIVATE).getBoolean("requested",false);}
    @Override public void onTaskRemoved(Intent rootIntent){
        DiagnosticLog.note("Companion UI task removed; foreground bridge remains user-controlled");
        super.onTaskRemoved(rootIntent);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        boolean unlink=intent!=null&&UNLINK.equals(intent.getAction());
        boolean stop=unlink||(intent!=null&&STOP_AND_CLEAR.equals(intent.getAction()));
        DiagnosticLog.note(unlink?"BridgeService.onStartCommand: forget login":stop?"BridgeService.onStartCommand: stop":"BridgeService.onStartCommand: start");
        boolean restored=intent==null;
        if(stop)setBridgeRequested(false);
        if(running.get()){
            if(unlink)forgetLogin();
            if(stop)gracefulStop();
            return stopping?START_NOT_STICKY:START_STICKY;
        }
        // Android may recreate a killed sticky service without an Activity or intent.
        // Do not open a browser or restart an explicitly stopped/unlinked session.
        if(restored&&(!bridgeRequested()||!OAuthStore.exists(this))){
            DiagnosticLog.note("Headless restart skipped: no requested saved session");stopSelf();return START_NOT_STICKY;
        }
        if(!restored&&!stop)setBridgeRequested(true);
        if(restored)DiagnosticLog.note("Headless service recreated by Android; restoring saved login");
        try{
            DiagnosticLog.note("BridgeService: before startForeground");
            startForeground(NOTIFICATION,notification("Starting Discord SDK"));
            DiagnosticLog.note("BridgeService: foreground started");
            if(stop){if(unlink)forgetLogin();stopSelf();return START_NOT_STICKY;}
            sdkReady=true;
            DiagnosticLog.note("BridgeService: before NativeRpc.init");
            NativeRpc.init(this);
            DiagnosticLog.note("BridgeService: NativeRpc.init returned");
            authDeadline=SystemClock.elapsedRealtime()+120000;
            byte[] key=BridgeProtocol.key(MainActivity.pairingCode(this));
            running.set(true);main.post(pump);
            DiagnosticLog.note("BridgeService: callback pump scheduled");
            new Thread(()->serve(key),"minecraft-rpc-listener").start();
        }catch(Throwable e){DiagnosticLog.failure("BridgeService: SDK initialization failed",e);status("SDK initialization failed");stopSelf();}
        return running.get()?START_STICKY:START_NOT_STICKY;
    }
    private Notification notification(String state){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,BridgeService.class).setAction(STOP_AND_CLEAR),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"rpc").setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("CraftRelay Presence Engine").setContentText(state).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,"Stop bridge",stop).build()).build();
    }
    private void status(String text){
        if(!text.equals(lastStatus)){lastStatus=text;DiagnosticLog.note("Bridge status: "+text);try{notifications.notify(NOTIFICATION,notification(text));}catch(Throwable e){DiagnosticLog.failure("Notification update failed",e);}}
    }
    private void serve(byte[] key){
        try(ServerSocket server=new ServerSocket()){
            listener=server;
            if(!running.get())return;
            server.bind(new InetSocketAddress("127.0.0.1",BridgeProtocol.PORT),4);
            // The notification follows OAuth state, not just socket availability.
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
            if(!lastApp.equals(msg.app)){done.complete(3);return;}
            if(NativeRpc.authState()!=1){
                if(msg.clear){clearActivity();status("Clear deferred until authenticated reconnect");}
                done.complete(5);return;
            }
            if(msg.clear){
                boolean sent=clearActivity();
                status(sent?"Authenticated clear requested (Discord unverified)":"Authenticated clear failed; retry pending");
                done.complete(sent?0:6);return;
            }
            long now=SystemClock.elapsedRealtime();
            lastHeartbeat=now;
            if(activityLive&&same(lastActivity,msg)&&now-lastNativeUpdate<25000){
                done.complete(0);return;
            }
            ++clearGeneration; // Cancel old delayed clear attempts before a new update.
            lastHeartbeat=now;
            NativeRpc.update(msg.app,msg.details.getBytes(StandardCharsets.UTF_8),msg.state.getBytes(StandardCharsets.UTF_8),msg.started);
            // Clear even on timeout or game kill, since SDK could have queued an update.
            activityLive=true;lastActivity=null;
            long deadline=now+3300;
            main.post(new Runnable(){
                @Override public void run(){
                    if(!running.get()||stopping||done.isDone()){if(running.get()&&!stopping)clearActivity();done.complete(4);return;}
                    try{
                        if(NativeRpc.authState()!=1){clearActivity();done.complete(5);return;}
                        int result=NativeRpc.result();
                        if(result==0&&SystemClock.elapsedRealtime()<deadline){main.postDelayed(this,100);return;}
                        if(result==1){
                            lastActivity=msg;lastNativeUpdate=SystemClock.elapsedRealtime();
                            status("Authenticated Discord activity acknowledged");done.complete(0);
                        }else{
                            clearActivity();status(result==0?"Discord SDK timeout":"Discord SDK rejected activity");
                            done.complete(result==0?2:1);
                        }
                    }catch(Throwable e){clearActivity();status("SDK update failed");done.complete(1);}
                }
            });
        }catch(Throwable e){DiagnosticLog.failure("Activity update failed",e);clearActivity();done.complete(1);}
    }
    private boolean sendClear(String app){
        if(!sdkReady||NativeRpc.authState()!=1)return false;
        try{NativeRpc.clearForApp(app);Log.i(TAG,"Authenticated SDK clear requested; no remote acknowledgement API");return true;}
        catch(Throwable e){DiagnosticLog.failure("Authenticated SDK clear call failed",e);return false;}
    }
    private boolean clearActivity(){
        activityLive=false;lastActivity=null;
        int generation=++clearGeneration;
        boolean sent=sendClear(lastApp);
        for(long delay:new long[]{1000L,2500L,5000L})main.postDelayed(()->{
            if(running.get()&&generation==clearGeneration)sendClear(lastApp);
        },delay);
        return sent;
    }
    private void forgetLogin(){
        boolean ok=NativeRpc.forget(this);
        android.widget.Toast.makeText(this,ok?"Saved Discord login removed":"Unable to remove saved login; check log",android.widget.Toast.LENGTH_LONG).show();
    }
    private void gracefulStop(){
        if(stopping)return;
        setBridgeRequested(false);
        stopping=true;
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(activeSocket!=null)activeSocket.close();}catch(IOException ignored){}
        boolean sent=clearActivity();
        status(sent?"Stopping: authenticated clear requested":"Stopping: no authenticated clear available");
        // Pump clears before requesting the asynchronous disconnect.
        final long tokenDeadline=SystemClock.elapsedRealtime()+30000L;
        main.postDelayed(new Runnable(){
            @Override public void run(){
            if(!running.get())return;
            // Allow a rotating refresh token to reach encrypted storage before teardown.
            if(sdkReady&&NativeRpc.tokenBusy()&&SystemClock.elapsedRealtime()<tokenDeadline){main.postDelayed(this,250);return;}
            ++clearGeneration;
            try{
                if(NativeRpc.authState()==1)sendClear(lastApp);
                NativeRpc.disconnect();
                long deadline=SystemClock.elapsedRealtime()+5000;
                main.post(new Runnable(){
                    @Override public void run(){
                        if(!running.get())return;
                        try{
                            if(NativeRpc.disconnected()){status("Authenticated session disconnected");stopSelf();}
                            else if(SystemClock.elapsedRealtime()>=deadline){status("Disconnect timeout; stopping");stopSelf();}
                            else main.postDelayed(this,100);
                        }catch(Throwable e){Log.w(TAG,"Disconnect check failed",e);stopSelf();}
                    }
                });
            }catch(Throwable e){Log.w(TAG,"Disconnect failed",e);stopSelf();}
            }
        },sent?3500:0);
    }
    @Override public void onDestroy(){
        DiagnosticLog.note("BridgeService.onDestroy");
        running.set(false);
        main.removeCallbacksAndMessages(null);
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
        try{if(activeSocket!=null)activeSocket.close();}catch(IOException ignored){}
        ++clearGeneration;
        if(!stopping&&activityLive)sendClear(lastApp);
        if(sdkReady)try{NativeRpc.shutdown();}catch(Throwable e){DiagnosticLog.failure("SDK shutdown failed",e);}
        sdkReady=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
