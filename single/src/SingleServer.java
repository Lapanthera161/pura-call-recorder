package local.pura;
import android.content.*;
import android.app.ActivityManager;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import moe.shizuku.server.IShizukuServiceConnection;
import java.io.File;

// FIX: dedicated variant of RikkaApps Shizuku-API UserService, MIT (see notices).
// The owner starts only this APK via authorized ADB. No class, command or path from a client.
public final class SingleServer {
    private static Context shell;
    private static int owner;
    private static AudioWorker worker;
    private static JournalPlayback.Source journalSource;
    // Keep an exclusive, local process lock. No commands or connections are accepted here.
    private static LocalServerSocket socket;
    private static volatile IBinder client;
    private static Handler handler;
    private static volatile Runnable reconnect;
    // FIX: use the same external provider API as the Android shell and Shizuku.
    // Attribute the request to the actual shell UID and release the reference even on failure.
    private static Bundle providerCall(CallGuard.Event lost) throws Exception {
        Bundle extras=new Bundle();
        extras.putBinder("journal",journalSource);
        // FIX: reoffer the worker's original launch on every reconnect. No new server arguments.
        extras.putString("launch",System.getenv("PURA_START"));
        // FIX: carry the previous client death only, without any call identity.
        if(lost!=null){
            extras.putLong("lostAt",lost.at);extras.putLong("lostGap",lost.gap);
        }
        return send("offer",extras);
    }
    // FIX: only the existing signature-protected provider, with the caller's real shell identity.
    static Bundle send(String action,Bundle extras)throws Exception{
        Class<?> api=Class.forName("android.app.IActivityManager");
        Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        android.os.Binder token=new android.os.Binder();
        Object holder=api.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class)
            .invoke(am,Session.AUTH,0,token,"PuraSingle");
        if(holder==null)return null;
        try{
            Object provider=holder.getClass().getField("provider").get(holder);
            AttributionSource source=new AttributionSource.Builder(android.os.Process.myUid())
                .setPackageName("com.android.shell").build();
            return (Bundle)Class.forName("android.content.IContentProvider")
                .getMethod("call",AttributionSource.class,String.class,String.class,String.class,Bundle.class)
                .invoke(provider,source,Session.AUTH,action,Integer.toString(Session.VERSION),extras);
        }finally{
            api.getMethod("removeContentProviderExternal",String.class,IBinder.class).invoke(am,Session.AUTH,token);
        }
    }
    private static boolean offer(){
        try{
            PackageInfo info=shell.getPackageManager().getPackageInfo(Session.PKG,0);
            if(info.applicationInfo.uid!=owner||info.getLongVersionCode()!=Session.VERSION)return false;
            CallGuard.Event lost=worker.disconnect();
            Bundle result=providerCall(lost);
            if(result==null)return false;
            IShizukuServiceConnection connection=IShizukuServiceConnection.Stub.asInterface(result.getBinder("connection"));
            if(connection==null)return false;
            // FIX: prepare only after the owner approved the session. No audio or placeholder file.
            if(AudioWorker.prepareFolder()==null){
                send("folder-error",new Bundle());
                return false;
            }
            IBinder link=connection.asBinder();
            link.linkToDeath(()->{
                if(client==link){
                    worker.clientGone();
                    client=null;
                    Runnable task=reconnect;
                    if(task!=null){handler.removeCallbacks(task);handler.postDelayed(task,400);}
                }
            },0);
            connection.connected(worker);
            worker.delivered(lost);
            client=link;
            return true;
        }catch(Exception e){System.err.println("Pura: "+e.getClass().getSimpleName());return false;}
    }
    public static void main(String[] args)throws Exception{
        if(android.os.Process.myUid()!=2000||args.length!=0)throw new SecurityException("Authorized ADB required");
        Looper.prepareMainLooper();
        Class<?> thread=Class.forName("android.app.ActivityThread");
        // FIX: app_process skips the app startup path that registers the telephony service.
        // On unsupported builds metadata remains optional. Preserve audio even without it.
        try{thread.getMethod("initializeMainlineModules").invoke(null);}
        catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){}
        Object main=thread.getMethod("systemMain").invoke(null);
        Context sys=(Context)thread.getMethod("getSystemContext").invoke(main);
        shell=sys.createPackageContext("com.android.shell",0);
        PackageInfo info=sys.getPackageManager().getPackageInfo(Session.PKG,0);
        owner=info.applicationInfo.uid;
        File apk=new File(info.applicationInfo.sourceDir);
        if(owner<10000||owner>=100000||info.getLongVersionCode()!=Session.VERSION
            ||!apk.getCanonicalPath().equals(System.getenv("CLASSPATH")))throw new SecurityException("Wrong APK");
        socket=new LocalServerSocket(Session.socket(owner));
        journalSource=new JournalPlayback.Source(shell,owner);
        worker=new AudioWorker(shell,true); // FIX: show the timer from the first audio buffer.
        if(!offer()){socket.close();System.err.println("Pura: open setup and enable access first");System.exit(1);return;}
        System.out.println("Pura: connected");
        handler=new Handler(Looper.getMainLooper());
        // FIX: reconnect only while our own package is running. Do not start a stopped app.
        ActivityManager am=shell.getSystemService(ActivityManager.class);
        reconnect=new Runnable(){
            int failures;
            public void run(){
                if(!apk.isFile())System.exit(0);
                IBinder live=client;
                if(live!=null&&live.isBinderAlive()){failures=0;handler.postDelayed(this,30000);return;}
                try{
                    int flags=shell.getPackageManager().getApplicationInfo(Session.PKG,0).flags;
                    boolean active=(flags&ApplicationInfo.FLAG_STOPPED)==0 &&
                        (Integer)ActivityManager.class.getMethod("getUidImportance",int.class).invoke(am,owner)<ActivityManager.RunningAppProcessInfo.IMPORTANCE_GONE;
                    if(!active)failures=0;
                    else if(!offer()&&++failures>=5)System.exit(2);
                }catch(Exception e){System.err.println("Pura: client check failed");System.exit(2);}
                handler.postDelayed(this,failures==0?2000:Session.retry(failures));
            }
        };
        handler.postDelayed(reconnect,1200);
        Looper.loop();
    }
}
