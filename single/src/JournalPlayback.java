package local.pura;

import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

// FIX: only a short read-only check after opening the Huawei call list. No polling in idle.
final class JournalPlayback {
    static final String PKG="com.huawei.soundrecorder";
    static final String CONTACTS="com.huawei.contacts";
    private static final String TOKEN="local.pura.journal.v1";
    private static volatile IBinder probe;
    private static volatile IBinder owner;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("single",0);}
    static boolean opted(Context c){return prefs(c).getBoolean("journal_play",false);}
    static boolean list(Context c){return prefs(c).getBoolean("journal_list",false);}
    static void enableList(Context c,boolean value){prefs(c).edit().putBoolean("journal_list",value).apply();}
    static void enable(Context c,boolean value){prefs(c).edit().putBoolean("journal_play",value).apply();}
    static void attach(IBinder engine,IBinder binder){probe=binder;owner=engine;}
    // FIX: separate read-only query on the bound service, no arguments or telephone numbers.
    static long[] conferenceWindows(){
        App a=App.self;
        IBinder service=probe;
        if(a==null||!a.enabled()||a.engine==null||a.engine!=owner||service==null)return new long[0];
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(TOKEN);
            if(!service.transact(3,in,out,0))return new long[0];
            out.readException();
            int n=out.readInt();
            if(n<=0||n>64||(n&1)!=0||out.dataAvail()!=n*8||probe!=service||!a.enabled())return new long[0];
            long[] times=new long[n];
            for(int i=0;i<n;i++)times[i]=out.readLong();
            return times;
        }catch(Exception e){return new long[0];}
        finally{in.recycle();out.recycle();}
    }
    static boolean available(App app){
        return (opted(app)||list(app))&&app.enabled()&&app.engine!=null&&app.engine==owner&&probe!=null
            &&probe.isBinderAlive()&&!app.busy&&!app.attached&&!app.call();
    }
    static Uri folder(Context c){
        Uri tree=DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,Tracks.DIR);
        for(UriPermission p:c.getContentResolver().getPersistedUriPermissions())
            if(p.isReadPermission()&&tree.equals(p.getUri()))return tree;
        return null;
    }
    static final class Choice {
        final String file,hash;
        final int offset;
        final long sampled;
        Choice(String file,String hash,int offset,long sampled){
            this.file=file;this.hash=hash;this.offset=offset;this.sampled=sampled;
        }
    }
    static volatile String status="waiting";
    static Choice read(App a,boolean menu)throws Exception {
        if(!available(a))return null;
        Uri tree=folder(a);
        if(tree==null){status="folder";return null;}
        IBinder service=probe;
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(TOKEN);
            if(!service.transact(menu?2:1,in,out,0))return null;
            out.readException();
            int state=out.readInt();
            status=state==1?"origin":state==2?"session":state==3?"file":state==4?"changed":state==5?"checking":state==7?"streams":"unavailable";
            if(service!=probe||!available(a))return null;
            if(menu){
                status=state==6?"menu":"not-menu";
                return state==6&&list(a)?new Choice(null,null,0,SystemClock.elapsedRealtime()):null;
            }
            if(state!=5||!opted(a))return null;
            String name=out.readString();
            int offset=out.readInt();
            long sampled=out.readLong();
            if(Tracks.parse(name)==null||offset<0||SystemClock.elapsedRealtime()-sampled>1400)return null;
            Uri file=CatalogStore.uri(tree,name);
            status="access";
            try(ParcelFileDescriptor fd=a.getContentResolver().openFileDescriptor(file,"r")){
                if(fd==null||fd.getStatSize()<=0)return null;
                String hash=CatalogStore.fingerprint(a,file,fd.getStatSize());
                if(!CatalogStore.sameOriginal(a,name,hash)){status="conflict";return null;}
                status="exact";
                return new Choice(name,hash,offset,sampled);
            }
        }finally{in.recycle();out.recycle();}
    }

    // FIX: separate Binder on the existing authenticated channel. No file argument or command.
    static final class Source extends Binder {
        final Context shell;
        final int uid;
        final AtomicBoolean running=new AtomicBoolean();
        Source(Context shell,int uid){this.shell=shell;this.uid=uid;}
        @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags) {
            if((what!=1&&what!=2&&what!=3)||out==null||Binder.getCallingUid()!=uid)return false;
            in.enforceInterface(TOKEN);
            if(in.dataAvail()!=0||!running.compareAndSet(false,true))return false;
            long ident=Binder.clearCallingIdentity();
            try{
                out.writeNoException();
                if(what==3){
                    long[] times=Conference.parse(readSnapshot("telecom"));
                    out.writeInt(times.length);
                    for(long time:times)out.writeLong(time);
                    return true;
                }
                if(what==2){
                    AudioManager am=shell.getSystemService(AudioManager.class);
                    boolean idle=am!=null&&am.getMode()==AudioManager.MODE_NORMAL&&!am.isMusicActive();
                    out.writeInt(idle&&"menu".equals(readService(false))&&!am.isMusicActive()?6:1);
                    return true;
                }
                return inspect(out);
            }catch(Exception|LinkageError failure){
                out.setDataPosition(0);out.writeNoException();out.writeInt(0);return true;
            }finally{Binder.restoreCallingIdentity(ident);running.set(false);}
        }
        // FIX: a stale external PLAYING session is common on EMUI. Inspect active outputs
        // in the existing worker. Never change media controls, focus or volume here.
        private boolean recorderAudio(AudioManager audio)throws Exception{
            int recorder=shell.getPackageManager().getPackageUid(PKG,0);
            int count=0,owner=-1;
            java.lang.reflect.Method started=AudioPlaybackConfiguration.class.getMethod("isActive");
            java.lang.reflect.Method client=AudioPlaybackConfiguration.class.getMethod("getClientUid");
            for(AudioPlaybackConfiguration p:audio.getActivePlaybackConfigurations()){
                if(!Boolean.TRUE.equals(started.invoke(p)))continue;
                int usage=p.getAudioAttributes().getUsage();
                if(usage==AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                    ||usage==AudioAttributes.USAGE_NOTIFICATION)continue;
                count++;
                owner=(Integer)client.invoke(p);
            }
            return JournalPolicy.onlyRecorder(recorder,count,owner);
        }
        private MediaController playing(){
            MediaSessionManager manager=shell.getSystemService(MediaSessionManager.class);
            MediaController active=null;
            for(MediaController c:manager.getActiveSessions(null)){
                PlaybackState s=c.getPlaybackState();
                if(s==null||s.getState()!=PlaybackState.STATE_PLAYING)continue;
                if(!PKG.equals(c.getPackageName()))continue;
                if(active!=null)return null;
                active=c;
            }
            return active;
        }
        private boolean inspect(Parcel out)throws Exception{
            AudioManager audio=shell.getSystemService(AudioManager.class);
            if(audio==null||audio.getMode()!=AudioManager.MODE_NORMAL||!audio.isMusicActive()){out.writeInt(2);return true;}
            MediaController first=playing();
            if(first==null){out.writeInt(2);return true;}
            if(!recorderAudio(audio)){out.writeInt(7);return true;}
            if(readService(false)==null){out.writeInt(1);return true;}
            String name=readService(true);
            if(name==null){out.writeInt(3);return true;}
            if(!recorderAudio(audio)){out.writeInt(7);return true;}
            MediaController second=playing();
            PlaybackState state=second==null?null:second.getPlaybackState();
            long now=SystemClock.elapsedRealtime();
            if(state==null||!first.getSessionToken().equals(second.getSessionToken())
                ||state.getState()!=PlaybackState.STATE_PLAYING||!audio.isMusicActive()
                ||state.getLastPositionUpdateTime()<=0||state.getLastPositionUpdateTime()>now
                ||now-state.getLastPositionUpdateTime()>4000||state.getPosition()<0||state.getPosition()>4500){
                out.writeInt(4);return true;
            }
            long elapsed=now-state.getLastPositionUpdateTime();
            int offset=(int)(state.getPosition()+elapsed*Math.max(0,Math.min(2,state.getPlaybackSpeed())));
            out.writeInt(5);out.writeString(name);out.writeInt(offset);out.writeLong(now);return true;
        }
        // FIX: fixed service names, no client-provided strings or arguments. Never persist snapshots.
        private static String readService(boolean media)throws Exception{
            String text=readSnapshot(media?"media.player":"activity");
            if(text==null)return null;
            try(Reader input=new StringReader(text)){
                if(media)return JournalPolicy.track(input);
                if(JournalPolicy.menu(input))return "menu";
                input.reset();
                return JournalPolicy.origin(input)?"yes":null;
            }
        }
        private static String readSnapshot(String name)throws Exception{
            IBinder service=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class)
                .invoke(null,name);
            if(service==null)return null;
            ParcelFileDescriptor[] ends=ParcelFileDescriptor.createPipe();
            try(ParcelFileDescriptor sink=ends[1];ParcelFileDescriptor source=ends[0]){
                service.dumpAsync(sink.getFileDescriptor(),"activity".equals(name)?new String[]{"activities",PKG}:new String[0]);
                sink.close();
                long until=SystemClock.elapsedRealtime()+720;
                byte[] chunk=new byte[16384];
                android.system.StructPollfd fd=new android.system.StructPollfd();
                fd.fd=source.getFileDescriptor();fd.events=(short)android.system.OsConstants.POLLIN;
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                while(true){
                    int left=(int)(until-SystemClock.elapsedRealtime());
                    if(left<=0||android.system.Os.poll(new android.system.StructPollfd[]{fd},left)<=0)return null;
                    int count=android.system.Os.read(fd.fd,chunk,0,chunk.length);
                    if(count==0)break;
                    if(data.size()+count>2097152)return null;
                    data.write(chunk,0,count);
                }
                return data.toString("UTF-8");
            }
        }
    }
}
