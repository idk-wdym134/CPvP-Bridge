package dev.hafiz.rpc.companion;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Local, bounded diagnostics. Only fixed stage names and stack frames, never OAuth data. */
final class DiagnosticLog {
    private static final int LIMIT=256*1024;
    private static File file;
    private static boolean initialized;
    private DiagnosticLog(){}
    static synchronized void init(Context context){
        if(initialized)return;
        file=new File(context.getFilesDir(),"latestlog.txt");
        initialized=true;
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{failure("Uncaught Java exception",error);}
            finally{
                if(previous!=null)previous.uncaughtException(thread,error);
                else android.os.Process.killProcess(android.os.Process.myPid());
            }
        });
        note("=== CraftRelay Companion 0.1.0-alpha.4.3 process start ===");
        note("Android API "+Build.VERSION.SDK_INT+"; device "+Build.MANUFACTURER+" "+Build.MODEL+
             "; ABI "+String.join(",",Build.SUPPORTED_ABIS)+"; PID "+android.os.Process.myPid());
        previousExit(context);
    }
    private static void previousExit(Context context){
        if(Build.VERSION.SDK_INT<30)return;
        try{
            ActivityManager manager=context.getSystemService(ActivityManager.class);
            var prefs=context.getSharedPreferences("diagnostic_state",Context.MODE_PRIVATE);
            long seen=prefs.getLong("last_exit_seen",0), newest=seen;
            for(ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(null,0,5)){
                long time=exit.getTimestamp();
                if(time<=seen)continue;
                String reason=switch(exit.getReason()){
                    case ApplicationExitInfo.REASON_CRASH->"JAVA_CRASH";
                    case ApplicationExitInfo.REASON_CRASH_NATIVE->"NATIVE_CRASH";
                    case ApplicationExitInfo.REASON_ANR->"ANR";
                    case ApplicationExitInfo.REASON_LOW_MEMORY->"LOW_MEMORY";
                    case ApplicationExitInfo.REASON_SIGNALED->"SIGNALED";
                    case ApplicationExitInfo.REASON_USER_REQUESTED->"USER_REQUESTED";
                    default->"OTHER";
                };
                note("Previous process exit: "+new Date(time)+" reason="+reason+
                     " ("+exit.getReason()+") status="+exit.getStatus()+" importance="+exit.getImportance()+
                     " pssKiB="+exit.getPss()+" rssKiB="+exit.getRss());
                newest=Math.max(newest,time);
            }
            prefs.edit().putLong("last_exit_seen",newest).apply();
        }catch(Throwable error){failure("Previous process exit query failed",error);}
    }
    static void browserInfo(Context context){
        try{
            var pm=context.getPackageManager();
            Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse("https://discord.com"));
            view.addCategory(Intent.CATEGORY_BROWSABLE);
            ResolveInfo browser=pm.resolveActivity(view,0);
            note("Browser resolver: "+(browser==null||browser.activityInfo==null?"none":browser.activityInfo.packageName));
            note("Visible Custom Tabs providers: "+pm.queryIntentServices(new Intent("android.support.customtabs.action.CustomTabsService"),0).size());
        }catch(Throwable error){failure("Browser diagnostic query failed",error);}
    }
    static synchronized void note(String message){
        try{
            if(file==null)return;
            String line=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.ROOT).format(new Date())+
                        " ["+Thread.currentThread().getId()+"] "+message+"\n";
            Log.i("CraftRelayDiag",message);
            append(line);
        }catch(Throwable ignored){}
    }
    static synchronized void failure(String stage,Throwable error){
        try{
            StringBuilder out=new StringBuilder(stage);
            // Omit Throwable messages, request bodies, extras and URLs that may contain OAuth data.
            Throwable current=error;
            for(int n=0;current!=null&&n<5;n++,current=current.getCause()){
                out.append("\n  ").append(current.getClass().getName());
                // Extract only a JVM method signature and class, never a raw exception message.
                if(current instanceof NoSuchMethodError && current.getMessage()!=null){
                    var m=java.util.regex.Pattern.compile("No (?:static |virtual |interface )?method ([A-Za-z0-9_$<>]+\\([A-Za-z0-9_/$;\\[\\]]*\\)[A-Za-z0-9_/$;\\[\\]]+) in class (L[A-Za-z0-9_/$]+;)").matcher(current.getMessage());
                    if(m.find())out.append("\n    Missing method: ").append(m.group(2)).append("->").append(m.group(1));
                }
                StackTraceElement[] trace=current.getStackTrace();
                for(int i=0;i<Math.min(trace.length,64);i++)out.append("\n    at ").append(trace[i]);
            }
            note(out.toString());
        }catch(Throwable ignored){}
    }
    private static void append(String line)throws IOException{
        byte[] data=line.getBytes(StandardCharsets.UTF_8);
        if(file.isFile()&&file.length()+data.length>LIMIT){
            byte[] tail;
            try(RandomAccessFile in=new RandomAccessFile(file,"r")){
                int count=(int)Math.min(in.length(),LIMIT/2);
                tail=new byte[count];in.seek(in.length()-count);in.readFully(tail);
            }
            int start=0;while(start<tail.length&&tail[start]!='\n')start++;
            if(start<tail.length)start++;
            try(FileOutputStream out=new FileOutputStream(file,false)){
                out.write("[Earlier log entries rotated]\n".getBytes(StandardCharsets.UTF_8));
                out.write(tail,start,tail.length-start);out.getFD().sync();
            }
        }
        try(FileOutputStream out=new FileOutputStream(file,true)){
            out.write(data);
            // Persist the checkpoint before potentially crashing JNI calls.
            out.getFD().sync();
        }
    }
    static synchronized String snapshot()throws IOException{
        if(file==null||!file.isFile())return "No diagnostic log recorded yet.\n";
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            int count=(int)Math.min(in.length(),LIMIT);
            byte[] data=new byte[count];in.seek(in.length()-count);in.readFully(data);
            return new String(data,StandardCharsets.UTF_8);
        }
    }
}
