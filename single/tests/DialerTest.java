package com.android.phone.recorder;

import android.os.*;
import local.pura.App;
import java.lang.reflect.Field;

// TEST: isolated test APK with two in-process binder doubles and a simulated SIM state.
// The production service is never registered and no audio worker is included.
public final class DialerTest {
    static void set(RecorderServer s,String key,Object value)throws Exception{
        Field f=RecorderServer.class.getDeclaredField(key);f.setAccessible(true);f.set(s,value);
    }
    static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    static final class Audio extends Binder {
        int starts,stops;
        long start;
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
            in.enforceInterface("local.pura.v3");
            if(what==1){starts++;start=SystemClock.elapsedRealtime();}
            if(what==3)stops++;
            out.writeNoException();out.writeString(what==3?"saved":"active");
            out.writeLong(start);out.writeString("");out.writeInt(what==3?0:1);return true;
        }
    }
    static final class Ui extends Binder {
        boolean failIndicator;
        int failures,ticks;
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
            in.enforceInterface("com.android.phone.recorder.IRecordServiceAdapter");
            if(what==3&&in.readInt()!=0&&failIndicator)return false;
            if(what==2&&in.readString()!=null){
                ticks++;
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
        app.testCall=false;s.poll();check(audio.stops==1&&!app.busy,"hangup");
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
        app.testCall=false;
    }
}
