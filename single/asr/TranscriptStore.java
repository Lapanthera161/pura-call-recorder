package local.pura;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.AtomicFile;
import java.io.*;
import java.util.Arrays;

// FIX: verify the source before opening or committing, and bind the ciphertext to its catalog hash.
final class TranscriptStore {
    private static final String KEY="pura.transcripts.v1";
    private final Context app;
    private final Uri audio;
    private final String hash;
    private final AtomicFile file;
    TranscriptStore(Context ctx,Uri uri,String fingerprint){
        app=ctx.getApplicationContext();audio=uri;hash=fingerprint;
        file=CatalogStore.transcript(app,hash);
    }
    boolean exists(){return file.getBaseFile().isFile();}
    void verify()throws Exception{
        SpeechEngine.active();
        long size=Long.parseLong(hash.substring(0,hash.indexOf(':')));
        if(!hash.equals(CatalogStore.fingerprint(app,audio,size)))throw new IOException();
    }
    SpeechEngine.Result run(SpeechEngine engine,java.util.function.Consumer<String> status)throws Exception{
        try(ParcelFileDescriptor file=app.getContentResolver().openFileDescriptor(audio,"r")){
            if(file==null)throw new IOException();
            return engine.transcribe(file.getFileDescriptor(),status);
        }
    }
    // FIX: recover the first window's voice samples on demand, without running ASR again.
    SpeechEngine.Result preview(java.util.function.Consumer<String> status)throws Exception{
        verify();
        return SpeechEngine.load(app).run(SpeechEngine.read(app,audio),false,status);
    }
    TranscriptData read()throws Exception{
        if(!exists())return null;
        verify();
        synchronized(CatalogStore.class){
            if(!exists())return null;
            return TranscriptData.open(file.readFully(),hash,SpeechStore.key(KEY,false));
        }
    }
    void write(TranscriptData data)throws Exception{
        byte[] sealed=data.seal(hash,SpeechStore.key(KEY,true));
        verify();
        synchronized(CatalogStore.class){
            SpeechEngine.active();
            FileOutputStream out=file.startWrite();
            try{
                out.write(sealed);
                out.getFD().sync();
                SpeechEngine.active();
                file.finishWrite(out);
            }catch(Exception e){file.failWrite(out);throw e;}
            // AtomicFile can log a failed rename without throwing.
            if(!Arrays.equals(sealed,file.readFully()))throw new IOException();
        }
    }
    boolean delete(){return CatalogStore.forgetTranscript(app,hash);}
}
