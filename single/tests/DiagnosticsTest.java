package local.pura;

import static local.pura.Diagnostics.Event.*;

public final class DiagnosticsTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: a late report must tell a successful takeover from a failed SIM check.
        Diagnostics control=new Diagnostics("");
        for(String code:new String[]{"guard-kept","guard-idle","guard-audio","guard-switch","guard-multiple",
                "guard-indicator","guard-denied","guard-error","guard-stale","guard-unbound","guard-client","guard-dialer",
                "worker-wait","device-sleep","recorded-ms"}){
            Diagnostics.Event reason=Diagnostics.problem(code);
            expect(reason!=OTHER);
            control.add(10000,reason,1213315);
            expect(control.last()==reason);
        }
        String history=new Diagnostics(control.encode()).report();
        expect(history.contains("1213315 мс")&&history.contains("20:13"));
        expect(!Diagnostics.problem("guard-kept").problem&&Diagnostics.problem("guard-stale").problem);
        control.add(8000,GUARD_AUDIO,2300);
        expect(new Diagnostics(control.encode()).newest().get(control.size()-1).time==8000);
        // TEST: a USB cable may power a Wi-Fi session. Never infer the launcher from power.
        Diagnostics launchLog=new Diagnostics("");
        for(String route:new String[]{"usb","wifi"})for(String runner:new String[]{"setsid","nohup"}){
            Diagnostics.Event event=Diagnostics.launch(route+"-"+runner);
            expect(event!=null&&event.text.contains(route.equals("usb")?"USB":"Wi-Fi"));
            expect(event.text.contains(runner)&&event.text.contains("резерв")==runner.equals("nohup"));
            launchLog.add(10000,event);
            expect(new Diagnostics(launchLog.encode()).report().contains(event.text));
        }
        for(String invalid:new String[]{null,"","usb","wifi-other","usb-setsid\nextra","ip-setsid"})
            expect(Diagnostics.launch(invalid)==null);
        // TEST: distinguish the start, timer and heartbeat even if a partial file was saved.
        expect(Diagnostics.problem("dialer-missing")==DIALER);
        expect(Diagnostics.problem("call-not-ready")==CALL_NOT_READY);
        expect(Diagnostics.problem("timer-stop")==TIMER_STOP);
        expect(Diagnostics.problem("indicator-stop")==INDICATOR_STOP);
        expect(Diagnostics.problem("heartbeat-stop")==HEARTBEAT_STOP);
        expect(Diagnostics.problem("capture-stalled")==STALLED);
        expect(Diagnostics.problem("timer-retry")==TIMER_RETRY && !TIMER_RETRY.problem);
        // TEST: delay values are bounded milliseconds and survive an upgrade of old event history.
        Diagnostics delayed=new Diagnostics("1,1901,1\n5000|CONNECTED");
        delayed.add(6000,TIMER_WAIT,1120);
        delayed.add(9000,TIMER_DELAY,3150);
        delayed.add(9200,CONTROL_GAP,1240);
        Diagnostics read=new Diagnostics(delayed.encode()+"\n9800|TIMER_DELAY|+79999990000\n9900|TIMER_WAIT|path");
        expect(read.size()==4&&read.newest().get(0).duration==1240);
        expect(read.report().contains("3150 мс")&&read.report().contains("1240 мс"));
        expect(!read.report().contains("79999990000")&&!read.report().contains("path"));
        expect(read.failure()==null&&read.report().contains(CONNECTED.text));
        expect(!TIMER_DELAY.problem&&TIMER_TIMEOUT.problem);
        expect(Diagnostics.problem("timer-delay")==TIMER_DELAY&&Diagnostics.problem("timer-wait")==TIMER_WAIT);
        expect(Diagnostics.problem("timer-timeout")==TIMER_TIMEOUT&&Diagnostics.problem("control-gap")==CONTROL_GAP);
        read.add(10000,CONTROL_GAP,-1);read.add(10000,CONTROL_GAP,86400001);
        read.add(10000,CONNECTED,7777);
        expect(read.size()==4);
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
