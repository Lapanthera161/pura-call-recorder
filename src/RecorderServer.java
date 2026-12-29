package com.android.phone.recorder;
import android.app.Service;
import android.content.Intent;
import android.os.*;
import android.media.MediaScannerConnection;
import java.io.*;
import java.util.concurrent.*;
import local.pura.*;

public final class RecorderServer extends Service {
    private static final String DESCRIPTOR="com.android.phone.recorder.IRecordService";
    private static final String ADAPTER=DESCRIPTOR+"Adapter";
    private final ScheduledExecutorService serial=Executors.newSingleThreadScheduledExecutor();
    // FIX: only serial owns recording state. A synchronous dialer IPC must never hold up a poll.
    private final ExecutorService timerQueue=Executors.newSingleThreadExecutor();
    private static final long WARN_MS=1000, INDICATOR_MS=1500, TIMER_MS=8000;
    private static final class Tick {
        final IBinder target;
        final long session,sent;
        final String text;
        volatile long indicated;
        boolean warned;
        Tick(IBinder ui,long id,String value,long now,boolean first){
            target=ui;session=id;text=value;sent=now;indicated=first?0:now;
        }
    }
    private volatile Tick inFlight;
    private volatile boolean clearing;
    private long activeBinding,lastControl;
    private volatile long maxGap,maxTimer;
    private volatile IBinder adapter;
    private volatile boolean bound,recording,closing;
    private volatile int presses,callbacks;
    private volatile String stage="idle",scan="none",time="";
    private volatile boolean pending;
    private volatile long binding;
    private volatile Logic.StartGate waiting;
    private String waitingNumber;
    private IBinder activeUi;
    private Logic.TimerGuard timer;
    private boolean retrying;
    private volatile boolean stopping;
    private volatile int queries,approved,timerTicks;
    private long lastPress=-5000;
    private volatile App app;
    private final Binder api=new Binder(){
        {attachInterface(null,DESCRIPTOR);}
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            if(code==INTERFACE_TRANSACTION)return super.onTransact(code,data,reply,flags);
            if(!Logic.allowed(Binder.getCallingUid(),code)||reply==null)return false;
            data.enforceInterface(DESCRIPTOR);
            if(code==2&&bound&&!closing)adapter=data.readStrongBinder();
            if(code==1 && bound && !closing){
                data.readString(); // Discard contact label
                final String number=Logic.number(data.readString());
                presses++;
                final long issued=SystemClock.elapsedRealtime(),session=binding;
                final IBinder original=adapter;
                execute(()->toggle(number,issued,session,original));
            }
            reply.writeNoException();
            // FIX: isAutoRecordNumber(number, specialPresentation). Do not retain either field.
            // InCallUI sends the usual voiceRecord transaction after approval.
            if(code==3){
                String candidate=data.readString();
                data.readInt();
                queries++;
                IBinder ui=adapter;
                // FIX: Huawei can query the policy before installing the UI adapter.
                // Approval alone cannot start recording. Only transaction 1 can do that.
                boolean yes=app.autoRecord(bound&&!closing&&(ui==null||ui.isBinderAlive()),pending||waiting!=null,candidate);
                if(yes)approved++;
                reply.writeInt(yes?1:0);
            }
            if(code==4)reply.writeString(null);
            if(code==5)reply.writeInt(recording?1:0);
            return true;
        }
    };
    void execute(Runnable r){try{serial.execute(r);}catch(RejectedExecutionException ignored){}}
    @Override public void onCreate(){
        super.onCreate();app=App.self;
        serial.scheduleWithFixedDelay(this::poll,180,200,TimeUnit.MILLISECONDS);
    }
    @Override public IBinder onBind(Intent intent){
        if(!"com.android.phone.action.voiceRecoderService".equals(intent.getAction()))return null;
        binding++;adapter=null;presses=queries=approved=0;
        bound=true;app.attached=true;app.connect();return api;
    }
    @Override public boolean onUnbind(Intent intent){
        app.diagnostic="queries="+queries+" approved="+approved+" commands="+presses+" ticks="+timerTicks+timings();
        bound=false;binding++;app.attached=false;
        if(approved>0&&presses==0)event("auto-no-command");
        execute(()->stopFor("unbound"));return false;
    }
    @Override public void onDestroy(){
        closing=true;bound=false;app.attached=false;
        execute(()->{
            stopFor("unbound");
            for(int i=0;i<24&&pending;i++){SystemClock.sleep(90);poll();}
            timerQueue.shutdown();serial.shutdown();
        });
        super.onDestroy();
    }
    void event(String reason){if(App.CATALOG)app.recordingProblem(reason);}
    void toggle(String number,long now,long session,IBinder original){
        if(!bound||closing||session!=binding)return;
        if(waiting!=null){end();lastPress=now;return;}
        if(pending){stopFor("stop-command");lastPress=now;return;}
        if(now-lastPress<500)return;
        lastPress=now;
        waitingNumber=number;
        waiting=new Logic.StartGate(now,session,original);
        tryStart(false);
    }
    // FIX: retry on the existing serial poll, never sleep on the phone's binder thread.
    void tryStart(boolean retry){
        IBinder ui=adapter;
        Logic.Step step=waiting.check(SystemClock.elapsedRealtime(),binding,bound&&!closing,
            ui,ui!=null&&ui.isBinderAlive(),!clearing&&app.call());
        if(step==Logic.Step.WAIT&&App.CATALOG){
            if(!retry){stage="waiting";event("wait-call");}
            return;
        }
        String number=waitingNumber;
        waitingNumber=null;waiting=null;
        if(step==Logic.Step.CANCEL)return;
        if(step!=Logic.Step.START){
            stage=!App.CATALOG?"no-active-call":(step==Logic.Step.NO_UI||clearing)?"dialer-missing":"call-not-ready";
            app.recordingProblem(stage);return;
        }
        if(!app.permission()||app.engine==null){
            stage="no-shizuku";app.handler.post(app::connect);
            app.recordingProblem(stage);return;
        }
        if(!bound||closing||ui!=adapter||!ui.isBinderAlive()||!app.call()){
            event(ui!=adapter||!ui.isBinderAlive()?"dialer-missing":"call-not-ready");return;
        }
        if(retry)event("start-ready");
        activeBinding=binding;lastControl=maxGap=maxTimer=0;
        activeUi=ui;timer=new Logic.TimerGuard();retrying=false;
        scan="none";time="";stopping=false;pending=true;
        // FIX: keep the original prefix. Renaming a file cannot fix Huawei's contact-to-call comparison.
        request(1,number);
    }
    void stopFor(String reason){
        boolean log=(pending&&!stopping)||waiting!=null;
        end();
        if(log)event(reason);
    }
    void end(){
        if(waiting!=null){waiting=null;waitingNumber=null;stage="cancelled";}
        if(pending&&!stopping){stopping=true;request(3,null);}
    }
    void poll(){
        try{
            if(waiting!=null){tryStart(true);return;}
            if(!pending)return;
            if(!bound||closing||binding!=activeBinding)stopFor("unbound");
            else if(adapter!=activeUi||!activeUi.isBinderAlive())stopFor("dialer-missing");
            else if(!app.call())stopFor("call-ended");
            else if(!app.permission())stopFor("connection-lost");
            if(pending)request(2,null);
        }catch(Throwable e){reset("connection-lost");}
    }
    void request(int what,String number){
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken("local.pura.v3");
            if(what==1)in.writeString(number);
            long now=SystemClock.elapsedRealtime();
            long gap=lastControl==0?0:now-lastControl;
            lastControl=now;
            maxGap=Math.max(maxGap,gap);
            boolean accepted=app.engine.transact(what,in,out,0);
            if(gap>=WARN_MS)delay("control-gap",gap);
            if(!accepted)throw new IOException();
            out.readException();stage=out.readString();long start=out.readLong();
            String file=out.readString(); boolean alive=out.readInt()!=0;
            if(!alive){
                boolean ok="saved".equals(stage);
                reset(stage);
                if(ok && file!=null && file.matches("(unknown|\\+?[0-9]{3,20})_[0-9]{14}\\.m4a")){
                    scan="requested";
                    String path=android.os.Environment.getExternalStorageDirectory()+"/Sounds/CallRecord/"+file;
                    MediaScannerConnection.scanFile(app,new String[]{path},new String[]{"audio/mp4"},(p,u)->{
                        scan=u==null?"not-indexed":"indexed";app.last="Файл M4A сохранён"+(u==null?" · нет в медиатеке":" · добавлен в медиатеку");
                        app.getSharedPreferences("test",0).edit().putString("scan",scan).apply();
                    });
                    // FIX: after successful save only. No indexing on the binder or capture thread.
                    if(App.CATALOG){
                        // FIX: optional trailing fields. A missed SIM lookup must not discard audio.
                        if(out.dataAvail()>=12)CatalogStore.rememberLine(app,file,out.readInt(),out.readLong());
                        android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(()->CatalogStore.register(app,file));
                    }
                    app.notice("Запись сохранена в Sounds/CallRecord");
                }
                if(App.CATALOG&&out.dataAvail()==4&&out.readInt()==1)event("heartbeat-stop");
            }else if(!stopping&&"active".equals(stage)&&start>0){
                refreshTimer(start);
            }
        }catch(Throwable e){reset("binder-"+e.getClass().getSimpleName());}
        finally{out.recycle();in.recycle();}
    }
    private void delay(String kind,long ms){
        if(App.CATALOG)app.recordingDelay(kind,ms);
    }
    private boolean attached(IBinder ui,long id){
        return bound&&!closing&&binding==id&&adapter==ui&&ui.isBinderAlive();
    }
    private boolean current(Tick tick){
        return inFlight==tick&&!stopping&&attached(tick.target,tick.session);
    }
    // FIX: one outstanding update per recording. Skip missed seconds, never replay a queue of ticks.
    private void refreshTimer(long start){
        long now=SystemClock.elapsedRealtime();
        if(inFlight!=null){
            Tick tick=inFlight;
            long elapsed=now-tick.sent;
            if(expired(tick,elapsed))return;
            if(elapsed>=WARN_MS&&!tick.warned){
                tick.warned=true;delay("timer-wait",elapsed);
            }
            return;
        }
        String next=Logic.clock((now-start)/1000);
        if(next.equals(time))return;
        Tick tick=new Tick(activeUi,activeBinding,next,now,!recording);
        inFlight=tick;
        recording=true;app.busy=true;
        timerQueue.execute(()->{
            if(!current(tick))return;
            if(tick.indicated==0){
                if(!notifyUI(tick.target,1,null)||!current(tick)||!notifyUI(tick.target,3,"on")){
                    execute(()->{if(inFlight==tick&&!stopping)stopFor("indicator-stop");});
                    return;
                }
                tick.indicated=SystemClock.elapsedRealtime();
            }
            if(!current(tick))return;
            boolean ok=notifyUI(tick.target,2,tick.text);
            long elapsed=SystemClock.elapsedRealtime()-tick.sent;
            execute(()->complete(tick,ok,elapsed));
        });
    }
    private boolean expired(Tick tick,long elapsed){
        long indicated=tick.indicated;
        if((indicated==0?elapsed:indicated-tick.sent)>=INDICATOR_MS){
            stopFor("indicator-stop");return true;
        }
        if(elapsed<TIMER_MS)return false;
        maxTimer=Math.max(maxTimer,elapsed);
        end();delay("timer-timeout",elapsed);return true;
    }
    private void complete(Tick tick,boolean ok,long elapsed){
        // FIX: ignore replies after hangup, a manual stop or replacement by another recording.
        if(inFlight!=tick||stopping)return;
        if(expired(tick,elapsed))return;
        inFlight=null;
        maxTimer=Math.max(maxTimer,elapsed);
        if(elapsed>=WARN_MS)delay("timer-delay",elapsed);
        if(!timer.keep(ok,attached(tick.target,tick.session))){stopFor("timer-stop");return;}
        if(ok){
            time=tick.text;timerTicks++;
            if(retrying)event("timer-ok");
        }else if(!retrying)event("timer-retry");
        retrying=!ok;
    }
    private String timings(){return " maxGapMs="+maxGap+" maxTimerMs="+maxTimer;}
    void reset(String result){
        inFlight=null;
        waiting=null;waitingNumber=null;pending=false;stopping=false;stage=result;app.busy=false;
        if(recording){
            recording=false;
            IBinder ui=activeUi;
            long id=activeBinding;
            clearing=true;
            timerQueue.execute(()->{
                try{
                    if(attached(ui,id))notifyUI(ui,2,null);
                    if(attached(ui,id))notifyUI(ui,3,null);
                }finally{clearing=false;}
            });
        }
        activeUi=null;
        app.getSharedPreferences("test",0).edit().putString("stage",stage).putInt("ticks",callbacks).apply();
        if(!"saved".equals(result))app.recordingProblem(result);
    }
    private boolean notifyUI(IBinder ui,int what,String value){
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(ADAPTER);
            if(what==2)in.writeString(value);
            if(what==3)in.writeInt(value==null?0:1);
            if(ui!=adapter||!ui.transact(what,in,out,0))return false;
            out.readException();callbacks++;return true;
        }catch(Throwable e){return false;}
        finally{in.recycle();out.recycle();}
    }
    @Override protected void dump(FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("Pura3 stage="+stage+" scan="+scan+" events="+presses+" callbacks="+callbacks+" time="+time+
             " queries="+queries+" approved="+approved+" ticks="+timerTicks+
             timings()+" bound="+bound+" adapter="+(adapter!=null)+" inCall="+app.call()+" engine="+(app.engine!=null));
    }
}
