package local.pura;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import rikka.shizuku.Shizuku;

// FIX: only check the already-authorized companion. Never request privileges or start a recording here.
public final class BootCheck extends BroadcastReceiver {
    static final int ID=100061;
    static int boot(Context c){
        return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("readiness",0);}
    static int live(){
        App a=App.self;
        boolean trusted=a.trustedManager();
        IBinder service=a.engine;
        return Setup.step(a.installed,trusted,Shizuku.pingBinder(),a.permission(),service!=null&&service.isBinderAlive());
    }
    static int result(Context c){
        SharedPreferences p=prefs(c);
        return Startup.same(p.getInt("boot",-1),boot(c))?p.getInt("step",-1):-1;
    }
    static void schedule(Context c,int round,long delay){
        PersistableBundle extras=new PersistableBundle();extras.putInt("round",round);
        JobInfo job=new JobInfo.Builder(ID+round,new ComponentName(c,Probe.class)).setExtras(extras)
           .setMinimumLatency(delay).setOverrideDeadline(delay+20000L).build();
        try{c.getSystemService(JobScheduler.class).schedule(job);}catch(RuntimeException ignored){}
    }
    @Override public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;
        prefs(c).edit().clear().putInt("boot",boot(c)).putInt("step",live()).putInt("round",0).apply();
        schedule(c,1,20000L);
    }
    public static final class Probe extends JobService {
        private final Handler h=new Handler(Looper.getMainLooper());
        private Runnable pending;
        @Override public boolean onStartJob(JobParameters args){
            int round=args.getExtras().getInt("round",2);
            if(round<1||round>2)return false;
            if(live()==Setup.CONNECT)App.self.connect();
            pending=()->{
                int step=live();
                prefs(this).edit().putInt("boot",boot(this)).putInt("step",step).putInt("round",round)
                    .putLong("when",System.currentTimeMillis()).apply();
                if(Startup.retry(step,round))schedule(this,round+1,50000L);
                pending=null;jobFinished(args,false);
            };
            h.postDelayed(pending,3000L);
            return true;
        }
        @Override public boolean onStopJob(JobParameters args){
            if(pending!=null)h.removeCallbacks(pending);
            pending=null;return false;
        }
    }
}
