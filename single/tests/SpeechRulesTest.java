package local.pura;
import java.util.*;
import static local.pura.SpeechRules.*;
public class SpeechRulesTest {
    static void check(boolean ok){ if(!ok)throw new AssertionError(); }
    public static void main(String[] args) {
        // TEST: timestamp boundaries alone are not changes of speaker.
        List<Turn> a = Arrays.asList(new Turn(0,1.3f,0),new Turn(1.1f,2,1),new Turn(2.1f,4,0));
        check(at(a,1.2f)==BOTH && at(a,6)==UNKNOWN && at(a,.4f)==0);
        List<Line> lines=new ArrayList<>();
        words(lines,a,"a b c d",new float[]{.1f,.2f,.55f,.6f,1.2f,1.3f,1.6f},0);
        check(lines.size()==3 && lines.get(0).text.equals("a b") && lines.get(1).id==BOTH && lines.get(2).id==1);
        words(lines,a,"x",new float[]{.25f},2);
        check(lines.get(3).id==0 && lines.get(3).time==2.25f);
        words(lines,a,"test",new float[0],5);
        check(lines.get(4).id==UNKNOWN);
        // TEST: long words are not pauses. A real pause or an ASR window boundary
        // does not change the speaker. Only a different voice starts a new turn.
        List<Turn> dialog=Arrays.asList(new Turn(0,23,0),new Turn(23,26,1),new Turn(26,35,0));
        List<Line> grouped=new ArrayList<>();
        words(grouped,dialog,"long word",new float[]{0,.5f,1,1.7f,1.8f,1.9f,2,2.1f,2.2f},0);
        check(grouped.size()==1 && grouped.get(0).text.equals("long word"));
        words(grouped,dialog,"yes",new float[]{4,4.1f,4.2f},0);
        words(grouped,dialog,"more",new float[]{.2f,.3f,.4f,.5f},17);
        check(grouped.size()==1 && grouped.get(0).text.equals("long word… yes… more"));
        words(grouped,dialog,"a b",new float[]{.5f,.6f,3.8f},23);
        check(grouped.size()==3 && grouped.get(1).id==1 && grouped.get(2).id==0);
        check(grouped.get(0).time==0 && grouped.get(1).time==23.5f);
        // TEST: unknown, overlapping and ambiguous voices must never become a contact by default.
        float[] x={1,0}, y={0,1}, near={1,.01f};
        check(owner(null,new float[][]{x,y})==-1 && owner(x,new float[][]{x})==-1);
        check(owner(x,new float[][]{x,near})==-1 && owner(x,new float[][]{null,x})==-1);
        check(owner(x,new float[][]{y,x})==1 && owner(x,new float[][]{x,y})==0);
        check(owner(x,new float[][]{x,x,y})==-1 && owner(x,new float[][]{y,y})==-1);
        // TEST: a split voice can be suggested only when a clear profile boundary exists.
        check(Arrays.equals(suggest(x,new float[][]{x,y,near}),new boolean[]{true,false,true}));
        check(Arrays.equals(suggest(x,new float[][]{y,near,y}),new boolean[]{false,true,false}));
        check(suggest(x,new float[][]{x,near,near})==null);
        check(suggest(x,new float[][]{null,x,y})==null);
        check(suggest(null,new float[][]{x,y,x})==null);
        check(suggest(x,new float[][]{y,y,y})==null);
        check(unit(new float[]{0,0})==null && unit(new float[]{Float.NaN})==null);
        check(merge(x,y)==null && merge(x,near)!=null);
        check(reference(a,0).size()==2 && reference(a,0).stream().allMatch(t->t.end<=1.1f || t.start>=2));
        check(reference(a,1).get(0).start>=1.3f);
        check(reference(Arrays.asList(new Turn(0,3,1),new Turn(0,3,0)),0).isEmpty());
        System.out.println("PASS: words, overlap, fallback, speaker verification, profile guard");
    }
}
