package local.pura;

import java.util.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.*;
import static local.pura.SpeechRules.*;

// TEST: exercise the production window, speaker, note and encrypted snapshot paths without a phone.
public final class TranscriptTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static final float[] A={1,0},B={0,1};
    static void stream(int rate,int frames)throws Exception{
        long[] cursor={0};
        int[] parts={0};
        SpeechWindows w=new SpeechWindows(rate,(pcm,start)->{
            ok(start==cursor[0] && pcm.length<=180*16000 && pcm.length>0);
            for(float sample:pcm){
                long input=cursor[0]++*rate/16000;
                ok(sample==(short)(input%32767)/32768f);
            }
            parts[0]++;
        });
        for(int i=0;i<frames;i++)w.accept((short)(i%32767));
        w.finish();
        ok(cursor[0]==(frames*16000L+rate-1)/rate && cursor[0]==w.samples());
        ok(parts[0]>=2);
    }
    static void refuse(byte[] data,String id,SecretKey key)throws Exception{
        try{TranscriptData.open(data,id,key);throw new AssertionError("invalid result loaded");}
        catch(java.security.GeneralSecurityException|java.io.IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        // TEST: entire calls over the old limit, a non-integer rate, clipped tail and cancellation.
        stream(8000,181*8000+1);
        stream(44100,611*44100+19);
        stream(8000,3600*8000+1);
        // TEST: AAC packets can leave 64 ms holes. Do not lose a second or shift later seeks.
        long[] samples={0};
        SpeechWindows holes=new SpeechWindows(16000,(pcm,start)->{
            for(int i=0;i<pcm.length;i++)ok(pcm[i]==(i%2048<1024?0.5f:0f));
            samples[0]+=pcm.length;
        });
        for(int i=0;i<18;i++){
            holes.position(500000L+i*128000L,2240000L);
            for(int j=0;j<1024;j++)holes.accept((short)16384);
        }
        holes.finish();
        ok(samples[0]==35L*1024);
        try{holes.position(Long.MAX_VALUE,-1);throw new AssertionError();}
        catch(java.io.IOException expected){}
        SpeechWindows stop=new SpeechWindows(16000,(a,p)->{throw new AssertionError("cancelled");});
        stop.accept((short)1);
        Thread.currentThread().interrupt();
        try{stop.finish();throw new AssertionError();}catch(InterruptedException expected){Thread.interrupted();}
        // TEST: absolute positions even beyond 32-bit sample offsets. Silent windows are harmless.
        SpeechWindows.Join join=new SpeechWindows.Join();
        join.append(0,new float[][]{A,B},Arrays.asList(new Line(1,1,"привет"),new Line(165,0,"начало")));
        join.append(167L*16000,new float[][]{B,A},Arrays.asList(new Line(1,1,"конец"),new Line(4,0,"ответ")));
        join.append(340L*16000,new float[0][],Collections.emptyList());
        join.append(512L*16000,new float[][]{A},Arrays.asList(new Line(2,0,"давай привезу документы завтра в десять утра")));
        join.append(515L*16000,new float[][]{B},Arrays.asList(new Line(1,0,"да договорились")));
        ok(join.lines.size()==5 && join.lines.get(1).text.equals("начало… конец"));
        ok(join.lines.get(1).time==165 && join.lines.get(1).last==168 && join.lines.get(2).id==1);
        ok(join.lines.get(3).id==0 && join.lines.get(4).id==1 && join.lines.get(4).time==516);
        ok(owner(B,join.speakers)==1);
        SpeechWindows.Join mono=new SpeechWindows.Join();
        mono.append(0,new float[][]{A},Arrays.asList(new Line(1,0,"один")));
        mono.append(3000000000L,new float[][]{B},Arrays.asList(new Line(0,0,"два")));
        ok(mono.lines.get(1).time==187500 && mono.lines.get(1).id==1);
        mono.append(3000016000L,new float[][]{null},Arrays.asList(new Line(0,0,"неясно")));
        ok(mono.lines.get(2).id==UNKNOWN);
        System.out.println("PASS: 181 s, 611 s and 1 h continuous PCM, AAC gaps, tail, cancellation, swapped voices, silence, long seeks");
        // TEST: encrypted cold reopen, note references, explicit speaker correction and a long UTF-8 turn.
        TranscriptData data=new TranscriptData(join.lines,2,520);
        data.day=java.time.LocalDate.of(2026,12,31).toEpochDay();
        data.manual=true;data.me=1;data.lines.get(0).id=BOTH;
        SecretKey key=KeyGenerator.getInstance("AES").generateKey();
        // TEST: repair a cached over-split call without changing its text or timing.
        TranscriptData split=new TranscriptData(Arrays.asList(new Line(1,0,"я"),new Line(4,1,"да"),
            new Line(6,2,"продолжу"),new Line(9,BOTH,"вместе"),new Line(10,UNKNOWN,"шум")),3,12);
        split.lines.get(2).last=7;split.day=data.day;
        ok(split.pair(new boolean[]{false,false,false})==null && split.pair(new boolean[]{true,true,true})==null);
        ok(split.pair(new boolean[]{true,false})==null);
        TranscriptData pair=split.pair(new boolean[]{true,false,true});
        ok(pair.count==2 && pair.manual && pair.me==0 && pair.day==split.day);
        ok(split.lines.get(2).id==2 && split.me==UNKNOWN && split.count==3);
        TranscriptData fixed=TranscriptData.open(pair.seal("pair",key),"pair",key);
        ok(fixed.lines.get(0).id==0 && fixed.lines.get(1).id==1 && fixed.lines.get(2).id==0);
        ok(fixed.lines.get(3).id==BOTH && fixed.lines.get(4).id==UNKNOWN && fixed.manual && fixed.me==0);
        ok(fixed.lines.get(2).last==7 && fixed.lines.get(2).time==6 && fixed.lines.get(2).text.equals("продолжу"));
        byte[] sealed=data.seal("file-a",key);
        ok(!Arrays.equals(sealed,data.seal("file-a",key)));
        ok(!new String(sealed,StandardCharsets.UTF_8).contains("документы"));
        TranscriptData reopened=TranscriptData.open(sealed,"file-a",key);
        ok(reopened.lines.get(0).id==BOTH && reopened.manual && reopened.me==1 && reopened.count==2);
        ok(reopened.seconds==520 && reopened.lines.get(1).last==168 && reopened.lines.get(4).time==516);
        ok(reopened.notes.main.contains(reopened.lines.get(3)) && reopened.notes.agreed.get(0)==reopened.lines.get(3));
        // TEST: a relative date is anchored to the call, including after a year boundary.
        ok(reopened.dates.size()==1 && reopened.dates.get(0).index==3);
        ok(reopened.dates.get(0).slot.date.equals(java.time.LocalDate.of(2027,1,1)));
        ok(reopened.dates.get(0).slot.phrase.equals("в десять утра"));
        ok(reopened.dates.get(0).slot.time.getHour()==10);
        reopened.lines.get(4).id=0;
        TranscriptData edited=reopened.snapshot();
        reopened.lines.get(4).id=1;
        TranscriptData after=TranscriptData.open(edited.seal("file-a",key),"file-a",key);
        ok(edited.notes.link(edited.lines,reopened.lines).main.contains(reopened.lines.get(3)));
        ok(after.dates.size()==1 && after.dates.get(0).index==3);
        ok(after.notes.agreed.isEmpty() && after.lines.get(4).id==0);
        refuse(sealed,"file-b",key);
        refuse(sealed,"file-a",KeyGenerator.getInstance("AES").generateKey());
        refuse(Arrays.copyOf(sealed,10),"file-a",key);
        sealed[sealed.length-1]^=1;refuse(sealed,"file-a",key);
        String longText="раз ".repeat(12000);
        TranscriptData many=new TranscriptData(Arrays.asList(new Line(0,0,longText)),1,6000);
        ok(TranscriptData.open(many.seal("c",key),"c",key).lines.get(0).text.equals(longText));
        System.out.println("PASS: encrypted text, notes, saved dates, manual labels, corrections, large turn, tamper, wrong file/key");
    }
}
