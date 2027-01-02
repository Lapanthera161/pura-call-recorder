package local.pura;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;

// FIX: private metadata only. The reader always uses the existing read-only tree grant.
public final class CatalogStore {
    private static SharedPreferences prefs(Context app){
        return app.getSharedPreferences("pura_catalog_v1",Context.MODE_PRIVATE);
    }
    // FIX: each successful recording has its own slot. Never associate by phone number.
    // Bind to the first matching content hash when folder access is granted.
    public static synchronized void rememberLine(Context app,String name,int line,long size){
        if(!App.CATALOG||Tracks.parse(name)==null||size<=0)return;
        SharedPreferences p=prefs(app);
        if(p.contains(name))return;
        if(!PhonePolicy.label(line).isEmpty())p.edit().putString("line/"+name,line+"|"+size).apply();
        else p.edit().remove("line/"+name).apply();
    }
    static synchronized String line(Context app,String original,String hash){
        SharedPreferences p=prefs(app);
        if(hash==null||!hash.equals(p.getString(original,"")))return "";
        String key="line/"+original, value=p.getString(key,"");
        for(int i=1;i<=2;i++){
            if(value.equals(i+"|"+hash))return PhonePolicy.label(i);
            if(value.equals(i+"|"+hash.split(":",2)[0])){
                p.edit().putString(key,i+"|"+hash).apply();
                return PhonePolicy.label(i);
            }
        }
        return "";
    }
    // FIX: remember only a verified recording identity, never participants or a call timeline.
    static synchronized boolean conference(Context c,String name,String hash){
        return name.startsWith("unknown_")&&hash!=null&&indexedOriginal(c,name,hash)
            &&hash.equals(prefs(c).getString("group/"+name,null));
    }
    static synchronized boolean markConference(Context c,String name,String hash,long duration,long[] windows){
        Tracks track=Tracks.parse(name);
        if(track==null||!name.startsWith("unknown_")||!indexedOriginal(c,name,hash)
                ||!Conference.matches(windows,track.startMillis(),duration))return false;
        prefs(c).edit().putString("group/"+name,hash).apply();
        return true;
    }
    static Uri uri(Uri tree,String name){
        if(!Catalog.safe(name))throw new IllegalArgumentException();
        return DocumentsContract.buildDocumentUriUsingTree(tree,Tracks.DIR+"/"+name);
    }
    static String fingerprint(Context app,Uri file,long size)throws IOException{
        try(InputStream in=app.getContentResolver().openInputStream(file)){
            return Catalog.digest(in,size);
        }
    }
    public static void register(Context app,String name){
        if(!App.CATALOG || Tracks.parse(name)==null)return;
        Uri tree=DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,Tracks.DIR);
        try{
            for(UriPermission permission:app.getContentResolver().getPersistedUriPermissions()){
                if(!permission.isReadPermission() || !tree.equals(permission.getUri()))continue;
                Uri file=uri(tree,name);
                try(android.os.ParcelFileDescriptor fd=app.getContentResolver().openFileDescriptor(file,"r")){
                    if(fd==null)return;
                    String hash=fingerprint(app,file,fd.getStatSize());
                    synchronized(CatalogStore.class){
                        SharedPreferences p=prefs(app);
                        if(!p.contains(name))p.edit().putString(name,hash).apply();
                    }
                    if(name.startsWith("unknown_")){
                        try(android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever()){
                            meta.setDataSource(app,file);
                            long duration=Long.parseLong(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                            markConference(app,name,hash,duration,Conference.recent());
                        }
                    }
                }
                return;
            }
        }catch(IOException|RuntimeException ignored){ /* Retry when the library opens. */ }
    }
    // FIX: refuse a replaced original before dismissing the native screen.
    static synchronized boolean sameOriginal(Context c,String name,String hash){
        return hash!=null&&hash.equals(prefs(c).getString(name,hash));
    }
    // FIX: only a previously indexed, unchanged original can precede full reconciliation.
    static synchronized boolean indexedOriginal(Context c,String name,String hash){
        return hash!=null&&hash.equals(prefs(c).getString(name,null));
    }
    static synchronized Catalog.Match reconcile(Context app,Map<String,String> files){
        SharedPreferences p=prefs(app);
        Map<String,String> known=new HashMap<>();
        for(Map.Entry<String,?> entry:p.getAll().entrySet())
            if(entry.getValue() instanceof String && Tracks.parse(entry.getKey())!=null)
                known.put(entry.getKey(),(String)entry.getValue());
        Catalog.Match result=Catalog.match(known,files);
        SharedPreferences.Editor change=p.edit();
        for(String name:result.byFile.values())
            if(!known.containsKey(name))change.putString(name,files.get(name));
        change.apply();
        return result;
    }
    static synchronized void clear(Context app){
        prefs(app).edit().clear().apply();
        app.getSharedPreferences("titles",Context.MODE_PRIVATE).edit().clear().apply();
    }
    // FIX: the player is shared with the legacy app. Only the single APK writes transcripts.
    static android.util.AtomicFile transcript(Context app,String hash){
        if(hash==null || !hash.matches("[0-9]+:[A-Za-z0-9+/]{43}="))throw new IllegalArgumentException();
        String key=hash.replace('/','_').replace('+','-').replace(':','-');
        return new android.util.AtomicFile(new File(new File(app.getNoBackupFilesDir(),"transcripts"),key+".bin"));
    }
    static synchronized boolean forgetTranscript(Context app,String hash){
        android.util.AtomicFile file=transcript(app,hash);
        file.delete();
        return !file.getBaseFile().exists();
    }
    static synchronized void forget(Context app,String original){
        prefs(app).edit().remove(original).remove("line/"+original).remove("group/"+original).apply();
    }
}
