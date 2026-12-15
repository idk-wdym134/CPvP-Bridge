package dev.hafiz.rpc.core;

import dev.hafiz.rpc.wire.BridgeProtocol;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

/** One daemon worker: one attempt per explicit enable; failure is latched until manual retry. */
public final class PresenceWorker {
    private static final Logger LOG=Logger.getLogger("Minecraft Rich Presence");
    private record Request(String app,String key,Presence value,boolean enabled,long attempt){}
    private record Outcome(long attempt,String status,boolean failed){}
    @FunctionalInterface interface Connector { Transport open(String app,String key)throws IOException; }
    private final AtomicReference<Request> desired=new AtomicReference<>(new Request("","",null,false,0));
    private final ScheduledExecutorService exec=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"minecraft-presence-worker");t.setDaemon(true);return t;
    });
    private final Connector connector;
    private final boolean android;
    private Transport transport;
    private Request sent,configuration;
    private volatile Outcome outcome=new Outcome(0,"Disabled",false);
    private long lastSend;
    public PresenceWorker(){this(AndroidBridge.isAndroid(),PresenceWorker::connect);}
    PresenceWorker(boolean android,Connector connector){
        this.android=android;this.connector=connector;
        exec.scheduleWithFixedDelay(this::stepSafely,0,5,TimeUnit.SECONDS);
    }
    private static Transport connect(String app,String key)throws IOException{
        if(AndroidBridge.isAndroid()){
            try{BridgeProtocol.key(key);}catch(IllegalArgumentException e){throw new IOException("Pair Android companion using /rpc pair CODE");}
            return new AndroidBridge(app,key);
        }
        if(!DesktopIpc.supported())throw new IOException("Unsupported desktop platform");
        return DesktopIpc.connect(app);
    }
    public synchronized void request(String app,String key,Presence value,boolean enabled,long attempt){
        Request r=new Request(app==null?"":app,key==null?"":key,value,enabled,attempt);
        Request old=desired.getAndSet(r);
        if(!sameConfig(old,r)){
            if(outcome.attempt()!=attempt||!outcome.failed()){
                outcome=new Outcome(attempt,enabled?"Connecting...":"Disabled",false);
            }
            try{exec.execute(this::stepSafely);}catch(RejectedExecutionException ignored){}
        }
    }
    public boolean failed(){
        Outcome o=outcome;return o.failed()&&o.attempt()==desired.get().attempt();
    }
    public String status(){
        Outcome o=outcome;Request r=desired.get();
        return o.attempt()==r.attempt()?o.status():r.enabled()?"Connecting...":"Disabled";
    }
    private static boolean sameConfig(Request a,Request b){
        return a!=null&&a.attempt()==b.attempt()&&a.enabled()==b.enabled()&&a.app().equals(b.app())&&a.key().equals(b.key());
    }
    private synchronized void report(Request r,String next,boolean failed){
        if(!sameConfig(r,desired.get()))return;
        if(outcome.failed()&&outcome.attempt()==r.attempt())return;
        if(!next.equals(outcome.status()))LOG.info("[RPC] "+next);
        outcome=new Outcome(r.attempt(),next,failed);
    }
    private void closeTransport(boolean clear){
        if(transport!=null){
            if(clear)try{transport.clear();}catch(Exception ignored){}
            try{transport.close();}catch(Exception ignored){}
        }
        transport=null;sent=null;lastSend=0;
    }
    private void stepSafely(){
        Request r=desired.get();
        try{step(r);}catch(Exception e){
            // An SDK update might have been accepted even if the reply was lost.
            closeTransport(true);
            String reason=e instanceof java.net.ConnectException?"Start Android companion":e.getMessage();
            if(reason==null||reason.isBlank())reason=e.getClass().getSimpleName();
            report(r,"OFF: "+reason+"; enable manually",true);
        }
    }
    private void step(Request r)throws IOException{
        if(!sameConfig(configuration,r)){
            closeTransport(true);configuration=r;
        }
        if(!r.enabled()){report(r,"Disabled",false);return;}
        Outcome o=outcome;
        if(o.attempt()==r.attempt()&&o.failed())return;
        if(!r.app().matches("[0-9]{15,20}"))throw new IOException("Set valid Discord application ID");
        if(r.value()==null){closeTransport(true);return;}
        if(transport==null)transport=connector.open(r.app(),r.key());
        long now=System.nanoTime();
        long interval=TimeUnit.SECONDS.toNanos(android?10:30);
        if(!Objects.equals(sent,r)||now-lastSend>=interval){
            transport.update(r.value());sent=r;lastSend=System.nanoTime();
        }
        report(r,android?"Connected (Android SDK acknowledged)":"Connected (desktop IPC)",false);
    }
    public void stop(){
        Request r=desired.get();request(r.app(),r.key(),null,false,r.attempt()+1);
        try{exec.execute(()->closeTransport(true));}catch(RejectedExecutionException ignored){}
        exec.shutdown();
        // Bounded grace period only during game shutdown; watchdog covers abrupt death.
        try{exec.awaitTermination(1200,TimeUnit.MILLISECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
}
