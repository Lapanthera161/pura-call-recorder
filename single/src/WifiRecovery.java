package local.pura;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.*;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

// FIX: opt-in, network-constrained job. Android owns the allowlist of trusted Wi-Fi access points.
final class WifiRecovery {
    private static final String WIRELESS="adb_wifi_enabled", PENDING="closePending";
    private static final int ID=17001;
    private static final AtomicInteger generation=new AtomicInteger();
    private static final AtomicBoolean running=new AtomicBoolean();
    private static final NetworkRequest WIFI=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
    private static SharedPreferences prefs(Context a){return a.getSharedPreferences("wifi_restore",0);}
    static boolean paired(Context a){return prefs(a).getBoolean("paired",false);}
    static boolean pending(Context a){return prefs(a).getBoolean(PENDING,false);}
    static boolean connected(App a){return network(a)!=null;}
    static boolean scheduled(App a){return a.getSystemService(JobScheduler.class).getPendingJob(ID)!=null;}
    static String lastCheck(App a){
        SharedPreferences p=prefs(a);
        long at=p.getLong("checked",0);
        if(at<=0)return "—";
        String phase=p.getString("stage","?");
        if(!phase.matches("[a-z-]{1,24}"))phase="?";
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).format(at)
            +" · "+phase+" · "+localized(p.getString("detail",""));
    }
    static boolean enabled(Context a){return prefs(a).getBoolean("opt",false)&&prefs(a).getBoolean("paired",false);}
    static boolean granted(Context a){return a.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")==PackageManager.PERMISSION_GRANTED;}
    static String summary(Context a){
        if(!enabled(a))return UiText.t("Выключен");
        if(!granted(a))return UiText.t("Нужен доступ с компьютера");
        return UiText.t("Включён");
    }
    static String detail(App a){
        if(prefs(a).getBoolean(PENDING,false))return UiText.t("Проверь отладку по Wi-Fi. Выключение не подтверждено.");
        if(!enabled(a))return UiText.t("После перезагрузки Pura попробует запустить службу, когда телефон будет разблокирован и подключён к доверенной сети.");
        if(a.permission())return UiText.t("Служба на связи. Запись доступна без Wi-Fi.");
        if(!granted(a))return UiText.t("Для восстановления нужен доступ через Pura Start.");
        if(WifiPolicy.defer(a.busy,a.attached,a.call()))return UiText.t("Автозапуск отложен до завершения разговора.");
        if(running.get())return UiText.t("Восстанавливаем связь со службой…");
        if(network(a)==null)return UiText.t("Ждём подключения к Wi-Fi. До запуска службы звонки не записываются.");
        String message=prefs(a).getString("detail","");
        if(message.isEmpty()||message.contains("на связи"))return UiText.t("Ожидание запуска службы");
        return localized(message);
    }
    // FIX: keep the original preference format. Exception class and stack suffixes are technical data.
    private static String localized(String message){
        if(message==null)return null;
        int split=message.indexOf(". ");
        while(split>=0){
            String key=message.substring(0,split+1),translated=UiText.t(key);
            if(!translated.equals(key))return translated+message.substring(split+1);
            split=message.indexOf(". ",split+2);
        }
        return UiText.t(message);
    }
    private static Network network(App a){
        ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
        try{
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities c=cm.getNetworkCapabilities(n);
                if(c!=null&&WIFI.canBeSatisfiedBy(c))return n;
            }
        }catch(RuntimeException ignored){}
        return null;
    }
    // FIX: listen only after a deferred SIM call. The scheduled job survives process death.
    // These callbacks and the opt-out action all run on the main thread.
    private static AudioManager.OnModeChangedListener waiting;
    private static void stopWaiting(App a){
        AudioManager.OnModeChangedListener old=waiting;
        waiting=null;
        if(old!=null)try{
            a.getSystemService(AudioManager.class).removeOnModeChangedListener(old);
        }catch(RuntimeException ignored){}
    }
    private static void awaitIdle(App a,int attempt){
        if(!a.call())return;
        AudioManager audio=a.getSystemService(AudioManager.class);
        waiting=new AudioManager.OnModeChangedListener(){
            @Override public void onModeChanged(int mode){
                if(waiting!=this||mode!=AudioManager.MODE_NORMAL||a.call())return;
                stopWaiting(a);
                // Replace the system backoff with the same Wi-Fi job once the dialer unwinds.
                schedule(a,attempt);
            }
        };
        try{
            audio.addOnModeChangedListener(a.getMainExecutor(),waiting);
            if(audio.getMode()==AudioManager.MODE_NORMAL)waiting.onModeChanged(AudioManager.MODE_NORMAL);
        }catch(RuntimeException unavailable){stopWaiting(a);}
    }
    static synchronized void disable(App a){
        stopWaiting(a);
        generation.incrementAndGet();
        prefs(a).edit().remove("opt").remove("detail").remove("stage").remove("checked").apply();
        a.getSystemService(JobScheduler.class).cancel(ID);
        if(!running.get())cleanup(a);
    }
    static void schedule(App a,int attempt){schedule(a,attempt,false);}
    private static void schedule(App a,int attempt,boolean priority){
        if(!enabled(a)||!a.enabled()||a.permission()||!WifiPolicy.retry(attempt))return;
        JobScheduler js=a.getSystemService(JobScheduler.class);
        PersistableBundle extras=new PersistableBundle();extras.putInt("attempt",attempt);
        // FIX: the expedited job permits a network constraint but no minimum latency.
        // Build a fresh normal job on refusal, retaining Wi-Fi and the same job ID.
        boolean accepted=WifiPolicy.enqueue(attempt,priority,(expedited,delayMs)->{
            JobInfo.Builder builder=new JobInfo.Builder(ID,new ComponentName(a,Job.class))
                .setRequiredNetwork(WIFI).setExtras(extras);
            try{
                if(expedited)builder.setExpedited(true);
                else builder.setMinimumLatency(delayMs);
                return js.schedule(builder.build())==JobScheduler.RESULT_SUCCESS;
            }catch(IllegalArgumentException|IllegalStateException|SecurityException denied){
                return false;
            }
        });
        if(!accepted)prefs(a).edit().putString("stage","schedule").putLong("checked",System.currentTimeMillis()).putString("detail","Не удалось поставить задачу. Проверь запуск вручную.").apply();
    }
    public static final class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i){
            boolean booted=Intent.ACTION_BOOT_COMPLETED.equals(i.getAction());
            if(!booted&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))return;
            App a=(App)c.getApplicationContext();
            if(booted)prefs(a).edit().remove("detail").remove("checked").remove("stage").apply();
            // FIX: replacing the APK ends the old worker. Reuse an existing opt-in promptly.
            schedule(a,0,true);
        }
    }
    public static final class Job extends JobService {
        private JobParameters current;
        private volatile int token;
        @Override public boolean onStartJob(JobParameters p){
            App a=(App)getApplication();
            stopWaiting(a);
            if(!enabled(a)||!a.enabled()||a.permission())return false;
            current=p;int stamp=++token;
            // FIX: preserve the job and attempt while a call is in progress. Do not start any I/O.
            if(WifiPolicy.defer(a.busy,a.attached,a.call())){
                getMainExecutor().execute(()->{
                    if(current!=p||stamp!=token)return;
                    current=null;
                    if(!enabled(a)||!a.enabled()||a.permission()){jobFinished(p,false);return;}
                    jobFinished(p,true);
                    awaitIdle(a,p.getExtras().getInt("attempt",0));
                });
                return true;
            }
            runAsync(a,null,false,()->stamp==token,result->getMainExecutor().execute(()->{
                if(current!=p||stamp!=token)return;
                current=null;jobFinished(p,false);
                if(!a.permission())schedule(a,p.getExtras().getInt("attempt",0)+1);
            }));
            return true;
        }
        @Override public boolean onStopJob(JobParameters p){
            if(current!=p)return false;
            current=null;++token;
            return enabled(this)&&App.self.enabled()&&!App.self.permission();
        }
    }
    static void manual(App a,String code,Consumer<String> done){
        runAsync(a,code,false,()->true,done);
    }
    // FIX: explicit reuse only. Never replace a missing/revoked key or create an Android pairing.
    static void reuse(App a,Consumer<String> done){
        runAsync(a,null,true,()->true,done);
    }
    static int wireless(Context a){
        try{return Settings.Global.getInt(a.getContentResolver(),WIRELESS,-1);}
        catch(SecurityException unavailable){return -1;}
    }
    private static boolean developer(App a){
        return WifiPolicy.allowed(Settings.Global.getInt(a.getContentResolver(),Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0),
            Settings.Global.getInt(a.getContentResolver(),Settings.Global.ADB_ENABLED,0));
    }
    // FIX: recover only a session opened by us during this boot if our process was killed.
    static void recoverPending(App a){
        if(prefs(a).getBoolean(PENDING,false)&&!running.get())cleanup(a);
    }
    private static int boot(App a){
        return Settings.Global.getInt(a.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }
    private static synchronized boolean cleanup(App a){
        if(!prefs(a).getBoolean(PENDING,false))return true;
        try{
            if(prefs(a).getInt("sessionBoot",-2)!=boot(a))
                return prefs(a).edit().remove(PENDING).remove("sessionBoot").commit();
            if(wireless(a)==1&&granted(a))Settings.Global.putInt(a.getContentResolver(),WIRELESS,0);
            if(wireless(a)==0)return prefs(a).edit().remove(PENDING).remove("sessionBoot").commit();
        }catch(RuntimeException ignored){}
        return false;
    }
    // FIX: diagnostic category only, no exception messages, user input or network identifiers.
    private static String kind(Throwable e){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<4&&e!=null;i++,e=e.getCause()){
            text.append(" ").append(e.getClass().getSimpleName());
            for(StackTraceElement t:e.getStackTrace())if(t.getClassName().startsWith("local.pura.")){
                text.append(" / ").append(t.getMethodName()).append("-").append(t.getLineNumber());break;
            }
        }
        return text.toString();
    }
    private static void runAsync(App a,String code,boolean reuse,BooleanSupplier current,Consumer<String> done){
        if(!running.compareAndSet(false,true)){done.accept(UiText.t("Проверка уже идёт"));return;}
        int stamp=generation.get();
        new Thread(()->{
            String result;
            AtomicReference<String> stage=new AtomicReference<>("preflight");
            try{
                result=attempt(a,code,reuse,()->current.getAsBoolean()&&stamp==generation.get(),stage::set);
            }
            catch(java.net.SocketTimeoutException e){result="Не найден локальный канал ADB. Проверь доверие к домашней сети в Pura Start.";}
            catch(InterruptedException e){result="Проверка прервана. Попробуй после звонка в той же сети.";}
            catch(IllegalStateException e){result="Служба не ответила. Используй Pura Start через USB."+kind(e);}
            catch(Exception|LinkageError e){result=code==null?"Соединение не подтверждено. Повтори сопряжение в Pura Start.":"Проверь код и доступ к сети. Сопряжение не подтверждено.";result+=kind(e);}
            finally{cleanup(a);}
            synchronized(WifiRecovery.class){
                if(pending(a)){stage.set("cleanup");result="Проверь беспроводную отладку. Выключение не подтверждено.";}
                if(stamp==generation.get())prefs(a).edit().putString("detail",result)
                    .putString("stage",stage.get()).putLong("checked",System.currentTimeMillis()).apply();
                running.set(false);
            }
            done.accept(localized(result));
        },"Pura-restore").start();
    }
    private static String attempt(App a,String code,boolean reuse,BooleanSupplier current,Consumer<String> stage)throws Exception {
        boolean pair=code!=null,interactive=pair||reuse;
        if(reuse&&!WifiPolicy.reuse(paired(a),granted(a),LocalClient.keyState()==1))
            return "Для сопряжения нужен Pura Start на компьютере.";
        if(!cleanup(a))return "Проверь состояние отладки по Wi-Fi";
        if(!current.getAsBoolean()||!a.enabled()||(!interactive&&!enabled(a)))return "Восстановление выключено";
        if(!interactive&&a.permission())return "Служба уже на связи";
        if(!granted(a)||!developer(a))return "Проверь отладку по USB и настрой доступ в Pura Start.";
        Network start=network(a);
        if(start==null)return "Ждём подключения к Wi-Fi";
        if(!WifiPolicy.eligible(a.enabled(),interactive||enabled(a),interactive||prefs(a).getBoolean("paired",false),
                true,!interactive&&a.permission(),a.busy||a.attached||a.call()))return "Дождись завершения разговора";
        long end=SystemClock.elapsedRealtime()+24000;
        BooleanSupplier ok=()->current.getAsBoolean()&&a.enabled()&&!a.busy&&!a.attached&&!a.call()
            &&SystemClock.elapsedRealtime()<end&&start.equals(network(a))&&granted(a)&&developer(a);
        if(!ok.getAsBoolean())throw new InterruptedException();
        stage.accept("wifi");
        int before=wireless(a);
        if(before<0)return "Прошивка не сообщает состояние отладки по Wi-Fi";
        if(pair&&before!=1)return "Сначала запусти сопряжение в Pura Start.";
        if(WifiPolicy.needsEnable(before,pair)){
            if(boot(a)<0||!prefs(a).edit().putInt("sessionBoot",boot(a)).putBoolean(PENDING,true).commit())return "Не удалось запомнить состояние отладки";
            if(!ok.getAsBoolean()||wireless(a)!=0){prefs(a).edit().remove(PENDING).commit();throw new InterruptedException();}
            if(!Settings.Global.putInt(a.getContentResolver(),WIRELESS,1))return "Android не разрешил включить отладку по Wi-Fi";
            Thread.sleep(700);
            if(wireless(a)!=1)return "Android не подтвердил сеть. Проверь домашнюю точку в Pura Start.";
        }
        if(!ok.getAsBoolean())throw new InterruptedException();
        // FIX: the timeout also covers a library socket blocked on a stale advertisement.
        AtomicBoolean expired=new AtomicBoolean();
        BooleanSupplier valid=()->!expired.get()&&ok.getAsBoolean()&&wireless(a)==1;
        FutureTask<Void> request=new FutureTask<>(()->{
            stage.accept("key");
            LocalClient client=new LocalClient(pair,stage);
            if(pair)client.pair(a,code,valid);
            if(!valid.getAsBoolean())throw new InterruptedException();
            client.verifyOrStart(a,valid);
            return null;
        });
        Thread io=new Thread(request,"Pura-Local");io.setDaemon(true);io.start();
        try{
            request.get(Math.max(1,end-SystemClock.elapsedRealtime()),TimeUnit.MILLISECONDS);
        }catch(ExecutionException e){
            if(e.getCause() instanceof Exception)throw (Exception)e.getCause();
            throw e;
        }catch(TimeoutException e){
            throw new java.net.SocketTimeoutException();
        }finally{
            expired.set(true);request.cancel(true);
        }
        if(!ok.getAsBoolean()||!a.permission())throw new InterruptedException();
        if(interactive){
            stage.accept("save");
            synchronized(WifiRecovery.class){
                if(!current.getAsBoolean())throw new InterruptedException();
                if(!prefs(a).edit().putBoolean("opt",true).putBoolean("paired",true).commit())
                    return "Не удалось сохранить настройку";
            }
        }
        stage.accept("verified");
        return "Локальный канал проверен. Служба на связи.";
    }
}
