package local.pura;
// TEST: the boot receiver, a recently opened UI or a stored preference cannot prove a live session.
public class SessionTest {
    static void expect(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        expect(!Session.accept(1000,true,false,1200));
        expect(!Session.accept(2000,false,false,1200));
        expect(!Session.accept(2000,true,true,1200));
        expect(!Session.accept(2000,true,false,1100));
        expect(Session.accept(2000,true,false,1200));
        expect(!Session.ready(true,false,false));
        expect(!Session.ready(false,true,true));
        expect(!Session.ready(true,true,false));
        expect(Session.ready(true,true,true));
        expect(Session.retry(0)==300 && Session.retry(4)==4800 && Session.retry(5)==-1);
        System.out.println("PASS: shell only, consent, version, duplicate, stale and bounded recovery");
    }
}
