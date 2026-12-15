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
        TextView title=new TextView(this);title.setText("Minecraft RPC Companion - Alpha 3.2");title.setTextSize(22);layout.addView(title);
        TextView instructions=new TextView(this);instructions.setText("Sign in to Discord and enable activity sharing. Start the bridge, then switch to Minecraft and use /rpc pair CODE and /rpc on. Do not share the pairing code.");layout.addView(instructions);
        String code=pairingCode(this);
        TextView key=new TextView(this);key.setText(code);key.setTextIsSelectable(true);layout.addView(key);
        Button copy=new Button(this);copy.setText("Copy pairing code");copy.setOnClickListener(v->{
            ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("RPC local pairing code",code));
        });layout.addView(copy);
        Button start=new Button(this);start.setText("Start bridge");start.setOnClickListener(v->{
            try{startForegroundService(new Intent(this,BridgeService.class));Toast.makeText(this,"Starting RPC bridge; check notification",Toast.LENGTH_SHORT).show();}
            catch(Exception e){Toast.makeText(this,"Unable to start bridge",Toast.LENGTH_LONG).show();}
        });layout.addView(start);
        Button stop=new Button(this);stop.setText("Stop bridge / Force clear");stop.setOnClickListener(v->{
            try{
                startForegroundService(new Intent(this,BridgeService.class).setAction(BridgeService.STOP_AND_CLEAR));
                Toast.makeText(this,"Clear requested; bridge stops after cleanup. Discord may retain stale activity.",Toast.LENGTH_LONG).show();
            }catch(Exception e){Toast.makeText(this,"Unable to request clear",Toast.LENGTH_LONG).show();}
        });layout.addView(stop);
        setContentView(layout,new ViewGroup.LayoutParams(-1,-1));
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    }
}
