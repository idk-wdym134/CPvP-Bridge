package dev.hafiz.rpc.core;

import com.google.gson.*;
import java.io.*;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Local Discord IPC. Unix desktop only in this alpha. All operations run on the RPC worker. */
public final class DesktopIpc implements Transport {
    private static final int LIMIT = 1024 * 1024;
    private final SocketChannel channel;
    private DesktopIpc(SocketChannel channel) { this.channel = channel; }

    public static boolean supported() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String vm = System.getProperty("java.vm.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("java.home", "");
        boolean android = System.getenv("ANDROID_ROOT") != null
            || System.getenv("ANDROID_DATA") != null || vm.contains("dalvik")
            || vm.contains("art ") || home.startsWith("/data/");
        return !android && (os.contains("linux") || os.contains("mac"));
    }
    public static DesktopIpc connect(String applicationId) throws IOException {
        if (!supported()) throw new IOException("Native RPC transport unavailable on this platform");
        LinkedHashSet<Path> dirs = new LinkedHashSet<>();
        for (String key : List.of("XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP")) {
            String v = System.getenv(key);
            if (v != null && !v.isBlank()) dirs.add(Path.of(v));
        }
        dirs.add(Path.of("/tmp"));
        IOException failure = new IOException("Discord desktop IPC not found");
        for (Path dir : dirs) {
            for (Path root : List.of(dir, dir.resolve("app/com.discordapp.Discord"))) {
                for (int i=0; i<10; i++) {
                    Path path = root.resolve("discord-ipc-"+i);
                    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) continue;
                    try { return connectAt(path, applicationId); }
                    catch (IOException e) { failure = e; }
                }
            }
        }
        throw failure;
    }
    static DesktopIpc connectAt(Path path, String app) throws IOException {
        SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX);
        DesktopIpc ipc = new DesktopIpc(ch);
        try {
            ch.configureBlocking(false);
            ch.connect(UnixDomainSocketAddress.of(path));
            long deadline = deadline();
            while (!ch.finishConnect()) waitFor(ch, SelectionKey.OP_CONNECT, deadline);
            JsonObject hello = new JsonObject();
            hello.addProperty("v",1);
            hello.addProperty("client_id",app);
            ipc.send(0,hello.toString(),deadline);
            for (;;) {
                JsonObject msg = ipc.next(deadline);
                if ("ERROR".equals(str(msg,"evt"))) throw new IOException("Discord handshake rejected");
                if ("READY".equals(str(msg,"evt"))) return ipc;
            }
        } catch (IOException | RuntimeException e) {
            ch.close();
            if(e instanceof IOException io) throw io;
            throw new IOException("IPC handshake failed",e);
        }
    }
    private static long deadline() { return System.nanoTime()+TimeUnit.SECONDS.toNanos(4); }
    private static void waitFor(SocketChannel ch,int op,long deadline) throws IOException {
        long remaining = deadline-System.nanoTime();
        if (remaining <= 0) throw new IOException("Discord IPC timeout");
        try(Selector selector = Selector.open()) {
            ch.register(selector,op);
            if(selector.select(Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining)))==0
                && System.nanoTime()>=deadline) throw new IOException("Discord IPC timeout");
        }
    }
    private void read(ByteBuffer b,long end) throws IOException {
        while(b.hasRemaining()) {
            if(System.nanoTime()>=end) throw new IOException("Discord IPC timeout");
            int n=channel.read(b);
            if(n<0) throw new EOFException("Discord closed IPC");
            if(n==0) waitFor(channel,SelectionKey.OP_READ,end);
        }
    }
    private void write(ByteBuffer b,long end) throws IOException {
        while(b.hasRemaining()) {
            if(System.nanoTime()>=end) throw new IOException("Discord IPC timeout");
            if(channel.write(b)==0) waitFor(channel,SelectionKey.OP_WRITE,end);
        }
    }
    private void send(int op,String text,long end) throws IOException {
        byte[] data=text.getBytes(StandardCharsets.UTF_8);
        if(data.length>LIMIT) throw new IOException("IPC payload too large");
        ByteBuffer b=ByteBuffer.allocate(8+data.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(op).putInt(data.length).put(data).flip();
        write(b,end);
    }
    private JsonObject next(long end) throws IOException {
        for(;;) {
            ByteBuffer header=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            read(header,end); header.flip();
            int op=header.getInt(), size=header.getInt();
            if(size<0||size>LIMIT)throw new IOException("Invalid IPC frame size");
            ByteBuffer body=ByteBuffer.allocate(size);read(body,end);
            String raw=new String(body.array(),StandardCharsets.UTF_8);
            if(op==3){send(4,raw,end);continue;}
            if(op==4)continue;
            if(op==2)throw new IOException("Discord closed RPC connection");
            if(op!=1)throw new IOException("Unexpected IPC opcode");
            try{return JsonParser.parseString(raw).getAsJsonObject();}
            catch(RuntimeException e){throw new IOException("Invalid Discord IPC response",e);}
        }
    }
    private static String str(JsonObject j,String k) {
        return j.has(k)&&!j.get(k).isJsonNull()?j.get(k).getAsString():"";
    }
    private void set(JsonElement activity) throws IOException {
        String nonce=UUID.randomUUID().toString();
        JsonObject args=new JsonObject();
        args.addProperty("pid",ProcessHandle.current().pid());
        args.add("activity",activity);
        JsonObject cmd=new JsonObject();
        cmd.addProperty("cmd","SET_ACTIVITY");cmd.addProperty("nonce",nonce);cmd.add("args",args);
        long end=deadline();send(1,cmd.toString(),end);
        for(;;) {
            JsonObject msg=next(end);
            if(!nonce.equals(str(msg,"nonce")))continue;
            if("ERROR".equals(str(msg,"evt")))throw new IOException("Discord rejected SET_ACTIVITY");
            return;
        }
    }
    @Override public void update(Presence p)throws IOException {set(p.activity());}
    @Override public void clear()throws IOException {set(JsonNull.INSTANCE);}
    @Override public void close()throws IOException {channel.close();}
}
