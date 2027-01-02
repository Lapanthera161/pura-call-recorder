package local.pura;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static local.pura.SpeechRules.*;

// FIX: only the selected audio is opened, read-only. No model downloads or transcript logs.
final class SpeechEngine {
    static final ExecutorService queue=Executors.newSingleThreadExecutor();
    static final int RATE=SpeechWindows.RATE;
    static final class Silent extends IOException {}
    static final class Result {
        final List<Line> lines=new ArrayList<>();
        final List<Turn> turns=new ArrayList<>();
        float[][] speakers;
        float seconds;
    }
    private final File modelDir;
    SpeechEngine(File dir){modelDir=dir;}
    private String model(String name){return new File(modelDir,name).getAbsolutePath();}
    static void active() throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    static SpeechEngine load(Context ctx) throws Exception {
        File dir=new File(ctx.getNoBackupFilesDir(),"speech-2200");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        byte[] block=new byte[128*1024];
        for(String name:new String[]{"tokens.txt","giga.onnx","segment.onnx","voice.onnx"}){
            active();
            File dest=new File(dir,name);
            long expected;
            try(android.content.res.AssetFileDescriptor fd=ctx.getAssets().openFd("speech/"+name)){
                expected=fd.getLength();
            }
            if(expected>0 && dest.length()==expected)continue;
            File tmp=new File(dir,name+".tmp");
            try{
                try(InputStream in=ctx.getAssets().open("speech/"+name);
                    FileOutputStream out=new FileOutputStream(tmp)){
                    int n;
                    while((n=in.read(block))>0){active();out.write(block,0,n);}
                }
                if(tmp.length()!=expected || !tmp.renameTo(dest))throw new IOException();
            }finally{if(tmp.exists())tmp.delete();}
        }
        return new SpeechEngine(dir);
    }
    static float[] read(Context ctx,Uri uri) throws Exception {
        if(uri==null || !"content".equals(uri.getScheme()))throw new IOException();
        try(ParcelFileDescriptor file=ctx.getContentResolver().openFileDescriptor(uri,"r")){
            if(file==null)throw new IOException();
            return decode(file.getFileDescriptor());
        }
    }
    // FIX: voice setup only needs a short preview, even if the recording spans hours.
    private static final class Preview extends Exception {
        final float[] samples;
        Preview(float[] samples){this.samples=samples;}
    }
    static float[] decode(FileDescriptor fd) throws Exception {
        try{decode(fd,(pcm,first)->{throw new Preview(pcm);});}
        catch(Preview done){return done.samples;}
        throw new Silent();
    }
    Result transcribe(FileDescriptor fd,Consumer<String> update)throws Exception {
        SpeechWindows.Join joined=new SpeechWindows.Join();
        Result result=new Result();
        long samples=decode(fd,(pcm,first)->{
            active();
            String range=SpeechPage.clock(first/(float)RATE)+" – "+SpeechPage.clock((first+pcm.length)/(float)RATE);
            Result part=run(pcm,true,stage->update.accept(range+"  ·  "+stage));
            active();
            joined.append(first,part.speakers,part.lines);
        });
        if(joined.lines.isEmpty())throw new Silent();
        result.seconds=samples/(float)RATE;
        result.lines.addAll(joined.lines);result.speakers=joined.speakers;
        return result;
    }
    // FIX: stream PCM into bounded windows. Inference time is not a decoder stall.
    static long decode(FileDescriptor fd,SpeechWindows.Sink sink) throws Exception {
        MediaExtractor e=new MediaExtractor();
        try{
            e.setDataSource(fd);
            int track=-1;
            for(int i=0;i<e.getTrackCount();i++){
                if(e.getTrackFormat(i).getString(MediaFormat.KEY_MIME,"").startsWith("audio/")){
                    track=i;break;
                }
            }
            if(track<0)throw new IOException();
            e.selectTrack(track);
            MediaFormat f=e.getTrackFormat(track);
            long duration=f.getLong(MediaFormat.KEY_DURATION,-1L);
            int hz=f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            if(hz<8000 || hz>48000 || ch<1 || ch>2)throw new IOException();
            MediaCodec codec=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            try{
                codec.configure(f,null,null,0);
                codec.start();
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                long end=SystemClock.elapsedRealtime()+60000;
                boolean eos=false;
                SpeechWindows windows=new SpeechWindows(hz,sink);
                while(true){
                    active();
                    if(SystemClock.elapsedRealtime()>end)throw new IOException();
                    if(!eos){
                        int idx=codec.dequeueInputBuffer(5000);
                        if(idx>=0){
                            ByteBuffer ib=codec.getInputBuffer(idx);
                            ib.clear();
                            int n=e.readSampleData(ib,0);
                            if(n<0){
                                codec.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                eos=true;
                            }else{
                                codec.queueInputBuffer(idx,0,n,e.getSampleTime(),0);
                                e.advance();
                            }
                        }
                    }
                    int idx=codec.dequeueOutputBuffer(info,5000);
                    if(idx>=0){
                        short[] block=null;
                        if(info.size>0){
                            MediaFormat out=codec.getOutputFormat(idx);
                            if(out.getInteger(MediaFormat.KEY_PCM_ENCODING,2)!=AudioFormat.ENCODING_PCM_16BIT ||
                               out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=ch ||
                               out.getInteger(MediaFormat.KEY_SAMPLE_RATE)!=hz || info.size%(2*ch)!=0)throw new IOException();
                            ByteBuffer ob=codec.getOutputBuffer(idx).order(ByteOrder.LITTLE_ENDIAN);
                            ob.position(info.offset);ob.limit(info.offset+info.size);
                            block=new short[info.size/(ch*2)];
                            for(int i=0;i<block.length;i++){
                                int sample=ob.getShort();
                                if(ch==2)sample=(sample+ob.getShort())/2;
                                block[i]=(short)sample;
                            }
                        }
                        codec.releaseOutputBuffer(idx,false);
                        if(block!=null){
                            windows.position(info.presentationTimeUs,duration);
                            for(short sample:block)windows.accept(sample);
                            end=SystemClock.elapsedRealtime()+60000;
                        }
                        if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                    }
                }
                long written=windows.samples();
                if(written<RATE)throw new Silent();
                if(duration>0 && written/(double)RATE+1<duration/1e6)throw new IOException();
                windows.finish();
                return written;
            }finally{codec.release();}
        }finally{e.release();}
    }
    private SpeakerEmbeddingExtractor extractor(){
        return new SpeakerEmbeddingExtractor(null,new SpeakerEmbeddingExtractorConfig(model("voice.onnx"),2,false,"cpu"));
    }
    float[] example(float[] pcm) throws Exception {
        active();
        SpeakerEmbeddingExtractor e=extractor();
        try{return embed(e,pcm,Collections.singletonList(new Turn(0,pcm.length/(float)RATE,0)));}
        finally{e.release();}
    }
    private float[] embed(SpeakerEmbeddingExtractor e,float[] pcm,List<Turn> clean) throws Exception {
        OnlineStream stream=e.createStream();
        try{
            int total=0,loud=0;
            for(Turn t:clean){
                active();
                int from=Math.max(0,(int)(t.start*RATE));
                int end=Math.min(Math.min((int)(RATE*t.end),pcm.length),from+RATE*14-total);
                if(end<=from)break;
                for(int i=from;i<end;i++)if(Math.abs(pcm[i])>.005f)loud++;
                total+=end-from;
                stream.acceptWaveform(Arrays.copyOfRange(pcm,from,end),RATE);
            }
            stream.inputFinished();
            if(total<RATE*1.5 || loud<RATE/8 || !e.isReady(stream))return null;
            return unit(e.compute(stream));
        }finally{stream.release();}
    }
    Result run(float[] pcm,boolean text,Consumer<String> update) throws Exception {
        active();
        Result result=new Result();
        result.seconds=pcm.length/(float)RATE;
        update.accept(UiText.t("Разделяю голоса…"));
        OfflineSpeakerDiarizationConfig c=new OfflineSpeakerDiarizationConfig();
        c.getSegmentation().getPyannote().setModel(model("segment.onnx"));
        c.getSegmentation().setNumThreads(2);
        c.setEmbedding(new SpeakerEmbeddingExtractorConfig(model("voice.onnx"),2,false,"cpu"));
        c.getClustering().setNumClusters(-1);
        c.getClustering().setThreshold(.85f);
        c.setMinDurationOn(.12f);c.setMinDurationOff(.18f);
        OfflineSpeakerDiarization d=new OfflineSpeakerDiarization(null,c);
        Map<Integer,Integer> ids=new HashMap<>();
        try{
            OfflineSpeakerDiarizationSegment[] turns=d.process(pcm);
            Arrays.sort(turns,Comparator.comparingDouble(t->t.getStart()));
            for(OfflineSpeakerDiarizationSegment t:turns){
                float start=Math.max(0,t.getStart()),end=Math.min(result.seconds,t.getEnd());
                if(end>start)result.turns.add(new Turn(start,end,ids.computeIfAbsent(t.getSpeaker(),id->ids.size())));
            }
        }finally{d.release();}
        active();
        result.speakers=new float[ids.size()][];
        // FIX: a third fragment must not disable profile suggestions for a split voice.
        if(ids.size()>0 && ids.size()<=6){
            SpeakerEmbeddingExtractor e=extractor();
            try{
                for(int i=0;i<ids.size();i++)result.speakers[i]=embed(e,pcm,reference(result.turns,i));
            }finally{e.release();}
        }
        if(text){
            active();
            update.accept(UiText.t("Распознаю речь…"));
            OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
            cfg.getFeatConfig().setSampleRate(RATE);
            OfflineModelConfig m=cfg.getModelConfig();
            m.getNemo().setModel(model("giga.onnx"));
            m.setTokens(model("tokens.txt"));m.setNumThreads(2);
            OfflineRecognizer rec=new OfflineRecognizer(null,cfg);
            try{
                for(int start=0;start<pcm.length;){
                    active();
                    int end=cut(pcm,start);
                    OfflineStream stream=rec.createStream();
                    try{
                        stream.acceptWaveform(Arrays.copyOfRange(pcm,start,end),RATE);
                        rec.decode(stream);
                        OfflineRecognizerResult r=rec.getResult(stream);
                        words(result.lines,result.turns,r.getText(),r.getTimestamps(),start/(float)RATE);
                    }finally{stream.release();}
                    start=end;
                    update.accept(UiText.t("Распознаю речь…")+" "+(100L*start/pcm.length)+"%");
                }
            }finally{rec.release();}
            // A silent window may be followed by speech. Only reject an entirely empty call.
        }
        return result;
    }
    // Split long utterances near quiet intervals, keeping absolute timestamps across windows.
    private static int cut(float[] a,int start){
        if(a.length-start<=24*RATE)return a.length;
        int best=start+20*RATE;
        double energy=Double.MAX_VALUE;
        for(int p=start+17*RATE;p<=start+23*RATE;p+=RATE/25){
            double e=0;
            for(int i=p-800;i<p+800;i++)e+=a[i]*a[i];
            if(e<energy){energy=e;best=p;}
        }
        return best;
    }
}
