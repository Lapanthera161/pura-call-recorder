package local.pura;
import java.io.*;
import java.util.regex.*;

// FIX: a journal tap identifies one physical original, never a caller or the newest track.
final class JournalPolicy {
    private static final String REC="com.huawei.soundrecorder/com.android.soundrecorder.RecordListActivity";
    private static final Pattern PATH=Pattern.compile("(?:^|\\s)(?:/storage/emulated/0|/sdcard|/mnt/user/0/primary)/Sounds/CallRecord/([^/\\s]+)$");
    private static final Pattern FROM=Pattern.compile("(?:^|\\s)launchedFromPackage=com\\.huawei\\.contacts(?:\\s|$)");
    static boolean fresh(long start,long now,int expected,int actual,boolean opt,boolean unlocked,boolean busy){
        return start<=now&&now-start<3000&&expected>=0&&expected==actual&&opt&&unlocked&&!busy;
    }
    static boolean match(String target,String original,String file,String before,String present){
        return Tracks.parse(target)!=null&&target.equals(original)&&target.equals(file)&&before!=null&&before.equals(present);
    }
    // FIX: bound the transition by monotonic time instead of a count of UI callbacks.
    static boolean awaitStop(long start,long now){
        return start<=now&&now-start<1650;
    }
    // FIX: session metadata may outlive playback. Only the recorder may own the audio.
    static boolean onlyRecorder(int recorder,int streams,int owner){
        return recorder>0&&streams==1&&owner==recorder;
    }
    static boolean resume(int ms,int duration,boolean active,boolean sound){
        return active&&!sound&&ms>=0&&ms<duration;
    }
    static String track(Reader input)throws IOException{
        BufferedReader in=new BufferedReader(input);
        String selected=null;
        for(String line;(line=in.readLine())!=null;){
            if(line.length()>8192)return null;
            if(!line.contains("/Sounds/CallRecord/"))continue;
            Matcher m=PATH.matcher(line.trim());
            if(!m.find()||Tracks.parse(m.group(1))==null||line.indexOf("/Sounds/CallRecord/")!=line.lastIndexOf("/Sounds/CallRecord/"))return null;
            String name=m.group(1);
            if(selected!=null&&!selected.equals(name))return null;
            selected=name;
        }
        return selected;
    }
    // FIX: only accept the launcher activity immediately behind the current Recorder.
    static boolean quiet(long delay,boolean enabled,boolean heard,boolean now){
        return delay>=320&&delay<3000&&enabled&&!heard&&!now;
    }
    static boolean origin(Reader input)throws IOException{return source(input,false);}
    static boolean menu(Reader input)throws IOException{return source(input,true);}
    private static boolean source(Reader input,boolean menu)throws IOException{
        BufferedReader in=new BufferedReader(input);
        String top=null;
        boolean current=false,fromDialer=false;
        for(String line;(line=in.readLine())!=null;){
            String l=line.trim();
            if(l.startsWith("topResumedActivity=")||l.startsWith("mResumedActivity:")||l.startsWith("mResumedActivity=")){
                int a=l.indexOf("ActivityRecord{"),z=l.indexOf('}',a);
                top=a>=0&&z>a&&l.contains(" u0 "+REC+" t")?l.substring(a,z+1):null;
                current=false;
            }else if(l.contains("Hist ")&&l.contains("ActivityRecord{")){
                if(fromDialer)return l.contains(" u0 com.huawei.contacts/com.android.contacts.activities.DialtactsActivity t");
                current=top!=null&&l.contains(top);
            }else if(menu&&(current||fromDialer)&&(l.contains("resultTo=ActivityRecord{")
                    ||l.contains("requestCode=103"))){
                // FIX: Huawei requests a result for Play. Do not turn delayed playback into a list tap.
                return false;
            }else if(current&&l.contains("launchedFromPackage=")){
                fromDialer=FROM.matcher(l).find();
                if(!menu||!fromDialer)return fromDialer;
                current=false;
            }
        }
        return false;
    }
}
