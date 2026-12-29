package com.android.phone.recorder;

import android.os.*;
import local.pura.App;
import java.lang.reflect.Field;
import java.util.concurrent.*;

// TEST: isolated test APK with two in-process binder doubles and a simulated SIM state.
// The production service is never registered and no audio worker is included.
public final class DialerTest {
    static void set(RecorderServer s,String key,Object value)throws Exception{
        Field f=RecorderServer.class.getDeclaredField(key);f.setAccessible(true);f.set(s,value);
    }
    static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    static final class Audio extends Binder {
        int starts,stops;
        long start,last,maxGap;
        boolean simulateGuard,expired;
        final CountDownLatch gap=new CountDownLatch(1);
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
            in.enforceInterface("local.pura.v3");
            long now=SystemClock.elapsedRealtime();
            if(simulateGuard&&last>0){
                maxGap=Math.max(maxGap,now-last);
                // TEST: mirror only the existing 3 s silence-of-control safeguard, never capture audio.
                if(maxGap>=3000){
                    expired=true;
                    out.writeNoException();out.writeString("saved");out.writeLong(start);out.writeString("unknown_20100102030405.m4a");
                    out.writeInt(0);out.writeInt(0);out.writeLong(0);out.writeInt(1);
                    gap.countDown();return true;
                }
            }
            last=now;
            if(what==1){starts++;start=now;}
            if(what==3)stops++;
            out.writeNoException();out.writeString(what==3?"saved":"active");
            out.writeLong(start);out.writeString("");out.writeInt(what==3?0:1);return true;
        }
    }
    static final class Ui extends Binder {
        boolean failIndicator;
        int failures,ticks,delaySecondTick;
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
            in.enforceInterface("com.android.phone.recorder.IRecordServiceAdapter");
            if(what==3&&in.readInt()!=0&&failIndicator)return false;
            if(what==2&&in.readString()!=null){
                ticks++;
                if(ticks==2&&delaySecondTick>0)SystemClock.sleep(delaySecondTick);
                if(failures>0){failures--;return false;}
            }
            out.writeNoException();return true;
        }
    }
    static RecorderServer fixture(App app,Ui ui)throws Exception{
        RecorderServer s=new RecorderServer();
        set(s,"app",app);set(s,"bound",true);set(s,"adapter",ui);return s;
    }
    public static void verify(App app)throws Exception{
        Audio audio=new Audio();app.engine=audio;
        Ui ui=new Ui();RecorderServer s=fixture(app,null);
        app.testCall=false;
        s.toggle("unknown",SystemClock.elapsedRealtime(),0,null);
        set(s,"adapter",ui);s.poll();check(audio.starts==0,"early");
        app.testCall=true;s.poll();check(audio.starts==1&&app.busy,"delayed start");
        ui.failures=1;audio.start-=7000;s.poll();s.poll();
        check(audio.stops==0&&ui.ticks==3&&app.busy,"timer recovered at 7s");
        app.testCall=false;s.poll();check(audio.stops==1&&!app.busy&&!app.heartbeatStop(),"hangup");
        s=fixture(app,ui);long t=SystemClock.elapsedRealtime();
        s.toggle("unknown",t,0,ui);s.toggle("unknown",t+50,0,ui);
        app.testCall=true;s.poll();check(audio.starts==1,"cancelled");
        s=fixture(app,ui);ui.failIndicator=true;
        s.toggle("unknown",SystemClock.elapsedRealtime(),0,ui);
        check(audio.stops==2&&!app.busy,"missing indicator");
        s=fixture(app,ui);ui.failIndicator=false;ui.failures=3;
        s.toggle("unknown",SystemClock.elapsedRealtime(),0,ui);s.poll();s.poll();
        check(audio.stops==3&&!app.busy,"timer timeout");
        s=fixture(app,ui);s.toggle("unknown",SystemClock.elapsedRealtime(),0,ui);
        set(s,"bound",false);s.poll();
        check(audio.stops==4&&!app.busy,"detached");
        // TEST: block the second timer callback on the real serial poller with a SIM still active.
        Audio control=new Audio();control.simulateGuard=true;app.engine=control;
        Ui delayed=new Ui();delayed.delaySecondTick=3150;
        RecorderServer sim=fixture(app,delayed);
        Field field=RecorderServer.class.getDeclaredField("serial");field.setAccessible(true);
        ScheduledExecutorService queue=(ScheduledExecutorService)field.get(sim);
        try{
            queue.submit(()->sim.toggle("unknown",SystemClock.elapsedRealtime(),0,delayed)).get(2,TimeUnit.SECONDS);
            queue.scheduleWithFixedDelay(sim::poll,180,200,TimeUnit.MILLISECONDS);
            check(control.gap.await(7,TimeUnit.SECONDS),"no control gap");
            queue.submit(()->{}).get(2,TimeUnit.SECONDS);
            check(app.heartbeatStop()&&control.expired&&control.stops==0&&control.maxGap>=3000,"missed confirmation");
            check(app.testCall&&!app.busy&&app.permission()&&control.isBinderAlive(),"recording stopped, service alive");
        }finally{queue.shutdownNow();}
        app.testCall=false;
    }
}
