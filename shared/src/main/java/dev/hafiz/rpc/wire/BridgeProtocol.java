package dev.hafiz.rpc.wire;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Local, versioned, bounded protocol. Pairing key is never transmitted. */
public final class BridgeProtocol {
    public static final int PORT=42719, MAGIC=0x48525034, MAX=1024;
    // Alpha 4 Android authorization is bound to the registered mobile redirect.
    public static final String OAUTH_APP_ID="1582398046057140328";
    private static final SecureRandom RANDOM=new SecureRandom();
    private BridgeProtocol(){}
    public static byte[] key(String code){
        if(code==null||!code.matches("[0-9a-fA-F]{32}"))throw new IllegalArgumentException("Invalid pairing code");
        byte[] k=new byte[16];
        for(int i=0;i<k.length;i++)k[i]=(byte)Integer.parseInt(code.substring(i*2,i*2+2),16);
        return k;
    }
    public static String newCode(){
        byte[] bytes=new byte[16];RANDOM.nextBytes(bytes);
        StringBuilder b=new StringBuilder();
        for(byte v:bytes){int n=v&255;b.append("0123456789abcdef".charAt(n>>>4)).append("0123456789abcdef".charAt(n&15));}
        return b.toString();
    }
    public static byte[] nonce(){byte[] b=new byte[32];RANDOM.nextBytes(b);return b;}
    private static byte[] sign(byte[] key,int role,byte[] nonce,byte[] body)throws IOException{
        try{
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            mac.update((byte)role);mac.update(nonce);return mac.doFinal(body);
        }catch(java.security.GeneralSecurityException e){throw new IOException("HMAC unavailable",e);}
    }
    private static byte[] read(DataInputStream in,int n)throws IOException{
        byte[] b=new byte[n];in.readFully(b);return b;
    }
    private static void verify(byte[] expected,byte[] actual)throws IOException{
        if(!MessageDigest.isEqual(expected,actual))throw new IOException("Pairing authentication failed");
    }
    public static byte[] serverHello(DataOutputStream out,byte[] key)throws IOException{
        byte[] n=nonce();out.writeInt(MAGIC);out.write(n);out.write(sign(key,1,n,new byte[0]));out.flush();return n;
    }
    public static byte[] clientHello(DataInputStream in,byte[] key)throws IOException{
        if(in.readInt()!=MAGIC)throw new IOException("Unsupported Android companion protocol");
        byte[] n=read(in,32);verify(sign(key,1,n,new byte[0]),read(in,32));return n;
    }
    public static final class Message {
        public final boolean clear;
        public final String app,details,state;
        public final long started;
        public Message(boolean clear,String app,String details,String state,long started){
            this.clear=clear;this.app=app;this.details=details;this.state=state;this.started=started;
        }
    }
    private static byte[] encode(Message m)throws IOException{
        if(m.app==null||!m.app.matches("[0-9]{15,20}"))throw new IOException("Invalid application ID");
        if(m.details==null||m.state==null||m.details.getBytes(StandardCharsets.UTF_8).length>128||
                m.state.getBytes(StandardCharsets.UTF_8).length>128||m.started<0)throw new IOException("Invalid activity");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeBoolean(m.clear);out.writeUTF(m.app);out.writeUTF(m.details);out.writeUTF(m.state);out.writeLong(m.started);
        return bytes.toByteArray();
    }
    private static Message decode(byte[] data)throws IOException{
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
        Message m=new Message(in.readBoolean(),in.readUTF(),in.readUTF(),in.readUTF(),in.readLong());
        if(in.available()!=0)throw new IOException("Trailing activity data");
        encode(m);return m;
    }
    public static void send(DataOutputStream out,byte[] key,byte[] nonce,Message message)throws IOException{
        byte[] body=encode(message);
        out.writeInt(body.length);out.write(body);out.write(sign(key,2,nonce,body));out.flush();
    }
    public static Message receive(DataInputStream in,byte[] key,byte[] nonce)throws IOException{
        int length=in.readInt();if(length<1||length>MAX)throw new IOException("Invalid bridge frame");
        byte[] body=read(in,length);verify(sign(key,2,nonce,body),read(in,32));return decode(body);
    }
    public static void reply(DataOutputStream out,byte[] key,byte[] nonce,int status)throws IOException{
        byte[] body={(byte)status};out.write(body);out.write(sign(key,3,nonce,body));out.flush();
    }
    public static int readReply(DataInputStream in,byte[] key,byte[] nonce)throws IOException{
        byte[] body=read(in,1);verify(sign(key,3,nonce,body),read(in,32));return body[0]&255;
    }
}
