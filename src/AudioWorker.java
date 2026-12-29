package local.pura;
import android.content.Context;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

// One Shizuku user service for this app. No arbitrary paths, shell commands or microphone fallback.
public final class AudioWorker extends Binder {
    private final Context context;
    private final int owner;
    private volatile long heartbeat;
    private volatile boolean heartbeatExpired;
    private volatile boolean running, stop;
    private volatile String status="idle",saved="";
    private volatile long since,bytesSaved;
    // FIX: publish per-recording metadata only with the completed file.
    private volatile java.util.concurrent.FutureTask<Integer> sim;
    static final String TOKEN="local.pura.v3";
    private final boolean allowQuietStart;
    public AudioWorker(Context c) throws Exception {this(c,false);}
    AudioWorker(Context c,boolean allowQuietStart) throws Exception {
        this.allowQuietStart=allowQuietStart;
        final String shell="com.android.shell";
        final int actual=android.os.Process.myUid();
        if(actual!=2000||c.getPackageManager().getApplicationInfo(shell,0).uid!=actual)
            throw new SecurityException("Shizuku ADB required");
        // FIX: attribute audio to the verified Shizuku user-service UID, without inherited context.
        context=new android.content.ContextWrapper(c.createPackageContext(shell,0)){
            @Override public android.content.AttributionSource getAttributionSource(){
                return new android.content.AttributionSource.Builder(actual).setPackageName(shell).build();
            }
            @Override public String getOpPackageName(){return shell;}
            @Override public String getPackageName(){return shell;}
            @Override public Context getApplicationContext(){return this;}
            @Override public int getDeviceId(){return 0;}
        };
        owner=c.getPackageManager().getApplicationInfo("com.huawei.phone.recorder",0).uid;
    }
    @Override protected synchronized boolean onTransact(int what,Parcel in,Parcel out,int flags) throws RemoteException {
        int caller=Binder.getCallingUid();
        if(what==16777115 && (caller==2000||caller==owner)){
            stop=true;new Thread(()->{SystemClock.sleep(1400);System.exit(0);}).start();return true;
        }
        if(caller!=owner || out==null || what<1 || what>4)return false;
        in.enforceInterface(TOKEN);
        // FIX: the standalone client can request only the Huawei recording summary bit.
        if(what==4){
            if(!allowQuietStart||running||in.dataAvail()!=8)return false;
            int expected=in.readInt(),value=in.readInt();
            if(expected< -1||expected>1||!PhonePolicy.bit(value))return false;
            out.writeNoException();out.writeInt(PhoneBridge.update(context,expected,value));
            return true;
        }
        heartbeat=SystemClock.elapsedRealtime();
        if(what==1 && !running){
            final String n=Logic.number(in.readString());
            stop=false;heartbeatExpired=false;since=0;saved="";status="starting";running=true;
            bytesSaved=0;sim=null;
            new Thread(()->capture(n),"voice-call").start();
            if(allowQuietStart){
                // Do not block the first audio buffer or the timer on telephony.
                sim=new java.util.concurrent.FutureTask<>(()->PhoneBridge.activeLine(context));
                new Thread(sim,"pura-line").start();
            }
        }
        if(what==3)stop=true;
        boolean active=running;
        out.writeNoException();out.writeString(status);out.writeLong(since);out.writeString(saved);out.writeInt(active?1:0);
        if(allowQuietStart&&!active&&"saved".equals(status)){
            int slot=0;
            try{if(sim!=null&&sim.isDone())slot=sim.get();}catch(Exception ignored){}
            out.writeInt(slot);out.writeLong(bytesSaved);
        }
        // FIX: optional trailer after existing metadata, including a successfully saved fragment.
        if(allowQuietStart&&!active)out.writeInt(heartbeatExpired?1:0);
        return true;
    }
    private void capture(String number){
        AudioRecord ar=null;
        Encoder codec=null;
        File tmp=null;
        String phase="folder";
        try{
            File folder=new File("/sdcard/Sounds/CallRecord");
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException();
            String stamp=new SimpleDateFormat("yyyyMMddHHmmss",Locale.ROOT).format(new Date());
            File finalFile=new File(folder,number+"_"+stamp+".m4a");
            if(finalFile.exists())throw new IOException();
            tmp=File.createTempFile(".pura-", ".part",folder);
            phase="audio-init";
            final int rate=16000;
            AudioFormat fmt=new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build();
            ar=new AudioRecord.Builder().setContext(context).setAudioSource(MediaRecorder.AudioSource.VOICE_CALL)
                    .setAudioFormat(fmt).setBufferSizeInBytes(Math.max(8192,8*AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT))).build();
            phase="encoder";
            codec=new Encoder();codec.open(tmp,rate);
            phase="audio-start";
            ar.startRecording();
            if(ar.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException();
            long first=SystemClock.elapsedRealtime(),last=first;
            byte[] buf=new byte[2048];
            CaptureStart input=new CaptureStart(allowQuietStart);
            phase="capture";
            while(!stop){
                if(SystemClock.elapsedRealtime()-heartbeat>=3000){heartbeatExpired=true;break;}
                int n=ar.read(buf,0,buf.length,AudioRecord.READ_NON_BLOCKING);
                long now=SystemClock.elapsedRealtime();
                if(n<0)throw new IOException();
                if(now-last>2500){phase="capture-stalled";throw new IOException();}
                if(n==0){SystemClock.sleep(14);continue;}
                last=now;
                input.accept(buf,n);
                if(input.expired(now-first)){phase="silence";throw new IOException();}
                codec.feed(buf,n,false);
                if(input.timer() && since==0){since=first;status="active";}
            }
            ar.stop();ar.release();ar=null;
            phase="finish";
            if(!input.hasSignal()){phase="silence";throw new IOException();}
            codec.feed(buf,0,true);codec.finish();
            if(tmp.length()<250 || finalFile.exists() || !tmp.renameTo(finalFile))throw new IOException();
            saved=finalFile.getName();bytesSaved=finalFile.length();tmp=null;status="saved";
        }catch(Throwable e){status="capture-stalled".equals(phase)?phase:phase+"-"+e.getClass().getSimpleName();}
        finally{
            if(ar!=null)try{ar.release();}catch(Exception ignored){}
            if(codec!=null)codec.close();
            if(tmp!=null)tmp.delete();
            running=false;
        }
    }
    static final class Encoder {
        MediaCodec enc;MediaMuxer mux; int track=-1,rate;
        long samples; boolean finished;
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        void open(File f,int hz)throws IOException{
            rate=hz;
            MediaFormat fmt=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC,hz,1);
            fmt.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE,48000);
            fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,4096);
            enc=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            enc.configure(fmt,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);enc.start();
            mux=new MediaMuxer(f.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }
        void feed(byte[] bytes,int n,boolean eos)throws IOException{
            long deadline=SystemClock.elapsedRealtime()+1500;
            int k;
            while((k=enc.dequeueInputBuffer(15000))<0){
                drain(0); if(SystemClock.elapsedRealtime()>deadline)throw new IOException();
            }
            ByteBuffer input=enc.getInputBuffer(k);input.clear();input.put(bytes,0,n);
            enc.queueInputBuffer(k,0,n,samples*1000000L/rate,eos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
            samples+=n/2;
            do{drain(eos?12000:0);if(SystemClock.elapsedRealtime()>deadline)throw new IOException();}
            while(eos&&!finished);
        }
        void drain(int wait){
            for(;;){
                int k=enc.dequeueOutputBuffer(info,wait);
                if(k==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=mux.addTrack(enc.getOutputFormat());mux.start();}
                else if(k<0)return;
                else{
                    if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0)
                        mux.writeSampleData(track,enc.getOutputBuffer(k),info);
                    enc.releaseOutputBuffer(k,false);
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0){finished=true;return;}
                }
            }
        }
        void finish(){mux.stop();mux.release();mux=null;}
        void close(){
            if(enc!=null)try{enc.release();}catch(Throwable ignored){}
            if(mux!=null)try{mux.release();}catch(Throwable ignored){}
        }
    }
}
