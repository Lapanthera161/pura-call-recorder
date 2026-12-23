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
                }
                return;
            }
        }catch(IOException|RuntimeException ignored){ /* Retry when the library opens. */ }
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
    static synchronized void forget(Context app,String original){
        prefs(app).edit().remove(original).apply();
    }
}
