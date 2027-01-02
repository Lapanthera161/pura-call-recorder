package local.pura;

import java.util.*;
import java.util.regex.*;

// FIX: use speech intervals, never alternating labels or the order of the first words.
final class SpeechRules {
    static final int BOTH=-2, UNKNOWN=-1;
    static final class Turn {
        final float start,end;
        final int id;
        Turn(float a,float b,int speaker){start=a;end=b;id=speaker;}
    }
    static final class Line {
        final float time;
        int id;
        float last;
        String text;
        Line(float at,int speaker,String word){time=last=at;id=speaker;text=word;}
    }
    static int at(List<Turn> a,float time){
        int found=UNKNOWN, near=UNKNOWN;
        float distance=.22f;
        for(Turn t:a){
            if(t.start<=time && time<t.end){
                if(found>=0 && found!=t.id)return BOTH;
                found=t.id;
            }else{
                float d=Math.max(t.start-time,time-t.end);
                if(d<distance){near=t.id;distance=d;}
            }
        }
        return found==UNKNOWN?near:found;
    }
    static void words(List<Line> lines,List<Turn> turns,String text,float[] stamps,float offset){
        if(text.trim().isEmpty())return;
        if(stamps==null || stamps.length!=text.length()){
            lines.add(new Line(offset,UNKNOWN,text.trim()));return;
        }
        Matcher m=Pattern.compile("\\S+").matcher(text);
        while(m.find()){
            float time=offset+stamps[m.start()];
            int id=at(turns,offset+stamps[(m.start()+m.end()-1)/2]);
            Line prev=lines.isEmpty()?null:lines.get(lines.size()-1);
            // FIX: measure silence after the last token, not from the start of a long word.
            // Keep the first seek position even across several recognition windows.
            if(prev!=null && prev.id==id && (id>=0 || time-prev.last<1.35f)){
                prev.text+=(time-prev.last>=1.2f?"… ":" ")+m.group();
            }else{
                prev=new Line(time,id,m.group());
                lines.add(prev);
            }
            prev.last=offset+stamps[m.end()-1];
        }
    }
    // Return only uncontested audio for profile creation, longest excerpt first.
    static List<Turn> reference(List<Turn> turns,int id){
        List<Turn> clean=new ArrayList<>();
        for(Turn t:turns){
            if(t.id!=id)continue;
            float a=t.start;
            for(Turn other:turns){
                if(other.start>=t.end)break;
                if(other.id==id || other.end<=a)continue;
                if(other.start-a>=.38f)clean.add(new Turn(a,other.start,id));
                a=Math.max(a,other.end);
            }
            if(t.end-a>=.38f)clean.add(new Turn(a,t.end,id));
        }
        clean.sort((a,b)->Float.compare(b.end-b.start,a.end-a.start));
        return clean;
    }
    static float[] unit(float[] a){
        if(a==null || a.length==0)return null;
        double sum=0;
        for(float x:a)sum+=x*x;
        if(!Double.isFinite(sum) || sum<1e-10)return null;
        float[] b=a.clone();
        for(int i=0;i<b.length;i++)b[i]/=Math.sqrt(sum);
        return b;
    }
    private static float score(float[] a,float[] b){
        a=unit(a);b=unit(b);
        if(a==null || b==null || a.length!=b.length)return -2;
        float n=0;
        for(int i=0;i<a.length;i++)n+=a[i]*b[i];
        return n;
    }
    static float[] merge(float[] old,float[] sample){
        if(old==null)return unit(sample);
        if(score(old,sample)<.32f)return null;
        float[] out=unit(old), b=unit(sample);
        for(int i=0;i<b.length;i++)out[i]+=b[i];
        return unit(out);
    }
    static int owner(float[] profile,float[][] speakers){
        if(profile==null || speakers.length!=2)return UNKNOWN;
        float a=score(profile,speakers[0]),b=score(profile,speakers[1]);
        if(a < -1.01f || b < -1.01f || Math.max(a,b)<.32f || Math.abs(a-b)<.10f)return UNKNOWN;
        return a>b?0:1;
    }
}
