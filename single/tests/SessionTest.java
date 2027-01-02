package local.pura;
// TEST: the boot receiver, a recently opened UI or a stored preference cannot prove a live session.
public class SessionTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        expect(!Session.accept(1000,true,false,2213));
        expect(!Session.accept(2000,false,false,2213));
        expect(!Session.accept(2000,true,true,2213));
        expect(!Session.accept(2000,true,false,1501));
        expect(!Session.accept(2000,true,false,1500));
        expect(!Session.accept(2000,true,false,1400));
        expect(!Session.accept(2000,true,false,1600));
        expect(!Session.accept(2000,true,false,1620));
        expect(!Session.accept(2000,true,false,1621));
        expect(!Session.accept(2000,true,false,1700));
        expect(!Session.accept(2000,true,false,1701));
        expect(!Session.accept(2000,true,false,1800));
        expect(!Session.accept(2000,true,false,1801));
        expect(!Session.accept(2000,true,false,1802));
        expect(!Session.accept(2000,true,false,1803));
        expect(!Session.accept(2000,true,false,1900));
        expect(!Session.accept(2000,true,false,1901));
        expect(!Session.accept(2000,true,false,1902));
        expect(!Session.accept(2000,true,false,1903));
        expect(!Session.accept(2000,true,false,1904));
        expect(!Session.accept(2000,true,false,1905));
        // TEST: an old worker cannot identify a new launch.
        expect(!Session.accept(2000,true,false,2000));
        expect(!Session.accept(2000,true,false,2100));
        expect(!Session.accept(2000,true,false,2101));
        expect(!Session.accept(2000,true,false,2102));
        // TEST: the saved Wi-Fi key can carry over, the old worker cannot.
        expect(!Session.accept(2000,true,false,2103));
        // TEST: reject a worker using the old single-integer sync response.
        expect(!Session.accept(2000,true,false,2110));
        // TEST: creation and restore require the matching worker.
        expect(!Session.accept(2000,true,false,2111));
        expect(!Session.accept(2000,true,false,2112));
        expect(!Session.accept(2000,true,false,2200));
        expect(!Session.accept(2000,true,false,2201));
        // TEST: reject 2.2.0 workers after the upgrade.
        expect(!Session.accept(2000,true,false,2202));
        expect(!Session.accept(2000,true,false,2210));
        // TEST: refuse the previous test worker after replacing the APK.
        expect(!Session.accept(2000,true,false,2211));
        expect(!Session.accept(2000,true,false,2212));
        expect(Session.accept(2000,true,false,2213));
        // TEST: only the same bound session can complete a late, explicit command.
        Object ui=new Object();
        Logic.StartGate start=new Logic.StartGate(100,4,ui);
        expect(start.check(100,4,true,ui,true,false)==Logic.Step.WAIT);
        expect(start.check(490,4,true,ui,true,true)==Logic.Step.START);
        expect(start.check(490,5,true,ui,true,true)==Logic.Step.CANCEL);
        expect(start.check(490,4,false,ui,true,true)==Logic.Step.CANCEL);
        expect(start.check(490,4,true,new Object(),true,true)==Logic.Step.CANCEL);
        expect(start.check(490,4,true,ui,false,true)==Logic.Step.NO_UI);
        expect(start.check(1300,4,true,ui,true,false)==Logic.Step.NO_CALL);
        expect(start.check(1310,4,true,ui,true,true)==Logic.Step.NO_CALL);
        Logic.StartGate late=new Logic.StartGate(100,4,null);
        expect(late.check(100,4,true,null,false,true)==Logic.Step.WAIT);
        expect(late.check(200,4,true,ui,true,true)==Logic.Step.START);
        expect(late.check(1300,4,true,null,false,true)==Logic.Step.NO_UI);
        // TEST: one failed timer tick must not cut audio. A missing indicator is fatal.
        Logic.TimerGuard timer=new Logic.TimerGuard();
        expect(timer.keep(false,true) && timer.keep(false,true) && timer.keep(true,true));
        expect(timer.keep(false,true) && timer.keep(false,true) && !timer.keep(false,true));
        expect(!new Logic.TimerGuard().keep(false,false));
        // TEST: opt-in, live service, bound phone and idle recorder are all mandatory.
        for(int bits=0;bits<16;bits++){
            boolean all=(bits&1)!=0, ready=(bits&2)!=0, attached=(bits&4)!=0, busy=(bits&8)!=0;
            expect(Session.autoRecord(all,ready,attached,busy)==(bits==7));
        }
        expect(!Session.ready(true,false,false));
        expect(!Session.ready(false,true,true));
        expect(!Session.ready(true,true,false));
        expect(Session.ready(true,true,true));
        expect(Session.retry(0)==300 && Session.retry(4)==4800 && Session.retry(5)==-1);
        System.out.println("PASS: shell only, consent, version, duplicate, stale and bounded recovery");
    }
}
