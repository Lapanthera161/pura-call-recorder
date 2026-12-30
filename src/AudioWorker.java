package local.pura;
import android.content.Context;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

// One Shizuku user service for this app. No arbitrary paths, shell commands or microphone fallback.
public final class AudioWorker extends Binder {
    private final Context context;
    private final int owner;
    private volatile long heartbeat;
    private volatile boolean heartbeatExpired;
    private volatile boolean running, stop;
    private volatile String status="idle",saved="";
    private volatile long since,bytesSaved;
    private volatile long recordedMs,finishedAt;
    private Watch watch;
    private CallGuard.Event disconnected;
    // FIX: no IPC on the capture thread. Keep just one undelivered disconnect until reattachment.
    synchronized void clientGone(){
        if(running&&watch!=null&&!stop){
            CallGuard.Event event=watch.guard.lostClient(SystemClock.elapsedRealtime());
            if(event!=null)disconnected=event;
            stop=true;
        }
    }
    synchronized CallGuard.Event disconnect(){return disconnected;}
    synchronized void delivered(CallGuard.Event event){if(event==disconnected)disconnected=null;}
    // FIX: no telephony Binder calls on the audio thread. Limit even a stuck modem to one thread.
    private final ScheduledThreadPoolExecutor probes=new ScheduledThreadPoolExecutor(1);
    private final class Watch {
        final CallGuard guard=new CallGuard(SystemClock.elapsedRealtime());
        final PhoneBridge.Probe phone=new PhoneBridge.Probe();
        final IBinder client,ui;
        volatile boolean closed;
        final ScheduledFuture<?> job;
        final IBinder.DeathRecipient uiDeath=()->guard.keep(SystemClock.elapsedRealtime(),true,false);
        Watch(IBinder client,IBinder ui)throws RemoteException{
            this.client=client;this.ui=ui;
            ui.linkToDeath(uiDeath,0);
            probes.setRemoveOnCancelPolicy(true);
            job=probes.scheduleWithFixedDelay(()->{
                long at=SystemClock.elapsedRealtime();
                int state=phone.check(context);
                if(!closed)guard.sample(at,state);
            },0,400,TimeUnit.MILLISECONDS);
        }
        boolean keep(long now){
            return guard.keep(now,client.isBinderAlive(),ui.isBinderAlive());
        }
        void close(){
            closed=true;job.cancel(false);
            try{ui.unlinkToDeath(uiDeath,0);}catch(NoSuchElementException ignored){}
        }
    }
    static final String TOKEN="local.pura.v3";
    private final boolean allowQuietStart;
    // FIX: same fixed destination at connection and at capture, including after external removal.
    static File prepareFolder(){
        File folder=new File("/sdcard/Sounds/CallRecord");
        try{
            if(!folder.isDirectory()&&!folder.mkdirs()&&!folder.isDirectory())return null;
            return folder.canWrite()?folder:null;
        }catch(SecurityException denied){return null;}
    }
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
            // FIX: versioned worker and app share a closed result set, never exception messages.
            HuaweiStatus status=PhoneBridge.update(expected,value);
            out.writeNoException();out.writeString(status.result.name());
            out.writeInt(status.before);out.writeInt(status.after);
            return true;
        }
        long now=SystemClock.elapsedRealtime();
        if(!allowQuietStart)heartbeat=now;
        if(what==1 && !running){
            final String n=Logic.number(in.readString());
            if(allowQuietStart){
                IBinder client=in.readStrongBinder(),ui=in.readStrongBinder();
                if(client==null||ui==null||!client.isBinderAlive()||!ui.isBinderAlive())return false;
                watch=new Watch(client,ui);
            }
            stop=false;heartbeatExpired=false;since=0;saved="";status="starting";running=true;
            bytesSaved=recordedMs=finishedAt=0;
            Watch current=watch;
            new Thread(()->capture(n,current),"voice-call").start();
        }
        if(what==2&&running&&!stop&&watch!=null&&in.dataAvail()==4)
            watch.guard.pulse(now,in.readInt()==1);
        if(what==3){
            stop=true;
            if(watch!=null)watch.guard.stop(now);
        }
        boolean active=running;
        out.writeNoException();out.writeString(status);out.writeLong(since);out.writeString(saved);out.writeInt(active?1:0);
        if(allowQuietStart&&!active&&"saved".equals(status)){
            out.writeInt(watch.phone.slot);out.writeLong(bytesSaved);
        }
        // FIX: optional trailer after existing metadata, including a successfully saved fragment.
        if(allowQuietStart&&!active)out.writeInt(heartbeatExpired?1:0);
        if(watch!=null){
            CallGuard.Event event=watch.guard.take();
            out.writeString(event==null?null:event.reason);
            out.writeLong(event==null?0:event.gap);
            out.writeLong(event==null?0:event.at);
            out.writeLong(active?0:recordedMs);
            out.writeLong(active?0:finishedAt);
        }
        return true;
    }
    private void capture(String number,Watch current){
        AudioRecord ar=null;
        Encoder codec=null;
        File tmp=null;
        String phase="folder";
        try{
            File folder=prepareFolder();
            if(folder==null)throw new IOException();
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
                long check=SystemClock.elapsedRealtime();
                if(current!=null){
                    if(!current.keep(check))break;
                }else if(check-heartbeat>=3000){heartbeatExpired=true;break;}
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
            finishedAt=SystemClock.elapsedRealtime();
            if(current!=null)current.close();
            ar.stop();ar.release();ar=null;
            phase="finish";
            if(!input.hasSignal()){phase="silence";throw new IOException();}
            codec.feed(buf,0,true);codec.finish();
            if(tmp.length()<250 || finalFile.exists() || !tmp.renameTo(finalFile))throw new IOException();
            recordedMs=codec.samples*1000/rate;
            saved=finalFile.getName();bytesSaved=finalFile.length();tmp=null;status="saved";
        }catch(Throwable e){status="capture-stalled".equals(phase)?phase:phase+"-"+e.getClass().getSimpleName();}
        finally{
            if(current!=null&&!current.closed)current.close();
            if(ar!=null)try{ar.release();}catch(Exception ignored){}
            if(codec!=null)codec.close();
            if(tmp!=null)tmp.delete();
            synchronized(this){
                if(current!=null&&!current.client.isBinderAlive()&&!stop)clientGone();
                running=false;
            }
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
