package local.pura;
import java.util.*;
import static local.pura.SpeechRules.*;
public final class CallNotesTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: no example text and no inferred commitment from an unconfirmed suggestion.
        Line intro=new Line(0,0,"алло привет"),offer=new Line(1,1,"давай привезу документы завтра в десять утра");
        CallNotes n=new CallNotes(Arrays.asList(intro,offer));
        ok(n.main.size()==1 && n.main.get(0)==offer && n.agreed.isEmpty());
        Line yes=new Line(6,0,"да договорились");
        n=new CallNotes(Arrays.asList(intro,offer,yes));
        ok(n.agreed.size()==1 && n.agreed.get(0)==offer);
        ok(new CallNotes(Arrays.asList(offer,new Line(6,1,"договорились"))).agreed.isEmpty());
        ok(new CallNotes(Arrays.asList(offer,new Line(6,0,"нет мы не договорились"))).agreed.isEmpty());
        ok(new CallNotes(Arrays.asList(intro,new Line(4,1,"пока"))).main.isEmpty());
        Line negative=new Line(1,1,"не смогу приехать завтра к обеду");
        ok(new CallNotes(Arrays.asList(negative,yes)).agreed.isEmpty());
        n=new CallNotes(Arrays.asList(offer,offer,offer,offer));
        ok(n.main.size()==1 && n.main.get(0).time==1);
        System.out.println("PASS: extractive notes, source links, confirmation, negations, duplicates");
    }
}
