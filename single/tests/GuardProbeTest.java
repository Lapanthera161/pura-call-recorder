package local.pura;

import android.content.Context;
import android.os.*;

// TEST: PuraSingle only. Real Android SIM/audio-mode queries, no AudioRecord, file or UI.
public final class GuardProbeTest {
    public static void main(String[] args)throws Exception{
        if(!Build.HARDWARE.startsWith("ranchu")||android.os.Process.myUid()!=2000)throw new AssertionError();
        Looper.prepareMainLooper();
        Class<?> thread=Class.forName("android.app.ActivityThread");
        thread.getMethod("initializeMainlineModules").invoke(null);
        Object main=thread.getMethod("systemMain").invoke(null);
        Context sys=(Context)thread.getMethod("getSystemContext").invoke(main);
        Context shell=sys.createPackageContext("com.android.shell",0);
        PhoneBridge.Probe phone=new PhoneBridge.Probe();
        long start=SystemClock.elapsedRealtime();
        CallGuard guard=new CallGuard(start);
        guard.pulse(start,true);
        boolean reported=false;
        while(SystemClock.elapsedRealtime()-start<20000){
            long now=SystemClock.elapsedRealtime();
            int state=phone.check(shell);
            guard.sample(now,state);
            if(!guard.keep(SystemClock.elapsedRealtime(),true,true)){
                CallGuard.Event event=guard.take();
                if(!reported||event==null||!("guard-audio".equals(event.reason)||"guard-idle".equals(event.reason)))
                    throw new AssertionError("Unexpected stop: "+(event==null?"none":event.reason));
                System.out.println("PASS hangup "+event.reason+" gap="+event.gap);
                System.exit(0);
            }
            if(!reported&&now-start>=6500){
                reported=true;
                System.out.println("PASS independent");
                System.out.flush();
            }
            SystemClock.sleep(400);
        }
        throw new AssertionError("Missed hangup");
    }
}
