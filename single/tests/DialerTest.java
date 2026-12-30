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
        volatile int starts,stops,polls;
        volatile long start,last,maxGap;
        volatile boolean simulateGuard,expired;
        volatile boolean slowControl,guardReport,indicated;
        volatile String fileNumber;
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
                    return true;
                }
            }
            last=now;
            if(what==1){
                starts++;start=now;fileNumber=in.readString();
                check(in.readStrongBinder()!=null&&in.readStrongBinder()!=null,"missing lifetime tokens");
            }
            if(what==2){
                polls++;
                indicated=in.readInt()!=0;
                if(slowControl){slowControl=false;SystemClock.sleep(1100);}
            }
            if(what==3)stops++;
            out.writeNoException();out.writeString(what==3?"saved":"active");
            out.writeLong(start);out.writeString("");out.writeInt(what==3?0:1);
            if(guardReport){
                if(what==3){out.writeInt(1);out.writeLong(64000);out.writeInt(0);}
                out.writeString(what==2&&indicated?"guard-kept":null);
                out.writeLong(9100);out.writeLong(now);
                out.writeLong(what==3?13500:0);out.writeLong(now);
            }
            return true;
        }
    }
    static final class Ui extends Binder {
        boolean failIndicator;
        volatile int failures,ticks,delaySecondTick;
        volatile String shown="";
        final CountDownLatch blocked=new CountDownLatch(1);
        final CountDownLatch returned=new CountDownLatch(1);
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
            in.enforceInterface("com.android.phone.recorder.IRecordServiceAdapter");
            if(what==3&&in.readInt()!=0&&failIndicator)return false;
            String value=what==2?in.readString():null;
            if(what==2&&value!=null){
                shown=value;
                ticks++;
                if(ticks==2&&delaySecondTick>0){
                    blocked.countDown();
                    SystemClock.sleep(delaySecondTick);
                    returned.countDown();
                }
                if(failures>0){failures--;return false;}
            }
            out.writeNoException();return true;
        }
    }
    static RecorderServer fixture(App app,Ui ui)throws Exception{
        RecorderServer s=new RecorderServer();
        set(s,"app",app);set(s,"bound",true);set(s,"adapter",ui);return s;
    }
    static ExecutorService executor(RecorderServer s,String name)throws Exception{
        Field f=RecorderServer.class.getDeclaredField(name);f.setAccessible(true);
        return (ExecutorService)f.get(s);
    }
    static void drain(RecorderServer s)throws Exception{
        executor(s,"timerQueue").submit(()->{}).get(2,TimeUnit.SECONDS);
        executor(s,"serial").submit(()->{}).get(2,TimeUnit.SECONDS);
    }
    public static void verify(App app)throws Exception{
        Audio audio=new Audio();app.engine=audio;
        Ui ui=new Ui();RecorderServer s=fixture(app,null);
        app.testCall=false;
        // TEST: preserve the dialer number even when the saved contact uses a different prefix.
        s.toggle("89990001234",SystemClock.elapsedRealtime(),0,null);
        set(s,"adapter",ui);s.poll();check(audio.starts==0,"early");
        app.testCall=true;s.poll();drain(s);check(audio.starts==1&&app.busy,"delayed start");
        check("89990001234".equals(audio.fileNumber),"domestic number rewritten");
        ui.failures=1;audio.start-=7000;s.poll();drain(s);s.poll();drain(s);
        check(audio.stops==0&&ui.ticks==3&&app.busy,"timer recovered at 7s");
        app.testCall=false;s.poll();check(audio.stops==1&&!app.busy&&!app.heartbeatStop(),"hangup");
        s=fixture(app,ui);long t=SystemClock.elapsedRealtime();
        s.toggle("unknown",t,0,ui);s.toggle("unknown",t+50,0,ui);
        app.testCall=true;s.poll();check(audio.starts==1,"cancelled");
        s=fixture(app,ui);ui.failIndicator=true;
        s.toggle("+79990001234",SystemClock.elapsedRealtime(),0,ui);drain(s);
        check("+79990001234".equals(audio.fileNumber),"international number rewritten");
        check(audio.stops==2&&!app.busy,"missing indicator");
        s=fixture(app,ui);ui.failIndicator=false;ui.failures=3;
        s.toggle("unknown",SystemClock.elapsedRealtime(),0,ui);drain(s);s.poll();drain(s);s.poll();drain(s);
        check(audio.stops==3&&!app.busy,"timer timeout");
        check("unknown".equals(audio.fileNumber),"hidden caller rewritten");
        s=fixture(app,ui);s.toggle("unknown",SystemClock.elapsedRealtime(),0,ui);
        set(s,"bound",false);s.poll();
        check(audio.stops==4&&!app.busy,"detached");
        slow(app,0);
        slow(app,1);
        slow(app,2);
        slow(app,3);
        // TEST: a slow control reply is reported separately from slow dialer transactions.
        app.testCall=true;
        Audio control=new Audio();app.engine=control;
        Ui normal=new Ui();s=fixture(app,normal);
        s.toggle("unknown",SystemClock.elapsedRealtime(),0,normal);drain(s);
        control.slowControl=true;
        s.poll();s.poll();drain(s);
        check(app.controlGap()&&app.busy&&!app.heartbeatStop(),"control delay");
        app.testCall=false;s.poll();drain(s);
        check(control.stops==1&&!app.busy,"stop after control delay");
        // TEST: a late second timer can be the first callback delivered after resuming the app.
        // Simulate 9.1s of inactivity on the serial queue, but a healthy independent worker.
        app.testCall=true;
        Audio live=new Audio();app.engine=live;
        Ui returning=new Ui();returning.delaySecondTick=9100;
        RecorderServer resumed=fixture(app,returning);
        resumed.toggle("unknown",SystemClock.elapsedRealtime(),0,returning);drain(resumed);
        live.start-=1000;
        resumed.poll();
        check(returning.blocked.await(2,TimeUnit.SECONDS)&&live.indicated,"confirmation not sent");
        live.guardReport=true;
        check(returning.returned.await(12,TimeUnit.SECONDS),"timer did not resume");drain(resumed);
        check(live.stops==0&&app.busy,"late callback stopped confirmed call");
        resumed.toggle("unknown",SystemClock.elapsedRealtime(),0,returning);drain(resumed);
        check(live.stops==1&&!app.busy&&app.guardReport(),"missing autonomous report or manual stop");
        app.testCall=false;
    }
    // TEST: use the real control queue. A blocked timer must not block a stop or lose confirmations.
    static void slow(App app,int stopMode)throws Exception{
        app.testCall=true;
        Audio control=new Audio();control.simulateGuard=true;app.engine=control;
        Ui delayed=new Ui();delayed.delaySecondTick=stopMode==3?9000:3150;
        RecorderServer sim=fixture(app,delayed);
        ScheduledExecutorService queue=(ScheduledExecutorService)executor(sim,"serial");
        try{
            queue.submit(()->sim.toggle("unknown",SystemClock.elapsedRealtime(),0,delayed)).get(2,TimeUnit.SECONDS);
            queue.scheduleWithFixedDelay(sim::poll,180,200,TimeUnit.MILLISECONDS);
            check(delayed.blocked.await(3,TimeUnit.SECONDS),"second tick");
            int before=control.polls;
            if(stopMode==0){
                check(delayed.returned.await(5,TimeUnit.SECONDS),"timer did not return");
                SystemClock.sleep(480);
                check(!control.expired&&control.stops==0&&control.maxGap<3000&&control.polls-before>=6,
                    "timer blocked recording, gap="+control.maxGap+" polls="+(control.polls-before));
                check(app.busy&&app.permission()&&control.isBinderAlive(),"recording and service live");
                check(delayed.ticks>=3&&delayed.ticks<=4&&delayed.shown.compareTo("00:04")>=0,"stale tick queue");
                check(app.timerDelay(),"missing numeric timer diagnostic");
            }
            if(stopMode==3){
                // TEST: a genuinely stuck dialer still has a finite window, without losing the worker.
                for(int i=0;i<172&&(control.stops==0||app.busy||!app.timerTimeout());i++)SystemClock.sleep(50);
                check(control.stops==1&&!control.expired&&control.maxGap<3000&&!app.busy&&app.timerTimeout(),
                    "timer deadline");
                check(delayed.returned.await(2,TimeUnit.SECONDS),"stuck timer did not return");
                drain(sim);
                check(control.stops==1&&delayed.ticks==2&&!app.heartbeatStop(),"late reply after timeout");
                return;
            }
            if(stopMode==2)sim.execute(()->sim.toggle("unknown",SystemClock.elapsedRealtime(),0,delayed));
            else app.testCall=false;
            for(int i=0;i<30&&(control.stops==0||app.busy);i++)SystemClock.sleep(30);
            check(control.stops==1&&!app.busy&&!control.expired,"prompt hangup or manual stop");
            if(stopMode!=0){
                check(delayed.returned.getCount()==1,"stop waited for timer");
                check(delayed.returned.await(5,TimeUnit.SECONDS),"callback never returned");
                SystemClock.sleep(300);
                check(delayed.ticks==2&&!app.busy&&control.stops==1&&control.starts==1,"late callback");
            }
            check(!app.heartbeatStop(),"unexpected heartbeat timeout");
        }finally{queue.shutdownNow();executor(sim,"timerQueue").shutdownNow();}
    }
}
