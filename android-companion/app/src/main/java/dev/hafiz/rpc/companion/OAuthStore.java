package dev.hafiz.rpc.companion;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Device-local, app-private encrypted credentials. No backup or token logging. */
final class OAuthStore {
    private static final String ALIAS="craftrelay_oauth_v1";
    private static final byte[] AAD="craftrelay:1582398046057140328:v1".getBytes(StandardCharsets.UTF_8);
    static final class Session {
        final String access,refresh;
        final long expires;
        Session(String a,String r,long e){access=a;refresh=r;expires=e;}
        String usableAccess(){return expires>System.currentTimeMillis()+60000L?access:"";}
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("oauth_session_v1",Context.MODE_PRIVATE);}
    private static SecretKey key(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("OAuth storage key missing");
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    static boolean exists(Context c){return prefs(c).contains("session");}
    static Session load(Context c) throws Exception {
        String encoded=prefs(c).getString("session",null);
        if(encoded==null)return null;
        byte[] data=Base64.decode(encoded,Base64.NO_WRAP);
        if(data.length<29)throw new IllegalStateException("Invalid encrypted OAuth record");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,data,0,12));
        cipher.updateAAD(AAD);
        JSONObject obj=new JSONObject(new String(cipher.doFinal(data,12,data.length-12),StandardCharsets.UTF_8));
        String access=obj.getString("access"),refresh=obj.getString("refresh");
        if(access.isEmpty()||refresh.isEmpty())throw new IllegalStateException("Incomplete OAuth record");
        return new Session(access,refresh,obj.getLong("expires"));
    }
    static boolean save(Context c,String access,String refresh,int expiresIn) throws Exception {
        if(access.isEmpty()||refresh.isEmpty()||expiresIn<=0)return false;
        JSONObject obj=new JSONObject().put("access",access).put("refresh",refresh)
            .put("expires",System.currentTimeMillis()+1000L*expiresIn);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(AAD);
        byte[] iv=cipher.getIV(),body=cipher.doFinal(obj.toString().getBytes(StandardCharsets.UTF_8));
        if(iv.length!=12)throw new IllegalStateException("Unexpected GCM IV");
        byte[] data=new byte[iv.length+body.length];
        System.arraycopy(iv,0,data,0,iv.length);System.arraycopy(body,0,data,iv.length,body.length);
        return prefs(c).edit().putString("session",Base64.encodeToString(data,Base64.NO_WRAP)).commit();
    }
    static boolean forget(Context c) throws Exception {
        boolean removed=prefs(c).edit().remove("session").commit();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))ks.deleteEntry(ALIAS);
        return removed;
    }
}
