package dev.hafiz.rpc.core;

import dev.hafiz.rpc.wire.BridgeProtocol;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

/** One daemon worker, latest state wins; all network I/O off the Minecraft thread. */
public final class PresenceWorker {
    private static final Logger LOG=Logger.getLogger("Minecraft Rich Presence");
    private record Request(String app,String key,Presence value,boolean enabled){}
    private final AtomicReference<Request> desired=new AtomicReference<>(new Request("","",null,false));
    private final ScheduledExecutorService exec=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"minecraft-presence-worker");t.setDaemon(true);return t;
    });
    private Transport transport;
    private Request sent, configuration;
    private volatile String status="Disabled";
    private volatile boolean reconnect;
    private long retryAt,lastSend;
    public PresenceWorker(){exec.scheduleWithFixedDelay(this::stepSafely,0,5,TimeUnit.SECONDS);}
    public void request(String app,String key,Presence value,boolean enabled){
        Request r=new Request(app==null?"":app,key==null?"":key,value,enabled);
        Request old=desired.getAndSet(r);
        if(!sameConfig(old,r)){
            status=enabled?"Enabled; checking transport":"Disabled";
        }
    }
    public void reconnect(){reconnect=true;if(desired.get().enabled())status="Reconnect requested";}
    public String status(){return desired.get().enabled()?status:"Disabled";}
    private static boolean sameConfig(Request a,Request b){
        return a!=null&&a.enabled()==b.enabled()&&a.app().equals(b.app())&&a.key().equals(b.key());
    }
    private void report(String next){
        if(!next.equals(status)){status=next;LOG.info("[RPC] "+next);}
    }
    private void closeTransport(boolean clear){
        if(transport!=null){
            if(clear)try{transport.clear();}catch(Exception ignored){}
            try{transport.close();}catch(Exception ignored){}
        }
        transport=null;sent=null;lastSend=0;
    }
    private void stepSafely(){
        try{step();}catch(Exception e){closeTransport(false);retryAt=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);report("RPC error; retry in 30s");}
    }
    private void step(){
        Request r=desired.get();
        if(!sameConfig(configuration,r)||reconnect){
            closeTransport(true);configuration=r;retryAt=0;reconnect=false;
        }
        if(!r.enabled()){report("Disabled");return;}
        if(!r.app().matches("[0-9]{15,20}")){report("Set a valid Discord application ID");return;}
        boolean android=AndroidBridge.isAndroid();
        if(android){
            try{BridgeProtocol.key(r.key());}catch(IllegalArgumentException e){report("Android: start companion, then /rpc pair CODE");return;}
        }else if(!DesktopIpc.supported()){
            report("Native transport not implemented for this desktop platform");return;
        }
        if(r.value()==null){closeTransport(true);report("No activity");return;}
        long now=System.nanoTime();
        if(retryAt!=0&&now-retryAt<0)return;
        try{
            if(transport==null){
                transport=android?new AndroidBridge(r.app(),r.key()):DesktopIpc.connect(r.app());
            }
            long interval=TimeUnit.SECONDS.toNanos(android?10:30);
            if(!Objects.equals(sent,r)||now-lastSend>=interval){
                transport.update(r.value());sent=r;lastSend=System.nanoTime();
            }
            report(android?"Connected (Android SDK acknowledged)":"Connected (desktop IPC)");
        }catch(Exception e){
            closeTransport(false);retryAt=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
            String reason=e instanceof java.net.ConnectException?"Start Android companion":e.getMessage();
            if(reason==null||reason.isBlank())reason=e.getClass().getSimpleName();
            report("Disconnected; "+reason+"; retry in 30s");
        }
    }
    public void stop(){
        desired.set(new Request("","",null,false));
        try{exec.execute(()->closeTransport(true));}catch(RejectedExecutionException ignored){}
        exec.shutdown();
    }
}
