package local.pura;
import android.app.Application;
import android.content.*;
import android.media.AudioManager;
import android.net.*;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.concurrent.*;
import static local.pura.RecordingRules.*;
public final class App extends Application implements RecordingView.Transcripts {
    // FIX: the original recorder build does not depend on the offline speech module.
    public RecordingView.Inline panel(RecordingView view){return new PlayerTranscript(view);}
    public static App self;
    public static final boolean CATALOG=true; // FIX: standalone library only.
    // FIX: counts for the last dialer connection, no numbers, names, paths or audio.
    public volatile String diagnostic="";
    public volatile IBinder engine;
    // FIX: associate the channel with the accepted worker, never with the current USB power state.
    private Diagnostics.Event launch;
    synchronized String launchText(boolean live){
        if(!live||engine==null||!engine.isBinderAlive())return "";
        return launch==null?UiText.t("Способ запуска неизвестен"):launch.text();
    }
    public volatile boolean busy,attached;
    public volatile String last="—";
    public final Handler handler=new Handler(Looper.getMainLooper());
    private volatile boolean enabled;
    volatile boolean folderError;
    ServiceJournal journal;
    HuaweiSync summary;
    // FIX: only phone numbers explicitly picked by the user persist. No log of queried callers.
    private volatile Mode mode=Mode.MANUAL;
    private volatile Map<String,String> selected=Collections.emptyMap();
    private final ExecutorService lookupThread=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new SynchronousQueue<Runnable>());
    Mode mode(){return mode;}
    Map<String,String> selected(){return selected;}
    boolean readable(){
        return checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==
            android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    boolean paused(){return mode==Mode.OUTSIDE&&!readable();}
    synchronized boolean save(Mode next,Map<String,String> numbers){
        if(attached||busy||call()||(!enabled && next!=Mode.MANUAL))return false;
        if(next==Mode.SELECTED && numbers.isEmpty())return false;
        if(next==Mode.OUTSIDE&&!readable())return false;
        selected=Collections.unmodifiableMap(new TreeMap<>(numbers));
        mode=next;
        getSharedPreferences("single",0).edit().putString("mode",next.name()).remove("auto_all")
            .putString("selected",new org.json.JSONObject(numbers).toString()).apply();
        return true;
    }
    private Lookup queryNumber(String n,CancellationSignal signal){
        if(!readable())return Lookup.ERROR;
        Uri uri=Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(n));
        try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_id"},
                null,null,null,signal)){
            if(c==null)return Lookup.ERROR;
            return c.moveToFirst()?Lookup.PRESENT:Lookup.ABSENT;
        }catch(RuntimeException e){return Lookup.ERROR;}
    }
    private Lookup outside(String n){
        if(n.isEmpty()||!readable())return Lookup.ERROR;
        CancellationSignal signal=new CancellationSignal();
        Future<Lookup> task=null;
        try{
            // Run under Pura's own identity, never the incoming phone binder's permissions.
            task=lookupThread.submit(()->{
                Lookup result=queryNumber(n,signal);
                if(result==Lookup.ABSENT && n.startsWith("+7") && n.length()==12)
                    result=queryNumber("8"+n.substring(2),signal);
                return result;
            });
            return task.get(650,TimeUnit.MILLISECONDS);
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(ExecutionException|TimeoutException|RejectedExecutionException e){/* fail closed */}
        if(task!=null){task.cancel(true);signal.cancel();}
        return Lookup.ERROR;
    }
    public boolean autoRecord(boolean bound,boolean pending,String number){
        Mode active=mode;
        boolean ready=permission();
        if(active!=Mode.MANUAL&&!ready&&!pending&&!busy)
            journal.add(enabled?Diagnostics.Event.AUTO_OFFLINE:Diagnostics.Event.ACCESS_OFF);
        if(!Session.autoRecord(active!=Mode.MANUAL,ready,bound,pending||busy))return false;
        Lookup lookup=active==Mode.OUTSIDE?outside(key(number)):Lookup.ERROR;
        return active==mode && attached && !busy && (active!=Mode.OUTSIDE||readable())
            && matches(active,number,selected.keySet(),lookup);
    }
    boolean enabled(){return enabled;}
    // FIX: attribute observations to the same binder even during reconnection.
    public boolean permission(){
        IBinder b=engine;
        boolean alive=b!=null&&b.isBinderAlive();
        boolean ping=alive&&b.pingBinder();
        synchronized(this){
            if(b!=engine)return false;
            journal.observe(enabled,b!=null,alive,ping);
            return Session.ready(enabled,alive,ping);
        }
    }
    // FIX: accept only predefined worker events with a valid monotonic time from this boot.
    public void recordingEvent(String kind,long ms,long at){
        long now=SystemClock.elapsedRealtime();
        Diagnostics.Event event=Diagnostics.problem(kind);
        if(at<=0||at>now||ms<=0||ms>86400000||!event.worker())return;
        journal.addAt(System.currentTimeMillis()-(now-at),event,ms);
        if(event.problem)notice(event.text());
    }
    public void recordingDelay(String kind,long ms){
        Diagnostics.Event event=Diagnostics.problem(kind);
        journal.add(event,ms);
        if(event.problem)notice(event.text());
    }
    public void recordingProblem(String result){
        if("no-shizuku".equals(result)){
            journal.add(enabled?Diagnostics.Event.MANUAL_OFFLINE:Diagnostics.Event.ACCESS_OFF);
            notice(enabled?UiText.t("Нет связи со службой. Открой Pura → Диагностика"):UiText.t("Открой Pura и разреши подключение службы"));
        }else if("no-active-call".equals(result)){
            journal.add(Diagnostics.Event.INACTIVE);
            notice(UiText.t("Нужен активный звонок по SIM"));
        }else{
            Diagnostics.Event event=Diagnostics.problem(result);
            journal.add(event);
            if(event.problem)notice(event.text());
        }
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
        if(!ok&&summary.opted())summary.change(false);
        enabled=ok;
        if(!ok)folderError=false;
        if(!ok)WifiRecovery.disable(this);
        journal.observe(ok,false,false,false);
        if(!ok)save(Mode.MANUAL,selected);
        getSharedPreferences("single",0).edit().putBoolean("allow",ok).apply();
        if(ok){connect();return;}
        IBinder old=engine;engine=null;launch=null;
        if(old!=null){
            Parcel p=Parcel.obtain();
            try{old.transact(16777115,p,null,IBinder.FLAG_ONEWAY);}catch(RemoteException ignored){}
            finally{p.recycle();}
        }
    }
    synchronized void accept(IBinder b,Diagnostics.Event method) throws RemoteException {
        if(!Session.accept(Binder.getCallingUid(),enabled,permission(),Session.VERSION)||b==null||!b.pingBinder())
            throw new SecurityException("Pura session unavailable");
        b.linkToDeath(()->{
            synchronized(App.this){
                if(engine!=b)return;
                engine=null;launch=null;
                journal.observe(enabled,false,false,false);
            }
            handler.post(()->{connect();WifiRecovery.schedule(this,0);});
        },0);
        folderError=false;
        launch=method;
        engine=b;
        journal.observe(enabled,true,true,true);
        if(method!=null)journal.add(method);
        handler.post(summary::refresh);
    }
    // FIX: discovery belongs to the live server. Never start shell or networking from a UI event.
    public synchronized void connect(){
        if(engine!=null&&!engine.isBinderAlive()){
            engine=null;launch=null;
            journal.observe(enabled,false,false,false);
        }
    }
    // FIX: Android owns the per-app locale. Service notices follow changes even without an Activity.
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        refreshLanguage();
    }
    // FIX: theme and accessibility changes can deliver the device locale in the callback.
    // Prefer the saved per-app choice, including when a wizard screen is recreated.
    private void refreshLanguage(){
        android.os.LocaleList locales=getResources().getConfiguration().getLocales();
        try{
            android.app.LocaleManager manager=getSystemService(android.app.LocaleManager.class);
            if(manager!=null){
                android.os.LocaleList chosen=manager.getApplicationLocales();
                locales=chosen.isEmpty()?manager.getSystemLocales():chosen;
            }
        }catch(RuntimeException unavailable){/* keep the localized resources */}
        UiText.language((locales.isEmpty()?java.util.Locale.getDefault():locales.get(0)).getLanguage());
    }
    @Override public void onCreate(){
        super.onCreate();self=this;
        refreshLanguage();
        Conference.source=JournalPlayback::conferenceWindows;
        WifiRecovery.recoverPending(this);
        enabled=getSharedPreferences("single",0).getBoolean("allow",false);
        journal=new ServiceJournal(this,enabled);
        summary=new HuaweiSync(this);
        SharedPreferences p=getSharedPreferences("single",0);
        mode=enabled?restore(p.getString("mode",null),p.getBoolean("auto_all",false)):Mode.MANUAL;
        try{
            org.json.JSONObject stored=new org.json.JSONObject(p.getString("selected","{}"));
            Map<String,String> numbers=new TreeMap<>();
            for(Iterator<String> it=stored.keys();it.hasNext();){
                String n=it.next();
                if(!n.isEmpty() && n.equals(key(n)))numbers.put(n,stored.optString(n,""));
            }
            selected=Collections.unmodifiableMap(numbers);
        }catch(org.json.JSONException ignored){}
        if(mode==Mode.SELECTED && selected.isEmpty())mode=Mode.MANUAL;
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
