package local.pura;

import java.io.*;
import java.util.*;
import java.time.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;
import static local.pura.SpeechRules.*;

// FIX: versioned snapshot. No audio, embeddings, contact details or URI in the payload.
final class TranscriptData {
    private static final int LEGACY=2, FORMAT=3;
    final List<Line> lines;
    final int count;
    final float seconds;
    CallNotes notes;
    static final class Mention {
        final int index;
        final CallDates.Slot slot;
        Mention(int index,CallDates.Slot slot){this.index=index;this.slot=slot;}
    }
    List<Mention> dates;
    // FIX: compute suggestions once on the worker, with the original call day.
    void prepare(){
        if(notes==null)notes=new CallNotes(lines);
        if(dates!=null)return;
        dates=new ArrayList<>();
        if(day==Long.MIN_VALUE)return;
        LocalDate base=LocalDate.ofEpochDay(day);
        Set<String> seen=new HashSet<>();
        for(int i=0;i<lines.size();i++){
            for(CallDates.Slot slot:CallDates.find(lines.get(i).text,base)){
                if(seen.add(slot.date+"/"+slot.time+"/"+slot.phrase))dates.add(new Mention(i,slot));
            }
        }
    }
    int me=UNKNOWN;
    boolean manual;
    long day=Long.MIN_VALUE;
    String profileTag="";
    TranscriptData(List<Line> lines,int count,float seconds){
        this.lines=lines;this.count=count;this.seconds=seconds;
    }
    // FIX: change labels only after confirmation, keeping quote indices and the original snapshot intact.
    TranscriptData pair(boolean[] mine){
        if(count<3 || mine.length!=count)return null;
        int selected=0;
        for(boolean checked:mine)if(checked)selected++;
        if(selected==0 || selected==count)return null;
        TranscriptData next=copy(2);
        for(Line line:next.lines)if(line.id>=0)line.id=mine[line.id]?0:1;
        next.manual=true;next.me=0;next.profileTag="";
        return next;
    }
    TranscriptData snapshot(){return copy(count);}
    private TranscriptData copy(int newCount){
        List<Line> copy=new ArrayList<>(lines.size());
        for(Line l:lines){
            Line next=new Line(l.time,l.id,l.text);
            next.last=l.last;next.phrases.addAll(l.phrases);
            copy.add(next);
        }
        TranscriptData saved=new TranscriptData(copy,newCount,seconds);
        saved.manual=manual;saved.me=me;saved.profileTag=profileTag;saved.day=day;saved.dates=dates;
        return saved;
    }
    private void quotes(DataOutputStream out,List<Line> group)throws IOException{
        out.writeInt(group.size());
        int index=0;
        for(Line line:group){
            while(index<lines.size() && lines.get(index)!=line)index++;
            if(index==lines.size())throw new IOException();
            out.writeInt(index++);
        }
    }
    private List<Line> quotes(DataInputStream in,int following)throws IOException{
        List<Line> result=new ArrayList<>();
        int n=in.readInt(),previous=-1;
        if(n<0 || n>lines.size())throw new IOException();
        for(int i=0;i<n;i++){
            int index=in.readInt();
            if(index<=previous || index>=lines.size()-following)throw new IOException();
            result.add(lines.get(index));previous=index;
        }
        return result;
    }
    private static void string(DataOutputStream out,String text)throws IOException{
        byte[] bytes=text.getBytes(UTF_8);
        out.writeInt(bytes.length);out.write(bytes);
    }
    private static String string(DataInputStream in)throws IOException{
        int size=in.readInt();
        if(size<0 || size>in.available())throw new IOException();
        byte[] bytes=new byte[size];in.readFully(bytes);return new String(bytes,UTF_8);
    }
    byte[] seal(String id,SecretKey key)throws Exception{
        prepare();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(data);
        // FIX: only new recognitions carry timing data. Existing snapshots remain readable as v2.
        boolean timed=lines.stream().anyMatch(l->!l.phrases.isEmpty());
        out.writeInt(timed?FORMAT:LEGACY);out.writeFloat(seconds);out.writeInt(count);
        out.writeBoolean(manual);out.writeInt(me);out.writeLong(day);string(out,profileTag);
        out.writeInt(lines.size());
        for(Line l:lines){
            out.writeFloat(l.time);out.writeFloat(l.last);out.writeInt(l.id);string(out,l.text);
            if(timed){
                out.writeInt(l.phrases.size());
                for(Phrase p:l.phrases){out.writeFloat(p.first);out.writeFloat(p.last);out.writeInt(p.words);}
            }
        }
        quotes(out,notes.main);quotes(out,notes.agreed);
        out.writeInt(dates.size());
        for(Mention mention:dates){
            CallDates.Slot slot=mention.slot;
            out.writeInt(mention.index);
            out.writeLong(slot.date==null?Long.MIN_VALUE:slot.date.toEpochDay());
            out.writeInt(slot.time==null?-1:slot.time.toSecondOfDay());
            string(out,slot.phrase);
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        cipher.updateAAD(id.getBytes(UTF_8));
        byte[] iv=cipher.getIV();
        if(iv.length!=12)throw new IOException();
        byte[] sealed=cipher.doFinal(data.toByteArray());
        byte[] file=Arrays.copyOf(iv,iv.length+sealed.length);
        System.arraycopy(sealed,0,file,iv.length,sealed.length);
        return file;
    }
    static TranscriptData open(byte[] file,String id,SecretKey key)throws Exception{
        if(file.length<28 || key==null)throw new IOException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,file,0,12));
        cipher.updateAAD(id.getBytes(UTF_8));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(cipher.doFinal(file,12,file.length-12)));
        int version=in.readInt();
        if(version!=FORMAT && version!=LEGACY)throw new IOException();
        float seconds=in.readFloat();
        int count=in.readInt();
        if(!Float.isFinite(seconds)||seconds<=0||count<0||count>in.available())throw new IOException();
        TranscriptData result=new TranscriptData(new ArrayList<>(),count,seconds);
        result.manual=in.readBoolean();result.me=in.readInt();result.day=in.readLong();result.profileTag=string(in);
        if(result.me<UNKNOWN || result.me>=count)throw new IOException();
        int size=in.readInt();
        if(size<=0 || size>in.available()/16)throw new IOException();
        for(int i=0;i<size;i++){
            float time=in.readFloat(),last=in.readFloat();
            int speaker=in.readInt();
            if(!Float.isFinite(time)||!Float.isFinite(last)||speaker<BOTH||speaker>=count)throw new IOException();
            Line line=new Line(time,speaker,string(in));line.last=last;
            if(version==FORMAT){
                int n=in.readInt(),remaining=line.text.length();
                if(n<0 || n>in.available()/12 || n>remaining)throw new IOException();
                for(int j=0;j<n;j++){
                    float a=in.readFloat(),b=in.readFloat();int words=in.readInt();
                    if(!Float.isFinite(a)||!Float.isFinite(b)||words<1||words>remaining)throw new IOException();
                    line.phrases.add(new Phrase(a,b,words));remaining-=words;
                }
            }
            result.lines.add(line);
        }
        result.notes=new CallNotes(result.quotes(in,0),result.quotes(in,1));
        int n=in.readInt();
        if(n<0 || n>in.available()/20)throw new IOException();
        result.dates=new ArrayList<>();
        for(int i=0;i<n;i++){
            int index=in.readInt();
            long date=in.readLong();
            int time=in.readInt();
            if(index<0 || index>=size || time< -1 || time>=86400)throw new IOException();
            result.dates.add(new Mention(index,new CallDates.Slot(date==Long.MIN_VALUE?null:LocalDate.ofEpochDay(date),
                time<0?null:LocalTime.ofSecondOfDay(time),string(in))));
        }
        if(in.available()!=0)throw new IOException();
        return result;
    }
}
