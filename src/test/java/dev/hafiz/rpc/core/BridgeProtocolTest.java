package dev.hafiz.rpc.core;

import dev.hafiz.rpc.wire.BridgeProtocol;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class BridgeProtocolTest {
    @Test void authenticatesAndRoundTrips()throws Exception{
        byte[] k=BridgeProtocol.key(BridgeProtocol.newCode());
        var bytes=new ByteArrayOutputStream();
        byte[] nonce=BridgeProtocol.serverHello(new DataOutputStream(bytes),k);
        assertArrayEquals(nonce,BridgeProtocol.clientHello(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),k));
        bytes.reset();
        BridgeProtocol.send(new DataOutputStream(bytes),k,nonce,new BridgeProtocol.Message(false,"1582398046057140328","Playing","Overworld",123));
        var message=BridgeProtocol.receive(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),k,nonce);
        assertEquals("Overworld",message.state);assertEquals(123,message.started);
        bytes.reset();BridgeProtocol.reply(new DataOutputStream(bytes),k,nonce,0);
        assertEquals(0,BridgeProtocol.readReply(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),k,nonce));
    }
    @Test void rejectsAlpha32Protocol()throws Exception{
        byte[] k=BridgeProtocol.key(BridgeProtocol.newCode());
        var bytes=new ByteArrayOutputStream();
        BridgeProtocol.serverHello(new DataOutputStream(bytes),k);
        byte[] old=bytes.toByteArray();old[3]=0x32;
        assertThrows(IOException.class,()->BridgeProtocol.clientHello(new DataInputStream(new ByteArrayInputStream(old)),k));
    }
    @Test void rejectsWrongKeyAndTampering()throws Exception{
        byte[] k=BridgeProtocol.key("00000000000000000000000000000000");
        byte[] wrong=BridgeProtocol.key("ffffffffffffffffffffffffffffffff");
        var bytes=new ByteArrayOutputStream();
        byte[] n=BridgeProtocol.serverHello(new DataOutputStream(bytes),k);
        assertThrows(IOException.class,()->BridgeProtocol.clientHello(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),wrong));
        bytes.reset();
        BridgeProtocol.send(new DataOutputStream(bytes),k,n,new BridgeProtocol.Message(true,"1582398046057140328","","",0));
        byte[] tampered=bytes.toByteArray();tampered[tampered.length-1]^=1;
        assertThrows(IOException.class,()->BridgeProtocol.receive(new DataInputStream(new ByteArrayInputStream(tampered)),k,n));
    }
}
