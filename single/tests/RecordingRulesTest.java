package local.pura;
import java.util.*;
import static local.pura.RecordingRules.*;
public class RecordingRulesTest {
    static void expect(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: migration must never turn manual or corrupt preferences into all calls.
        expect(restore(null,true)==Mode.ALL && restore(null,false)==Mode.MANUAL);
        expect(restore("bad",true)==Mode.MANUAL && restore("SELECTED",true)==Mode.SELECTED);
        String n="+79990001234";
        Set<String> selected=Collections.singleton(n);
        for(String s:new String[]{n,"8 (999) 000-12-34","7 999 000 12 34","+7\u00a0999 000–12–34"}){
            expect(n.equals(key(s)));
            expect(matches(Mode.SELECTED,s,selected,Lookup.ERROR));
        }
        for(String s:new String[]{"",null,"unknown","-1","112","*123#","+7;9990001234","tel:123456","++234567","1234567890123456"}){
            expect(!matches(Mode.OUTSIDE,s,selected,Lookup.ABSENT));
            expect(!matches(Mode.SELECTED,s,selected,Lookup.ERROR));
        }
        expect(!matches(Mode.SELECTED,"+19990001234",selected,Lookup.ABSENT));
        expect(!matches(Mode.SELECTED,n,Collections.emptySet(),Lookup.ABSENT));
        expect(!matches(Mode.MANUAL,n,selected,Lookup.ABSENT));
        expect(matches(Mode.ALL,null,selected,Lookup.ERROR));
        expect(matches(Mode.OUTSIDE,n,selected,Lookup.ABSENT));
        expect(!matches(Mode.OUTSIDE,n,selected,Lookup.PRESENT));
        expect(!matches(Mode.OUTSIDE,n,selected,Lookup.ERROR));
        expect(!matches(Mode.OUTSIDE,n,selected,null));
        System.out.println("PASS: modes, upgrade, exact selection, hidden, unavailable and saved contacts");
    }
}
