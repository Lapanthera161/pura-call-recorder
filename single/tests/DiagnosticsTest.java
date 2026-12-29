package local.pura;

import static local.pura.Diagnostics.Event.*;

public final class DiagnosticsTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: distinguish the start, timer and heartbeat even if a partial file was saved.
        expect(Diagnostics.problem("dialer-missing")==DIALER);
        expect(Diagnostics.problem("call-not-ready")==CALL_NOT_READY);
        expect(Diagnostics.problem("timer-stop")==TIMER_STOP);
        expect(Diagnostics.problem("indicator-stop")==INDICATOR_STOP);
        expect(Diagnostics.problem("heartbeat-stop")==HEARTBEAT_STOP);
        expect(Diagnostics.problem("capture-stalled")==STALLED);
        expect(Diagnostics.problem("timer-retry")==TIMER_RETRY && !TIMER_RETRY.problem);
        // TEST: a ready desktop screen cannot predict readiness at the dialer tap.
        Diagnostics log=new Diagnostics("");
        log.start(1000,1,1501,true);
        log.observe(2000,true,true,true,true);
        log.observe(2100,true,true,true,true);
        expect(log.size()==2 && log.last()==CONNECTED);
        log.observe(3000,true,true,false,false);
        log.observe(3001,true,false,false,false);
        log.observe(3010,true,false,false,false);
        expect(log.size()==3 && log.last()==DIED && log.failure().time==3000);
        log.add(4000,AUTO_OFFLINE);
        log.add(5000,MANUAL_OFFLINE);
        log.observe(6000,true,true,true,true);
        expect(log.last()==RESTORED && log.failure().event==MANUAL_OFFLINE);
        String report=log.report();
        expect(report.contains("Автозапись") && report.contains("Кнопка") && report.contains("восстановлена"));
        // TEST: no phone numbers, paths or arbitrary strings can enter the journal.
        expect(Diagnostics.problem("folder-/sdcard/secret.m4a")==FOLDER);
        expect(Diagnostics.problem("binder-DeadObjectException")==TRANSFER);
        expect(Diagnostics.problem("audio-init-IOException")==AUDIO);
        expect(Diagnostics.problem("unknown +79990001234")==OTHER);
        Diagnostics restored=new Diagnostics(log.encode()+"\n5000|+79990001234\n0|DIED\nBAD");
        expect(restored.size()==log.size() && !restored.report().contains("79990001234"));
        restored.start(7000,1,1501,true);
        expect(restored.last()==REOPENED);
        restored.observe(8000,true,true,true,true);
        expect(restored.last()==RESTORED);
        restored.observe(9000,true,true,true,false);
        expect(restored.last()==NO_RESPONSE);
        restored.observe(9100,true,true,true,true);
        expect(restored.last()==RESTORED);
        restored.observe(9200,false,false,false,false);
        restored.observe(9300,false,false,false,false);
        expect(restored.last()==DISABLED);
        // TEST: boot / package replacement is detected only at the next observation.
        Diagnostics boot=new Diagnostics(restored.encode());
        boot.start(10000,2,1501,true);
        expect(boot.last()==REBOOT);
        Diagnostics upgrade=new Diagnostics(boot.encode());
        upgrade.start(11000,2,1502,true);
        expect(upgrade.last()==UPDATED);
        upgrade.observe(11100,true,true,true,true);
        upgrade.clear();
        upgrade.observe(11102,true,true,true,true);
        expect(upgrade.size()==0 && upgrade.failure()==null);
        for(int i=1;i<=200;i++)upgrade.add(12000+i,i%2==0?USB_OFF:USB_ON);
        expect(upgrade.size()==Diagnostics.LIMIT);
        expect(new Diagnostics(upgrade.encode()).size()==Diagnostics.LIMIT);
        System.out.println("PASS: lost link, offline dialer, retries, opt-out, restart, clock, bounded private history");
    }
}
