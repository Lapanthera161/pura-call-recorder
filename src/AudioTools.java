package local.pura;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.*;
import java.text.SimpleDateFormat;
import java.util.*;

// FIX: only the selected SAF recording is decoded. No microphone, temporary PCM or network.
final class AudioTools {
    private static MediaFormat audio(MediaExtractor e)throws IOException{
        for(int i=0;i<e.getTrackCount();i++){
            MediaFormat f=e.getTrackFormat(i);
            String mime=f.getString(MediaFormat.KEY_MIME);
            if(mime!=null&&mime.startsWith("audio/")){e.selectTrack(i);return f;}
        }
        throw new IOException();
    }
    static int[] peaks(Context c,Uri file,int length)throws Exception{
        if(length<=0||length>12*3600000)throw new IOException();
        int[] values=new int[length/ClipPolicy.STEP+1];
        MediaExtractor e=new MediaExtractor();
        MediaCodec decoder=null;
        try{
            e.setDataSource(c,file,null);
            MediaFormat f=audio(e);
            decoder=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            decoder.configure(f,null,null,0);
            decoder.start();
            MediaCodec.BufferInfo b=new MediaCodec.BufferInfo();
            int rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean inputDone=false,floats=false;
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(!Thread.currentThread().isInterrupted()){
                if(SystemClock.elapsedRealtime()>deadline)throw new IOException();
                if(!inputDone){
                    int idx=decoder.dequeueInputBuffer(3000);
                    if(idx>=0){
                        ByteBuffer in=decoder.getInputBuffer(idx);in.clear();
                        int n=e.readSampleData(in,0);
                        if(n<0){decoder.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else{decoder.queueInputBuffer(idx,0,n,Math.max(0,e.getSampleTime()),0);e.advance();}
                    }
                }
                int idx=decoder.dequeueOutputBuffer(b,3000);
                if(idx==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat fmt=decoder.getOutputFormat();
                    rate=fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels=fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    floats=fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)&&fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)==AudioFormat.ENCODING_PCM_FLOAT;
                }
                if(idx<0)continue;
                deadline=SystemClock.elapsedRealtime()+5000;
                if(b.size>0){
                    ByteBuffer pcm=decoder.getOutputBuffer(idx).order(ByteOrder.nativeOrder());
                    pcm.position(b.offset);pcm.limit(b.offset+b.size);
                    int frame=0,bytes=(floats?4:2)*channels;
                    if(rate<1||channels<1||channels>16)throw new IOException();
                    while(pcm.remaining()>=bytes){
                        int slot=(int)((Math.max(0,b.presentationTimeUs)+frame++*1000000L/rate)/(ClipPolicy.STEP*1000));
                        int p=0;
                        for(int ch=0;ch<channels;ch++){
                            int v=floats?(int)(32767*pcm.getFloat()):pcm.getShort();
                            p=Math.max(p,Math.abs(v));
                        }
                        if(slot>=0&&slot<values.length)values[slot]=Math.max(values[slot],p);
                    }
                }
                decoder.releaseOutputBuffer(idx,false);
                if((b.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return values;
            }
            throw new InterruptedIOException();
        }finally{if(decoder!=null)decoder.release();e.release();}
    }

    // FIX: make a fresh, pending MediaStore item. Never overwrite or retitle the call original.
    static Uri copy(Context c,Uri original,String hash,int start,int end,int duration,boolean tone)throws Exception{
        if(hash==null||duration<=0||(!tone&&!ClipPolicy.trim(start,end,duration)))throw new IOException();
        if(tone){start=0;end=duration;}
        long size=Long.parseLong(hash.substring(0,hash.indexOf(':')));
        ContentResolver resolver=c.getContentResolver();
        String path=tone?Environment.DIRECTORY_RINGTONES:Environment.DIRECTORY_MUSIC+"/Pura";
        String name="Pura_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+".m4a";
        ContentValues meta=new ContentValues();
        meta.put(MediaStore.Audio.Media.DISPLAY_NAME,name);
        meta.put(MediaStore.Audio.Media.RELATIVE_PATH,path+"/");
        meta.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mp4");
        meta.put(MediaStore.Audio.Media.IS_PENDING,1);
        if(tone)meta.put(MediaStore.Audio.Media.IS_RINGTONE,1);
        Uri copy=null;
        boolean done=false;
        try(ParcelFileDescriptor input=resolver.openFileDescriptor(original,"r")){
            if(input==null||input.getStatSize()!=size)throw new IOException();
            try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(input.getFileDescriptor()))){
                if(!hash.equals(Catalog.digest(in,size)))throw new IOException();
            }
            android.system.Os.lseek(input.getFileDescriptor(),0,android.system.OsConstants.SEEK_SET);
            MediaExtractor e=new MediaExtractor();
            try{
                e.setDataSource(input.getFileDescriptor());
                MediaFormat f=audio(e);
                if(!MediaFormat.MIMETYPE_AUDIO_AAC.equals(f.getString(MediaFormat.KEY_MIME)))throw new IOException();
                copy=resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),meta);
                if(copy==null)throw new IOException();
                try(ParcelFileDescriptor output=resolver.openFileDescriptor(copy,"rw")){
                    MediaMuxer mux=new MediaMuxer(output.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    try{
                        int track=mux.addTrack(f);mux.start();
                        e.seekTo(start*1000L,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                        ByteBuffer data=ByteBuffer.allocateDirect(256*1024);
                        MediaCodec.BufferInfo b=new MediaCodec.BufferInfo();
                        long first=-1;
                        while(e.getSampleTime()>=0&&e.getSampleTime()<end*1000L){
                            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                            long at=e.getSampleTime();
                            if(at>=start*1000L){
                                if(first<0)first=at;
                                data.clear();
                                int n=e.readSampleData(data,0);if(n<=0)throw new IOException();
                                b.set(0,n,at-first,MediaCodec.BUFFER_FLAG_KEY_FRAME);
                                mux.writeSampleData(track,data,b);
                            }
                            if(!e.advance())break;
                        }
                        if(first<0)throw new IOException();
                        mux.stop();
                    }finally{mux.release();}
                }
            }finally{e.release();}
            meta.clear();meta.put(MediaStore.Audio.Media.IS_PENDING,0);
            if(resolver.update(copy,meta,null,null)!=1)throw new IOException();
            done=true;return copy;
        }finally{
            if(copy!=null&&!done)try{resolver.delete(copy,null,null);}catch(RuntimeException ignored){}
        }
    }
}
