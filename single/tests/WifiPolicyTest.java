package local.pura;
import static local.pura.WifiPolicy.*;
public final class WifiPolicyTest {
    static void expect(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: foreground handoff only, not a way to pair when the owner is absent.
        expect(offer(2000,true,true,100,101,"0123456789"));
        expect(!offer(10000,true,true,100,101,"0123456789"));
        expect(!offer(2000,false,true,100,101,"0123456789"));
        expect(!offer(2000,true,false,100,101,"0123456789"));
        expect(!offer(2000,true,true,100,90100,"0123456789"));
        expect(!offer(2000,true,true,100,99,"0123456789"));
        expect(!offer(2000,true,true,100,101,"0123456789Z"));
        expect(!reuse(false,true,true)&&!reuse(true,false,true)&&!reuse(true,true,false)&&reuse(true,true,true));
        // TEST: refuse automatic starts until BOTH opt-ins, a saved pairing, Wi-Fi and idle call state.
        for(int i=0;i<64;i++){
            boolean run=eligible((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0,(i&16)!=0,(i&32)!=0);
            expect(run==(i==15));
        }
        // TEST: never trust an IP supplied by another host, a TCP port or a malformed pairing prompt.
        expect(!port(5555)&&!port(-1)&&!port(65536)&&port(35499)&&!port(80));
        expect(code("0123456789")&&!code("123456")&&!code("1234567890\n")&&!code("12345 ")&&!code(null));
        expect(!needsEnable(1,false)&&!needsEnable(-1,false)&&!needsEnable(0,true)&&needsEnable(0,false));
        expect(!retry(3)&&!retry(-1)&&retry(0)&&retry(2));
        expect(!allowed(0,1)&&!allowed(1,0)&&allowed(1,1)&&!allowed(-1,1));
        // TEST: first boot attempt asks once for expedited Wi-Fi, with no delay constraint.
        java.util.List<String> jobs=new java.util.ArrayList<>();
        expect(enqueue(0,true,(fast,delay)->jobs.add(fast+":"+delay)));
        expect(jobs.toString().equals("[true:0]"));
        // TEST: Android may reject the expedited request when out of quota.
        jobs.clear();
        expect(enqueue(0,true,(fast,delay)->{jobs.add(fast+":"+delay);return !fast;}));
        expect(jobs.toString().equals("[true:0, false:3000]"));
        jobs.clear();
        expect(!enqueue(0,true,(fast,delay)->{jobs.add(fast+":"+delay);return false;}));
        expect(jobs.toString().equals("[true:0, false:3000]"));
        // TEST: APK replacement can request priority once. Binder loss and retries stay normal.
        jobs.clear();
        expect(enqueue(0,true,(fast,delay)->jobs.add(fast+":"+delay)));
        expect(enqueue(1,true,(fast,delay)->jobs.add(fast+":"+delay)));
        expect(enqueue(2,true,(fast,delay)->jobs.add(fast+":"+delay)));
        expect(jobs.toString().equals("[true:0, false:20000, false:90000]"));
        jobs.clear();
        for(int i=-1;i<=3;i++){
            expect(enqueue(i,false,(fast,delay)->jobs.add(fast+":"+delay))==retry(i));
        }
        expect(enqueue(1,true,(fast,delay)->jobs.add(fast+":"+delay)));
        expect(jobs.toString().equals("[false:3000, false:20000, false:90000, false:20000]"));
        // TEST: even after multiple system retries during one call all three attempts remain.
        for(int i=0;i<8;i++){
            expect(defer((i&1)!=0,(i&2)!=0,(i&4)!=0)==(i!=0));
        }
        int attempt=0;
        for(int i=0;i<20;i++)if(!defer(false,true,true))attempt++;
        expect(attempt==0&&!defer(false,false,false)&&retry(attempt));
        System.out.println("PASS: optional Wi-Fi, service consent, lockout, bounded attempts and cleanup");
    }
}
