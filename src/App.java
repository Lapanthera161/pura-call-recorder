package local.pura;
import android.app.Application;
import android.os.*;
import android.content.*;
import android.media.AudioManager;
import android.widget.Toast;
import rikka.shizuku.Shizuku;
public final class App extends Application {
    public static App self;
    public static final boolean CATALOG=false; // FIX: standalone library only.
    // FIX: counts for the last dialer connection, no numbers, names, paths or audio.
    public volatile String diagnostic="";
    // FIX: the separate Shizuku build remains manual.
    public boolean autoRecord(boolean bound,boolean pending,String number){return false;}
    // FIX: the companion build retains the previous prompts and has no standalone journal.
    public void recordingDelay(String kind,long ms){} // FIX: no event journal in legacy builds.
    public void recordingEvent(String kind,long ms,long at){} // FIX: standalone worker only.
    public void recordingProblem(String result){
        if("no-shizuku".equals(result))notice("Проверь доступ в Pura Запись и нажми снова");
        else if("no-active-call".equals(result))notice("Нужен активный звонок по SIM");
        else notice(result.startsWith("silence")?"Нет звукового сигнала":"Сбой записи · "+result);
    }
    public volatile IBinder engine;
    public volatile String state="Ожидание Shizuku";
    public final Handler handler=new Handler(Looper.getMainLooper());
    public volatile boolean busy,attached;
    public volatile String last="—";
    long attempt=-5000;
    // FIX: verify the installed companion before using it, even on a cold dialer launch.
    String companion="";
    boolean installed;
    private boolean fork;
    boolean trustedFork(){return trustedManager() && fork;}
    boolean trustedManager(){
        installed=false;companion="";fork=false;
        try{
            android.content.pm.PackageManager pm=getPackageManager();
            android.content.pm.PackageInfo info=pm.getPackageInfo(Setup.MANAGER,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            installed=true;
            android.content.pm.Signature[] signatures=info.signingInfo.getApkContentsSigners();
            if(signatures.length!=1||!info.applicationInfo.enabled)return false;
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray());
            String hex=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,digest));
            if(!Setup.trusted(hex))return false;
            fork=Setup.FORK.equals(hex);
            companion=info.versionName;return true;
        }catch(Exception e){return false;}
    }
    public boolean permission(){
        try{return Shizuku.pingBinder() && trustedManager() && Shizuku.checkSelfPermission()==0 && Shizuku.getUid()==2000;}catch(Exception e){return false;}
    }
    public void notice(String msg){
        last=msg;
        handler.post(()->Toast.makeText(this,msg,Toast.LENGTH_SHORT).show());
    }
    public boolean call(){
        try{return Logic.inCall(getSystemService(AudioManager.class).getMode());}catch(Exception e){return false;}
    }
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder b){
            try{
                b.linkToDeath(()->{if(engine==b){engine=null;state="Служба остановлена";}},0);
                engine=b;state="Служба подключена";
            }catch(Exception e){state="Не удалось подключиться";}
        }
        public void onServiceDisconnected(ComponentName n){engine=null;state="Служба отключена";}
    };
    public void connect(){
        if(!Shizuku.pingBinder()){state="Запусти Shizuku";return;}
        if(!permission()){state="Нужен доступ Shizuku";return;}
        if(engine!=null && engine.isBinderAlive())return;
        if(SystemClock.elapsedRealtime()-attempt<4500)return;
        attempt=SystemClock.elapsedRealtime();
        state="Подключение…";
        try{Shizuku.bindUserService(new Shizuku.UserServiceArgs(new ComponentName(this,AudioWorker.class))
            .daemon(false).processNameSuffix("pura_audio").version(600).debuggable(false),connection);}
        catch(Exception e){state="Ошибка Shizuku · "+e.getClass().getSimpleName();}
    }
    @Override public void onCreate(){
        super.onCreate();self=this;
        // FIX: release only the obsolete Sounds tree. Keep the nested CallRecord grant.
        try{
            android.net.Uri old=android.provider.DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,"primary:Sounds");
            for(UriPermission grant:getContentResolver().getPersistedUriPermissions()){
                if(old.equals(grant.getUri())){
                    int flags=(grant.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)
                        |(grant.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
                    if(flags!=0)getContentResolver().releasePersistableUriPermission(old,flags);
                }
            }
            getSharedPreferences("copy62",0).edit().remove("auto").apply();
        }catch(RuntimeException ignored){/* Retry on the next process start. */}
        Shizuku.addBinderDeadListener(()->handler.post(()->{engine=null;state="Служба остановлена";}));
        Shizuku.addBinderReceivedListenerSticky(()->handler.post(this::connect));
        Shizuku.addRequestPermissionResultListener((code,result)->handler.post(this::connect));
    }
}
