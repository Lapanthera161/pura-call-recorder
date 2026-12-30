package local.pura;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import moe.shizuku.server.IShizukuServiceConnection;
// FIX: only the shell process can obtain this single-purpose Shizuku connection.
public final class Bridge extends ContentProvider {
    public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String version,Bundle extras){
        App app=App.self;
        // FIX: this separate request never returns a worker, grants access or starts pairing.
        if("wifi-ticket".equals(method)||"wifi-end".equals(method)){
            if(app!=null&&Binder.getCallingUid()==2000&&Integer.toString(Session.VERSION).equals(version))
                WifiOffer.receive(app,method,extras);
            return null;
        }
        if(app==null||(!"offer".equals(method)&&!"folder-error".equals(method))
                ||!Integer.toString(Session.VERSION).equals(version)
                ||!Session.accept(Binder.getCallingUid(),app.enabled(),app.permission(),Session.VERSION))return null;
        // FIX: report only a fixed error from the authorized shell. Never accept a path.
        if("folder-error".equals(method)){
            app.folderError=true;
            app.journal.add(Diagnostics.Event.FOLDER_SETUP);
            return null;
        }
        Bundle r=new Bundle();
        r.putBinder("connection",new IShizukuServiceConnection.Stub(){
            @Override public void connected(IBinder worker)throws RemoteException {
                app.accept(worker,Diagnostics.launch(extras==null?null:extras.getString("launch")));
                if(extras!=null&&extras.containsKey("lostAt"))
                    app.recordingEvent("guard-client",extras.getLong("lostGap"),extras.getLong("lostAt"));
                JournalPlayback.attach(worker,extras==null?null:extras.getBinder("journal"));
            }
            @Override public void died(){} // binder death is authoritative
        });
        return r;
    }
    public String getType(Uri u){return null;}
    public Cursor query(Uri u,String[] p,String w,String[] a,String o){return null;}
    public Uri insert(Uri u,ContentValues v){return null;}
    public int delete(Uri u,String w,String[] a){return 0;}
    public int update(Uri u,ContentValues v,String w,String[] a){return 0;}
}
