package dev.hafiz.rpc.core;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class PresenceWorkerTest {
    private static void waitFor(java.util.function.BooleanSupplier test)throws InterruptedException{
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(9);
        while(!test.getAsBoolean()&&System.nanoTime()<deadline)Thread.sleep(10);
        assertTrue(test.getAsBoolean(),"worker did not reach expected state");
    }
    @Test void failureLatchesAndManualEnableRetries()throws Exception{
        AtomicInteger opens=new AtomicInteger();
        AtomicInteger clears=new AtomicInteger();
        PresenceWorker worker=new PresenceWorker(true,(app,key)->{
            if(opens.incrementAndGet()==1)throw new IOException("Test bridge unavailable");
            return new Transport(){
                public void update(Presence p){}
                public void clear(){clears.incrementAndGet();}
                public void close(){}
            };
        });
        try{
            Presence p=new Presence("Playing","Menu",1);
            worker.request("1582398046057140328","",p,true,1);
            waitFor(worker::failed);
            assertTrue(worker.status().startsWith("OFF:"));
            worker.request("1582398046057140328","",new Presence("Playing","World",2),true,1);
            assertEquals(1,opens.get());
            assertTrue(worker.failed());
            worker.request("1582398046057140328","",p,true,2);
            waitFor(()->worker.status().startsWith("Connected"));
            assertEquals(2,opens.get());
            worker.request("1582398046057140328","",null,false,3);
            waitFor(()->clears.get()>0);
            assertFalse(worker.failed());
        }finally{worker.stop();}
    }
    @Test void failedAndroidClearRetriesWithoutRepublishing()throws Exception{
        AtomicInteger updates=new AtomicInteger(), clears=new AtomicInteger();
        PresenceWorker worker=new PresenceWorker(true,(app,key)->new Transport(){
            public void update(Presence p){updates.incrementAndGet();}
            public void clear()throws IOException{if(clears.incrementAndGet()==1)throw new IOException("Test clear failure");}
            public void close(){}
        });
        try{
            worker.request("1582398046057140328","",new Presence("Playing","World",1),true,1);
            waitFor(()->worker.status().startsWith("Connected"));
            worker.request("1582398046057140328","",null,false,2);
            waitFor(()->worker.status().contains("clear sent"));
            assertEquals(2,clears.get());
            assertEquals(1,updates.get());
            assertFalse(worker.failed());
        }finally{worker.stop();}
    }
}
