package local.pura;

import java.util.*;
import java.util.regex.*;
import static local.pura.SpeechRules.*;

// FIX: presentation offsets point into punctuated paragraphs. Only recorded times drive playback.
final class SpeechTimeline {
    static final class Row {
        final String text;
        final int speaker,first,limit;
        Row(String text,int speaker,int first,int limit){
            this.text=text;this.speaker=speaker;this.first=first;this.limit=limit;
        }
    }
    static final class Cue {
        final int row,ms,until,start,end;
        Cue(int row,float first,float last,int start,int end){
            this.row=row;this.start=start;this.end=end;
            ms=Math.max(0,Math.round(first*1000));
            until=Math.max(ms+450,Math.round(last*1000)+280);
        }
    }
    final List<Cue> cues=new ArrayList<>();
    final List<Row> rows=new ArrayList<>();
    private final int duration;
    private static final Pattern WORD=Pattern.compile("\\S+");
    SpeechTimeline(TranscriptData data){
        duration=Math.round(data.seconds*1000);
        for(Paragraph block:paragraphs(data.lines)){
            int first=cues.size();
            Line initial=data.lines.get(block.from);
            String display=Punctuation.format(block.text(data.lines));
            Matcher tokens=WORD.matcher(display);
            boolean valid=true;
            for(int i=block.from;i<block.to && valid;i++){
                Line line=data.lines.get(i);
                if(line.phrases.isEmpty()){
                    valid=take(tokens,line.time,line.last,line.text.trim().split("\\s+").length);
                }else{
                    for(Phrase p:line.phrases){
                        if(!take(tokens,p.first,p.last,p.words)){valid=false;break;}
                    }
                }
            }
            // Unusual punctuation or missing token alignment must not shift later paragraphs.
            if(!valid || tokens.find() || first==cues.size()){
                cues.subList(first,cues.size()).clear();
                cues.add(new Cue(rows.size(),initial.time,data.lines.get(block.to-1).last,0,display.length()));
            }
            rows.add(new Row(display,initial.id,first,cues.size()));
        }
    }
    private boolean take(Matcher tokens,float a,float b,int n){
        if(!tokens.find())return false;
        int offset=tokens.start();
        for(int i=1;i<n;i++)if(!tokens.find())return false;
        if(!cues.isEmpty() && Math.round(a*1000)<cues.get(cues.size()-1).ms)return false;
        cues.add(new Cue(rows.size(),a,b,offset,tokens.end()));
        return true;
    }
    int at(int ms){
        if(ms<0 || ms>=duration)return -1;
        int i=nearest(ms);
        return i>=0 && cues.get(i).ms<=ms && ms<cues.get(i).until?i:-1;
    }
    int nearest(int ms){
        int l=0,r=cues.size();
        while(l<r){
            int m=(l+r)>>>1;
            if(cues.get(m).ms<=ms)l=m+1;else r=m;
        }
        return cues.isEmpty()?-1:Math.max(0,l-1);
    }
}
