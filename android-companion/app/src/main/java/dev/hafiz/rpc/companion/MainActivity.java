package dev.hafiz.rpc.companion;

import android.app.Activity;
import android.app.AlertDialog;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.os.Bundle;
import android.content.*;
import android.widget.*;
import android.view.ViewGroup;
import dev.hafiz.rpc.wire.BridgeProtocol;

public final class MainActivity extends Activity {
    private static final int EXPORT_LOG=4271;
    static String pairingCode(Context c){
        var prefs=c.getSharedPreferences("pairing",MODE_PRIVATE);
        String key=prefs.getString("code",null);
        if(key==null){key=BridgeProtocol.newCode();prefs.edit().putString("code",key).commit();}
        return key;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        DiagnosticLog.init(this);
        DiagnosticLog.note("MainActivity: before setEngineActivity");
        try{
            com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(this);
            DiagnosticLog.note("MainActivity: setEngineActivity returned");
        }catch(Throwable error){DiagnosticLog.failure("Engine activity registration failed",error);}
        DiagnosticLog.browserInfo(this);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(28,28,28,28);
        TextView title=new TextView(this);title.setText("CraftRelay Companion - Alpha 4.2");title.setTextSize(22);layout.addView(title);
        TextView instructions=new TextView(this);instructions.setText("Link Discord using the official authorization screen. Wait for the notification Discord authorized; then open Minecraft with the matching Alpha 4 JAR. Pair if needed and use /rpc on. The OAuth session ends when the bridge stops. No passwords or tokens are requested.");layout.addView(instructions);
        String code=pairingCode(this);
        TextView key=new TextView(this);key.setText(code);key.setTextIsSelectable(true);layout.addView(key);
        Button copy=new Button(this);copy.setText("Copy pairing code");copy.setOnClickListener(v->{
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("RPC local pairing code",code));
        });layout.addView(copy);
        Button start=new Button(this);start.setText("Link Discord / Start bridge");start.setOnClickListener(v->{
            DiagnosticLog.note("UI: Link Discord / Start bridge pressed");
            DiagnosticLog.browserInfo(this);
            try{OAuthApiCheck.verify();startForegroundService(new Intent(this,BridgeService.class));DiagnosticLog.note("UI: startForegroundService returned");Toast.makeText(this,"Authorizing Discord; check notification",Toast.LENGTH_SHORT).show();}
            catch(Throwable e){DiagnosticLog.failure("UI: unable to start bridge",e);Toast.makeText(this,"Unable to start bridge; export latestlog.txt",Toast.LENGTH_LONG).show();}
        });layout.addView(start);
        Button stop=new Button(this);stop.setText("Clear & disconnect bridge");stop.setOnClickListener(v->{
            try{
                startForegroundService(new Intent(this,BridgeService.class).setAction(BridgeService.STOP_AND_CLEAR));
                Toast.makeText(this,"Stopping authenticated session; Discord removal still needs testing.",Toast.LENGTH_LONG).show();
            }catch(Exception e){Toast.makeText(this,"Unable to request clear",Toast.LENGTH_LONG).show();}
        });layout.addView(stop);
        TextView help=new TextView(this);
        help.setText("After a crash, reopen the app without pressing Link Discord again, then export latestlog.txt.");
        layout.addView(help);
        Button view=new Button(this);view.setText("View latestlog.txt");view.setOnClickListener(v->viewLog());layout.addView(view);
        Button copyLog=new Button(this);copyLog.setText("Copy log");copyLog.setOnClickListener(v->copyLog());layout.addView(copyLog);
        Button export=new Button(this);export.setText("Export latestlog.txt");export.setOnClickListener(v->exportLog());layout.addView(export);
        ScrollView scroll=new ScrollView(this);scroll.addView(layout);
        setContentView(scroll,new ViewGroup.LayoutParams(-1,-1));
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    }
    @Override protected void onResume(){
        super.onResume();DiagnosticLog.note("MainActivity.onResume");
    }
    @Override protected void onPause(){
        DiagnosticLog.note("MainActivity.onPause");super.onPause();
    }
    private void viewLog(){
        try{
            TextView text=new TextView(this);text.setText(DiagnosticLog.snapshot());text.setTextIsSelectable(true);
            text.setTextSize(12);text.setPadding(16,16,16,16);
            ScrollView scroll=new ScrollView(this);scroll.addView(text);
            new AlertDialog.Builder(this).setTitle("latestlog.txt").setView(scroll).setPositiveButton("Close",null).show();
        }catch(Throwable e){DiagnosticLog.failure("View log failed",e);Toast.makeText(this,"Unable to view log",Toast.LENGTH_SHORT).show();}
    }
    private void copyLog(){
        try{
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("CraftRelay latestlog.txt",DiagnosticLog.snapshot()));
            Toast.makeText(this,"Log copied",Toast.LENGTH_SHORT).show();
        }catch(Throwable e){DiagnosticLog.failure("Copy log failed",e);Toast.makeText(this,"Unable to copy log",Toast.LENGTH_SHORT).show();}
    }
    private void exportLog(){
        try{
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");intent.putExtra(Intent.EXTRA_TITLE,"latestlog.txt");
            startActivityForResult(intent,EXPORT_LOG);
        }catch(Throwable e){DiagnosticLog.failure("Document picker failed",e);Toast.makeText(this,"Use Copy log instead",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_LOG||result!=RESULT_OK||data==null||data.getData()==null)return;
        try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
            if(out==null)throw new java.io.IOException("No output stream");
            out.write(DiagnosticLog.snapshot().getBytes(StandardCharsets.UTF_8));out.flush();
            Toast.makeText(this,"latestlog.txt exported",Toast.LENGTH_SHORT).show();
        }catch(Throwable e){DiagnosticLog.failure("Export log failed",e);Toast.makeText(this,"Export failed; use Copy log",Toast.LENGTH_LONG).show();}
    }
}

