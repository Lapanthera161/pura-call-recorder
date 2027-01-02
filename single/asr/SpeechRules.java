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
    // FIX: timed phrases are independent of speaker labels and paragraph boundaries.
    static final class Phrase {
        final float first,last;
        final int words;
        Phrase(float first,float last,int words){this.first=first;this.last=last;this.words=words;}
    }
    static final class Line {
        final List<Phrase> phrases=new ArrayList<>();
        final float time;
        int id;
        float last;
        String text;
        Line(float at,int speaker,String word){time=last=at;id=speaker;text=word;}
    }
    // FIX: group only for display. Keep the original fragment indices for editing, notes and seeking.
    static final class Paragraph {
        final int from,to;
        Paragraph(int from,int to){this.from=from;this.to=to;}
        String text(List<Line> lines){
            Line previous=lines.get(from);
            if(to==from+1)return previous.text;
            StringBuilder words=new StringBuilder(previous.text);
            for(int i=from+1;i<to;i++){
                Line next=lines.get(i);
                boolean pause=next.time-previous.last>=1.2f;
                if(pause && words.length()>0 && ".?!…".indexOf(words.charAt(words.length()-1))<0)words.append('…');
                words.append(' ').append(next.text);
                previous=next;
            }
            return words.toString();
        }
    }
    static List<Paragraph> paragraphs(List<Line> lines){
        List<Paragraph> blocks=new ArrayList<>();
        for(int start=0;start<lines.size();){
            int id=lines.get(start).id,end=start+1;
            if(id>=0)while(end<lines.size() && lines.get(end).id==id)end++;
            blocks.add(new Paragraph(start,end));
            start=end;
        }
        return blocks;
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
            add(lines,time,offset+stamps[m.end()-1],id,m.group());
        }
    }
    // FIX: merge both recognition and diarization boundaries using the last spoken token.
    static void add(List<Line> lines,float time,float last,int id,String text){
        Line prev=join(lines,time,last,id,text);
        int n=prev.phrases.size();
        Phrase p=n==0?null:prev.phrases.get(n-1);
        int words=text.trim().split("\\s+").length;
        if(p!=null && time-p.last<.65f && time-p.first<4.2f){
            prev.phrases.set(n-1,new Phrase(p.first,last,p.words+words));
        }else prev.phrases.add(new Phrase(time,last,words));
    }
    static Line join(List<Line> lines,float time,float last,int id,String text){
        Line prev=lines.isEmpty()?null:lines.get(lines.size()-1);
        if(prev!=null && prev.id==id && (id>=0 || time-prev.last<1.35f)){
            prev.text+=(time-prev.last>=1.2f?"… ":" ")+text;
        }else{
            prev=new Line(time,id,text);
            lines.add(prev);
        }
        prev.last=last;
        return prev;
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
    static float score(float[] a,float[] b){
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
    // FIX: propose a split only for the explicit two-person review. Never silently label a third party.
    static boolean[] suggest(float[] profile,float[][] speakers){
        if(profile==null || speakers.length<2)return null;
        boolean[] mine=new boolean[speakers.length];
        float low=1,high=-1;
        int matches=0;
        for(int i=0;i<speakers.length;i++){
            float s=score(profile,speakers[i]);
            if(s < -1.01f)return null;
            if(s>=.32f){mine[i]=true;matches++;low=Math.min(low,s);}
            else high=Math.max(high,s);
        }
        return matches>0 && matches<mine.length && low-high>=.10f ? mine:null;
    }
    static int owner(float[] profile,float[][] speakers){
        if(profile==null || speakers.length!=2)return UNKNOWN;
        float a=score(profile,speakers[0]),b=score(profile,speakers[1]);
        if(a < -1.01f || b < -1.01f || Math.max(a,b)<.32f || Math.abs(a-b)<.10f)return UNKNOWN;
        return a>b?0:1;
    }
}
