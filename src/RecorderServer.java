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
    private volatile IBinder adapter;
    private volatile boolean bound,recording,closing;
    private volatile int presses,callbacks;
    private volatile String stage="idle",scan="none",time="";
    private volatile boolean pending;
    private boolean stopping;
    private volatile int queries,approved,timerTicks;
    private long lastPress=-5000;
    private volatile App app;
    private final Binder api=new Binder(){
        {attachInterface(null,DESCRIPTOR);}
        @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
            if(code==INTERFACE_TRANSACTION)return super.onTransact(code,data,reply,flags);
            if(!Logic.allowed(Binder.getCallingUid(),code)||reply==null)return false;
            data.enforceInterface(DESCRIPTOR);
            if(code==2)adapter=data.readStrongBinder();
            if(code==1 && bound && !closing){
                data.readString(); // Discard contact label
                final String number=Logic.number(data.readString());
                presses++;
                execute(()->toggle(number));
            }
            reply.writeNoException();
            // FIX: isAutoRecordNumber(number, specialPresentation). Do not retain either field.
            // InCallUI sends the usual voiceRecord transaction after approval.
            if(code==3){
                String candidate=data.readString();
                data.readInt();
                queries++;
                IBinder ui=adapter;
                boolean yes=app.autoRecord(bound&&!closing&&ui!=null&&ui.isBinderAlive(),pending,candidate);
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
        bound=true;app.attached=true;app.connect();return api;
    }
    @Override public boolean onUnbind(Intent intent){
        app.diagnostic="queries="+queries+" approved="+approved+" commands="+presses+" ticks="+timerTicks;
        bound=false;app.attached=false;execute(this::end);return false;
    }
    @Override public void onDestroy(){
        closing=true;bound=false;app.attached=false;
        execute(()->{
            end();
            for(int i=0;i<24&&pending;i++){SystemClock.sleep(90);poll();}
            serial.shutdown();
        });
        super.onDestroy();
    }
    void toggle(String number){
        long now=SystemClock.elapsedRealtime();
        if(now-lastPress<500)return;
        lastPress=now;
        if(pending){end();return;}
        if(!bound||closing||adapter==null||!adapter.isBinderAlive()||!app.call()){
            stage="no-active-call";app.recordingProblem(stage);return;
        }
        if(!app.permission()||app.engine==null){
            stage="no-shizuku";app.handler.post(app::connect);
            app.recordingProblem(stage);return;
        }
        scan="none";time="";stopping=false;pending=true;
        request(1,number);
    }
    void end(){
        if(pending&&!stopping){stopping=true;request(3,null);}
    }
    void poll(){
        if(!pending)return;
        try{
            if(!bound||closing||adapter==null||!adapter.isBinderAlive()||!app.call()||!app.permission())end();
            if(pending)request(2,null);
        }catch(Throwable e){reset("connection-lost");}
    }
    void request(int what,String number){
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken("local.pura.v3");
            if(what==1)in.writeString(number);
            if(!app.engine.transact(what,in,out,0))throw new IOException();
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
            }else if(!stopping&&"active".equals(stage)&&start>0){
                if(!recording){
                    recording=true;app.busy=true;
                    if(!notifyUI(1,null)||!notifyUI(3,"on")){end();return;}
                }
                String next=Logic.clock((SystemClock.elapsedRealtime()-start)/1000);
                if(!next.equals(time)){time=next;if(!notifyUI(2,time))end();else timerTicks++;}
            }
        }catch(Throwable e){reset("binder-"+e.getClass().getSimpleName());}
        finally{out.recycle();in.recycle();}
    }
    void reset(String result){
        pending=false;stopping=false;stage=result;app.busy=false;
        if(recording){recording=false;notifyUI(2,null);notifyUI(3,null);}
        app.getSharedPreferences("test",0).edit().putString("stage",stage).putInt("ticks",callbacks).apply();
        if(!"saved".equals(result))app.recordingProblem(result);
    }
    boolean notifyUI(int what,String value){
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(ADAPTER);
            if(what==2)in.writeString(value);
            if(what==3)in.writeInt(value==null?0:1);
            if(!adapter.transact(what,in,out,0))return false;
            out.readException();callbacks++;return true;
        }catch(Throwable e){return false;}
        finally{in.recycle();out.recycle();}
    }
    @Override protected void dump(FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("Pura3 stage="+stage+" scan="+scan+" events="+presses+" callbacks="+callbacks+" time="+time+
             " queries="+queries+" approved="+approved+" ticks="+timerTicks+
             " bound="+bound+" adapter="+(adapter!=null)+" inCall="+app.call()+" engine="+(app.engine!=null));
    }
}
