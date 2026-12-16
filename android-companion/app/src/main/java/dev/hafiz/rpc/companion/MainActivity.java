package dev.hafiz.rpc.companion;

import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.widget.*;
import android.view.ViewGroup;
import dev.hafiz.rpc.wire.BridgeProtocol;

public final class MainActivity extends Activity {
    static String pairingCode(Context c){
        var prefs=c.getSharedPreferences("pairing",MODE_PRIVATE);
        String key=prefs.getString("code",null);
        if(key==null){key=BridgeProtocol.newCode();prefs.edit().putString("code",key).commit();}
        return key;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(this);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(28,28,28,28);
        TextView title=new TextView(this);title.setText("CraftRelay Companion - Alpha 4 OAuth");title.setTextSize(22);layout.addView(title);
        TextView instructions=new TextView(this);instructions.setText("Link Discord using the official authorization screen. Wait for the notification Discord authorized; then open Minecraft with the matching Alpha 4 JAR. Pair if needed and use /rpc on. The OAuth session ends when the bridge stops. No passwords or tokens are requested.");layout.addView(instructions);
        String code=pairingCode(this);
        TextView key=new TextView(this);key.setText(code);key.setTextIsSelectable(true);layout.addView(key);
        Button copy=new Button(this);copy.setText("Copy pairing code");copy.setOnClickListener(v->{
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("RPC local pairing code",code));
        });layout.addView(copy);
        Button start=new Button(this);start.setText("Link Discord / Start bridge");start.setOnClickListener(v->{
            try{startForegroundService(new Intent(this,BridgeService.class));Toast.makeText(this,"Authorizing Discord; check notification",Toast.LENGTH_SHORT).show();}
            catch(Exception e){Toast.makeText(this,"Unable to start bridge",Toast.LENGTH_LONG).show();}
        });layout.addView(start);
        Button stop=new Button(this);stop.setText("Clear & disconnect bridge");stop.setOnClickListener(v->{
            try{
                startForegroundService(new Intent(this,BridgeService.class).setAction(BridgeService.STOP_AND_CLEAR));
                Toast.makeText(this,"Stopping authenticated session; Discord removal still needs testing.",Toast.LENGTH_LONG).show();
            }catch(Exception e){Toast.makeText(this,"Unable to request clear",Toast.LENGTH_LONG).show();}
        });layout.addView(stop);
        setContentView(layout,new ViewGroup.LayoutParams(-1,-1));
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    }
}
