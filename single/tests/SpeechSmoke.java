package local.pura;
import java.io.*;
import java.util.*;

// TEST: invoke only with the two public speech samples. No recordings, profiles or app permissions.
public class SpeechSmoke {
    public static void main(String[] args) throws Exception {
        SpeechEngine engine=new SpeechEngine(new File("."));
        for(String name:new String[]{"read.m4a","call.m4a"}){
            long start=System.currentTimeMillis();
            float[] x;
            try(FileInputStream in=new FileInputStream(name)){ x=SpeechEngine.decode(in.getFD()); }
            SpeechEngine.Result r=engine.run(x,true,stage->{});
            float[] v=engine.example(x);
            int chars=0,previous=-99;
            for(SpeechRules.Line line:r.lines){
                if(line.time<0 || line.time>=r.seconds+1)throw new AssertionError();
                // TEST: consecutive lines from the same known speaker must be merged.
                if(line.id>=0 && line.id==previous)throw new AssertionError("fragmented turn");
                previous=line.id;
                chars+=line.text.length();
            }
            // TEST: exercise the exact production Russian rules on Android's regex engine.
            CallNotes notes=new CallNotes(r.lines);
            for(SpeechRules.Line line:r.lines)CallDates.find(line.text,java.time.LocalDate.now());
            if(CallDates.find("завтра в пятнадцать тридцать",java.time.LocalDate.now()).get(0).time.getHour()!=15)
                throw new AssertionError();
            if(chars<6 || r.turns.isEmpty() || v==null)throw new AssertionError();
            System.out.println("PASS "+name+" "+r.seconds+"s, voices="+r.speakers.length+", lines="+r.lines.size()+
                ", letters="+chars+", profile="+v.length+", elapsed="+(System.currentTimeMillis()-start)+"ms");
        }
        System.exit(0);
    }
}
