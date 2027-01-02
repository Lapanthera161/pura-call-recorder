package local.pura;

import android.content.Context;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

// FIX: only a confirmed voice vector, encrypted in the app's non-backup directory.
// No audio, numbers or transcript text are written here.
final class SpeechStore {
    private static final String ALIAS="pura.voice.titanet.v1";
    private final AtomicFile file;
    SpeechStore(Context ctx){file=new AtomicFile(new File(ctx.getNoBackupFilesDir(),"my-voice.bin"));}
    boolean exists(){return file.getBaseFile().isFile();}
    private SecretKey key(boolean create) throws Exception {return key(ALIAS,create);}
    // FIX: transcripts and the optional voice profile use independent Keystore keys.
    static synchronized SecretKey key(String alias,boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        SecretKey key=(SecretKey)ks.getKey(alias,null);
        if(key!=null || !create)return key;
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    // FIX: match only the random IV of the currently saved profile, never a biometric digest.
    String tag()throws IOException{
        if(!exists())return "";
        try(DataInputStream in=new DataInputStream(file.openRead())){
            byte[] iv=new byte[12];in.readFully(iv);
            return java.util.Base64.getEncoder().encodeToString(iv);
        }
    }
    float[] read() throws Exception {
        if(!exists())return null;
        byte[] all=file.readFully();
        if(all.length!=12+192*4+16)throw new IOException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,all,0,12));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(c.doFinal(all,12,all.length-12)));
        float[] v=new float[192];
        for(int i=0;i<v.length;i++)v[i]=in.readFloat();
        return SpeechRules.unit(v);
    }
    void write(float[] v) throws Exception {
        if(v==null || v.length!=192 || SpeechRules.unit(v)==null)throw new IOException();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream buf=new DataOutputStream(data);
        for(float x:v)buf.writeFloat(x);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] sealed=c.doFinal(data.toByteArray());
        if(c.getIV().length!=12)throw new IOException();
        FileOutputStream out=file.startWrite();
        try{
            out.write(c.getIV());out.write(sealed);
            file.finishWrite(out);
        }catch(IOException e){file.failWrite(out);throw e;}
    }
    void clear() throws Exception {
        file.delete();
        if(exists())throw new IOException();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        ks.deleteEntry(ALIAS);
    }
}
