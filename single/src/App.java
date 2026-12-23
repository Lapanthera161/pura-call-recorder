package local.pura;
import android.app.Application;
import android.content.*;
import android.media.AudioManager;
import android.net.*;
import android.os.*;
import android.widget.Toast;
public final class App extends Application {
    public static App self;
    public volatile IBinder engine;
    public volatile boolean busy,attached;
    public volatile String last="—";
    public final Handler handler=new Handler(Looper.getMainLooper());
    private volatile boolean enabled;
    boolean enabled(){return enabled;}
    public boolean permission(){
        IBinder b=engine;
        return b!=null && Session.ready(enabled,b.isBinderAlive(),b.pingBinder());
    }
    public void notice(String msg){
        last=msg;
        handler.post(()->Toast.makeText(this,msg,Toast.LENGTH_SHORT).show());
    }
    public boolean call(){
        try{return Logic.inCall(getSystemService(AudioManager.class).getMode());}catch(Exception e){return false;}
    }
    // FIX: a durable preference records consent only. It never indicates a live service.
    synchronized void allow(boolean ok){
        if(busy||attached||call())return;
        enabled=ok;
        getSharedPreferences("single",0).edit().putBoolean("allow",ok).apply();
        if(ok){connect();return;}
        IBinder old=engine;engine=null;
        if(old!=null){
            Parcel p=Parcel.obtain();
            try{old.transact(16777115,p,null,IBinder.FLAG_ONEWAY);}catch(RemoteException ignored){}
            finally{p.recycle();}
        }
    }
    synchronized void accept(IBinder b) throws RemoteException {
        if(!Session.accept(Binder.getCallingUid(),enabled,permission(),Session.VERSION)||b==null||!b.pingBinder())
            throw new SecurityException("Pura session unavailable");
        b.linkToDeath(()->{
            synchronized(App.this){if(engine!=b)return;engine=null;}
            handler.post(this::connect);
        },0);
        engine=b;
    }
    // FIX: discovery belongs to the live server. Never start shell or networking from a UI event.
    public synchronized void connect(){
        if(engine!=null&&!engine.isBinderAlive())engine=null;
    }
    @Override public void onCreate(){
        super.onCreate();self=this;
        enabled=getSharedPreferences("single",0).getBoolean("allow",false);
        try{
            Uri old=android.provider.DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,"primary:Sounds");
            for(UriPermission grant:getContentResolver().getPersistedUriPermissions()){
                if(old.equals(grant.getUri())){
                    int flags=(grant.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)
                        |(grant.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
                    if(flags!=0)getContentResolver().releasePersistableUriPermission(old,flags);
                }
            }
        }catch(RuntimeException ignored){}
        connect();
    }
}
