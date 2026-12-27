package local.pura;
// TEST: the boot receiver, a recently opened UI or a stored preference cannot prove a live session.
public class SessionTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        expect(!Session.accept(1000,true,false,1600));
        expect(!Session.accept(2000,false,false,1600));
        expect(!Session.accept(2000,true,true,1600));
        expect(!Session.accept(2000,true,false,1501));
        expect(!Session.accept(2000,true,false,1500));
        expect(!Session.accept(2000,true,false,1400));
        expect(Session.accept(2000,true,false,1600));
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
