package local.pura;

import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;

// FIX: only anonymous start/end instants leave the service. Neither handles nor labels are parsed.
final class Conference {
    interface Source {long[] recent();}
    static volatile Source source;
    static long[] recent(){
        Source s=source;
        if(s!=null)try{return s.recent();}catch(RuntimeException ignored){}
        return new long[0];
    }
    private static final Pattern HEADER=Pattern.compile("^Call[\\w@.-]+ \\[([^\\]]{8,60})\\].*\\(User=UserHandle\\{0\\}\\)$");
    private static final Pattern EVENT=Pattern.compile("^(\\d\\d:\\d\\d:\\d\\d\\.\\d{3}) - (SET_ACTIVE|ADD_CHILD|REMOVE_CHILD|SET_DISCONNECTED|DESTROYED)\\b(.*)$");
    private static final Pattern CHILD=Pattern.compile("^ \\(RecordEntry (TC@[0-9]+)\\).*");
    private static LocalDate day(String value){
        value=value.replace('\u202f',' ').replace('\u00a0',' ').replace(" г.","").replace(",","").trim();
        for(String pattern:new String[]{"d MMM uuuu HH:mm:ss","MMM d uuuu h:mm:ss a","uuuu-MM-dd HH:mm:ss"}){
            for(Locale lang:new Locale[]{Locale.forLanguageTag("ru-RU"),Locale.US})try{
                return LocalDateTime.parse(value,DateTimeFormatter.ofPattern(pattern,lang).withResolverStyle(ResolverStyle.STRICT)).toLocalDate();
            }catch(DateTimeException ignore){}
        }
        return null;
    }
    static long[] parse(String text){
        List<Long> out=new ArrayList<>();
        HashSet<String> children=new HashSet<>();
        LocalDate date=null;
        boolean sim=false,active=false;
        long from=0,last=0;
        for(String raw:text.split("\n")){
            String line=raw.trim();
            if(line.startsWith("Call")||line.startsWith("SelfMgd Call")){
                Matcher m=HEADER.matcher(line);
                date=m.matches()?day(m.group(1)):null;
                sim=active=false;from=last=0;children.clear();
                continue;
            }
            if(date==null)continue;
            if(line.contains("Target PhoneAccount:")&&line.contains("com.android.phone/com.android.services.telephony.TelephonyConnectionService}"))sim=true;
            Matcher ev=EVENT.matcher(line);
            if(!sim||!ev.matches())continue;
            LocalDateTime local;
            try{local=LocalDateTime.of(date,LocalTime.parse(ev.group(1)));}
            catch(DateTimeException invalid){date=null;continue;}
            if(ZoneId.systemDefault().getRules().getValidOffsets(local).size()!=1){date=null;continue;}
            long at=local.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            if(at<last){date=null;continue;}
            last=at;
            String name=ev.group(2),extra=ev.group(3);
            if(name.equals("SET_ACTIVE")&&extra.startsWith(" (new conference call)"))active=true;
            if(!active)continue;
            if(name.equals("ADD_CHILD")){
                Matcher id=CHILD.matcher(extra);
                if(id.matches()&&children.add(id.group(1))&&children.size()==2)from=at;
            }
            if(name.equals("REMOVE_CHILD")||name.equals("SET_DISCONNECTED")||name.equals("DESTROYED")){
                if(from>0&&at>from&&out.size()<64){out.add(from);out.add(at);}
                date=null;
            }
        }
        long[] result=new long[out.size()];
        for(int i=0;i<result.length;i++)result[i]=out.get(i);
        return result;
    }
    static boolean matches(long[] spans,long start,long duration){
        if(spans==null||spans.length%2!=0||duration<=0||start<=0)return false;
        int n=0;
        for(int i=0;i<spans.length;i+=2){
            long from=spans[i],until=spans[i+1];
            // Filename time is truncated to whole seconds. A call may continue after a peer leaves.
            if(start+999>=from&&start<until-400&&Math.min(start+duration,until)-Math.max(start,from)>=400)n++;
        }
        return n==1;
    }
}
