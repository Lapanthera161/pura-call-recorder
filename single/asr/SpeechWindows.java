package local.pura;

import java.util.*;
import static local.pura.SpeechRules.*;

// FIX: only one bounded window and its working copy; never use the call length for allocation.
final class SpeechWindows {
    static final int RATE=16000;
    private static final int CAPACITY=RATE*180;
    interface Sink {void block(float[] pcm,long first) throws Exception;}
    private final float[] buffer=new float[CAPACITY];
    private final int hz;
    private final Sink sink;
    private int used;
    private long frames,written,origin=Long.MIN_VALUE;
    SpeechWindows(int hz,Sink sink){this.hz=hz;this.sink=sink;}
    long samples(){return written;}
    // FIX: short presentation-time gaps (e.g. missing AAC packets) are real pauses.
    // Ignore timestamp jitter. Never turn malformed timestamps into an unbounded allocation.
    void position(long pts,long duration)throws Exception{
        if(origin==Long.MIN_VALUE){origin=pts;return;}
        long delta=Math.subtractExact(pts,origin);
        if(delta<=0)return;
        long ahead=delta-frames*1000000L/hz;
        if(ahead<2000)return;
        if(ahead>5000000L || (duration>0 && delta>duration+1000000L))throw new java.io.IOException();
        long missing=(ahead*hz+500000L)/1000000L;
        for(long i=0;i<missing;i++)accept((short)0);
    }
    void accept(short sample) throws Exception {
        frames++;
        while(written*hz<frames*RATE){
            if(used==buffer.length)emit(quiet());
            buffer[used++]=sample/32768f;
            written++;
        }
    }
    // Leave at least 8 seconds for the last window, even just past the boundary.
    private int quiet(){
        double min=Double.MAX_VALUE;
        int split=0;
        for(int p=used-8*RATE;p>=used-16*RATE;p-=RATE/25){
            double energy=0;
            for(int i=p-800;i<p+800;i++)energy+=buffer[i]*buffer[i];
            if(energy<min){min=energy;split=p;}
        }
        return split;
    }
    void finish() throws Exception {if(used>0)emit(used);}
    private void emit(int n) throws Exception {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        sink.block(Arrays.copyOf(buffer,n),written-used);
        used-=n;
        if(used>0)System.arraycopy(buffer,n,buffer,0,used);
    }

    // Local diarizer IDs restart from zero for every chunk. Match only distinct voices.
    static final class Join {
        final List<Line> lines=new ArrayList<>();
        float[][] speakers=new float[0][];
        private int match(float[] voice){
            int best=UNKNOWN;
            float first=-2,second=-2;
            for(int i=0;i<speakers.length;i++){
                float s=score(voice,speakers[i]);
                if(s>first){second=first;first=s;best=i;}
                else second=Math.max(second,s);
            }
            return first>=.32f && first-second>=.10f?best:UNKNOWN;
        }
        private int[] align(float[][] voices){
            int n=voices.length;
            int[] map=new int[n];
            if(speakers.length==0){
                speakers=voices.clone();
                for(int i=0;i<n;i++)map[i]=i;
                return map;
            }
            Arrays.fill(map,UNKNOWN);
            for(int i=0;i<n;i++)map[i]=match(voices[i]);
            if(n==2 && map[0]>=0 && map[0]==map[1]){
                float diff=score(voices[0],speakers[map[0]])-score(voices[1],speakers[map[0]]);
                if(diff<.10f)map[0]=UNKNOWN;
                if(diff>-.10f)map[1]=UNKNOWN;
                return map;
            }
            if(speakers.length==1 && speakers[0]!=null && n<=2){
                for(int i=0;i<n;i++){
                    if(map[i]<0 && voices[i]!=null && (n==1 || map[1-i]==0)){
                        speakers=new float[][]{speakers[0],voices[i]};
                        map[i]=1;break;
                    }
                }
            }
            if(n==2 && speakers.length==2){
                for(int i=0;i<2;i++)if(map[i]<0 && map[1-i]>=0 && voices[i]!=null){
                    int other=1-map[1-i];
                    if(speakers[other]==null){speakers[other]=voices[i];map[i]=other;}
                }
            }
            return map;
        }
        void append(long first,float[][] voices,List<Line> part){
            if(part.isEmpty())return;
            int[] map=align(voices);
            float offset=first/(float)RATE;
            for(Line line:part){
                int id=line.id<0?line.id:map[line.id];
                // FIX: keep absolute phrase offsets even when the same speaker spans windows.
                Line dst=join(lines,offset+line.time,offset+line.last,id,line.text);
                for(Phrase p:line.phrases)dst.phrases.add(new Phrase(offset+p.first,offset+p.last,p.words));
            }
        }
    }
}
