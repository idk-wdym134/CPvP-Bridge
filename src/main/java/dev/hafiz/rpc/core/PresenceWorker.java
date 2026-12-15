package dev.hafiz.rpc.core;

import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

/** One daemon, bounded pending state (latest wins), rate-limited reconnect/update. */
public final class PresenceWorker {
    private static final Logger LOG=Logger.getLogger("Minecraft Rich Presence");
    private record Request(String app,Presence value,boolean enabled){}
    private final AtomicReference<Request> desired=new AtomicReference<>(new Request("",null,false));
    private final ScheduledExecutorService exec=Executors.newSingleThreadScheduledExecutor(r->{
        Thread t=new Thread(r,"minecraft-presence-worker");t.setDaemon(true);return t;
    });
    private Transport transport;
    private Request sent;
    private String app="";
    private volatile String status="Disabled";
    private long retryAt=0;
    public PresenceWorker() {exec.scheduleWithFixedDelay(this::step,0,5,TimeUnit.SECONDS);}
    public void request(String app,Presence value,boolean enabled){desired.set(new Request(app,value,enabled));}
    public String status(){return status;}
    private void closeTransport(boolean clear){
        if(transport!=null){
            if(clear)try{transport.clear();}catch(Exception ignored){}
            try{transport.close();}catch(Exception ignored){}
        }
        transport=null;sent=null;app="";
    }
    private void step(){
        Request r=desired.get();
        if(!r.enabled()){
            closeTransport(true);status="Disabled";retryAt=0;return;
        }
        if(!r.app().matches("[0-9]{15,22}")){
            closeTransport(true);status="Set a Discord application ID";return;
        }
        if(!DesktopIpc.supported()){
            closeTransport(false);status="Native transport not implemented for this platform";return;
        }
        if(transport!=null&&!app.equals(r.app()))closeTransport(true);
        if(r.value()==null){closeTransport(true);status="No activity";return;}
        if(System.nanoTime()<retryAt)return;
        try{
            if(transport==null){transport=DesktopIpc.connect(r.app());app=r.app();}
            if(!Objects.equals(sent,r)){
                transport.update(r.value());sent=r;
            }
            status="Connected (desktop IPC)";
        }catch(Exception e){
            closeTransport(false);
            retryAt=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
            status="Disconnected; retry in 30s";
            LOG.fine("Discord IPC unavailable: "+e.getMessage());
        }
    }
    public void stop(){
        desired.set(new Request("",null,false));
        try{exec.execute(()->closeTransport(true));}catch(RejectedExecutionException ignored){}
        exec.shutdown();
    }
}
