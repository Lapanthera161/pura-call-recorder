package local.pura;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

// FIX: opt-in automation through the companion's authenticated public receiver.
final class AutoStart {
    private static final String KEY="pura.start.v1";
    private static final String HANDLER="moe.shizuku.manager.receiver.ManualStartReceiver";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(KEY,0);}
    static boolean enabled(Context c){return prefs(c).contains("payload");}
    private static KeyStore store() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);return ks;
    }
    private static SecretKey key(boolean create) throws Exception {
        KeyStore ks=store();
        if(ks.containsAlias(KEY))return (SecretKey)ks.getKey(KEY,null);
        if(!create)throw new IllegalStateException();
        KeyGenerator kg=KeyGenerator.getInstance("AES","AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return kg.generateKey();
    }
    static boolean save(Context c,String token){
        if(!Startup.valid(token)||!App.self.trustedFork())return false;
        try{
            Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.ENCRYPT_MODE,key(true));
            byte[] data=aes.doFinal(token.getBytes(StandardCharsets.US_ASCII));
            return prefs(c).edit().putString("iv",Base64.encodeToString(aes.getIV(),Base64.NO_WRAP))
                .putString("payload",Base64.encodeToString(data,Base64.NO_WRAP)).commit();
        }catch(Exception e){return false;}
    }
    static void disable(Context c){
        prefs(c).edit().clear().apply();
        try{store().deleteEntry(KEY);}catch(Exception ignored){}
    }
    static boolean send(Context c){
        if(!enabled(c)||!App.self.trustedFork()||BootCheck.live()!=Setup.OFFLINE)return false;
        try{
            ComponentName receiver=new ComponentName(Setup.MANAGER,HANDLER);
            android.content.pm.ActivityInfo info=c.getPackageManager().getReceiverInfo(receiver,0);
            if(!info.enabled||!info.exported)return false;
            SharedPreferences p=prefs(c);
            Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,
                Base64.decode(p.getString("iv",""),Base64.NO_WRAP)));
            String token=new String(aes.doFinal(Base64.decode(p.getString("payload",""),Base64.NO_WRAP)),
                StandardCharsets.US_ASCII);
            if(!Startup.valid(token))return false;
            Intent cmd=new Intent(Setup.MANAGER+".START").setComponent(receiver).putExtra("auth",token);
            c.sendBroadcast(cmd);
            return true;
        }catch(Exception e){return false;}
    }
}
