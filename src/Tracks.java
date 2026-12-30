package local.pura;
import java.time.*;
import java.time.format.*;
import java.util.Locale;
import java.util.regex.*;

// FIX: only accept completed files from AudioWorker. Full number is shown only in the local library.
final class Tracks implements Comparable<Tracks> {
    static final String DIR="primary:Sounds/CallRecord";
    static final String AUTH="com.android.externalstorage.documents";
    private static final Pattern NAME=Pattern.compile("(unknown|\\+?[0-9]{3,20})_([0-9]{14})\\.m4a");
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("uuuuMMddHHmmss",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter LABEL=DateTimeFormatter.ofPattern("dd.MM.uuuu  ·  HH:mm:ss",Locale.ROOT);
    final String caption, number;
    private final LocalDateTime date;
    private Tracks(String number,LocalDateTime date){
        this.date=date; caption=LABEL.format(date);
        this.number=number.equals("unknown")?UiText.t("Без номера"):number;
    }
    static boolean validFolder(String auth,String id){return AUTH.equals(auth)&&DIR.equals(id);}
    static Tracks parse(String name){
        if(name==null)return null;
        Matcher m=NAME.matcher(name);
        if(!m.matches())return null;
        try{return new Tracks(m.group(1),LocalDateTime.parse(m.group(2),STAMP));}
        catch(DateTimeException e){return null;}
    }
    // FIX: match display labels locally, without reading contacts or recording contents.
    // FIX: accept a single formatted number, never a message or a partial match.
    static String caller(String raw){
        if(raw==null||raw.length()>70)return "";
        String n=raw.replaceAll("[ ()\\-\\u00a0\\u202f\\u2010-\\u2014.]","");
        if(!n.matches("\\+?[0-9]{5,15}"))return "";
        return n.matches("[78][0-9]{10}")?"+7"+n.substring(1):n;
    }
    // FIX: look up both telephone book spellings, keeping the original file and call intact.
    static String[] spellings(String n){
        if(n.matches("\\+7[0-9]{10}"))return new String[]{n,"8"+n.substring(2)};
        return new String[]{n};
    }
    boolean isCaller(String raw){
        String n=caller(raw);return !n.isEmpty()&&n.equals(caller(number));
    }
    boolean sameDay(Tracks other){return date.toLocalDate().equals(other.date.toLocalDate());}
    String dayTitle(LocalDate today){
        LocalDate day=date.toLocalDate();
        if(day.equals(today))return UiText.t("Сегодня");
        if(day.equals(today.minusDays(1)))return UiText.t("Вчера");
        return caption.substring(0,10);
    }
    String clock(){return caption.substring(caption.length()-8);}
    // FIX: CallLog.DATE may include dialing. Match an answered call by the entire
    // number, a bounded start window and the actual recording duration. Never guess.
    long startMillis(){
        java.util.List<ZoneOffset> offsets=ZoneId.systemDefault().getRules().getValidOffsets(date);
        return offsets.size()==1?date.toInstant(offsets.get(0)).toEpochMilli():-1;
    }
    int direction(int match,String raw,long callStart,long seconds,int type,long audioMs){
        if(match<0||type<1||type>2||seconds<1||seconds>86400||audioMs<=0||!isCaller(raw))return match;
        long start=startMillis();
        if(start<=0||callStart<start-120000||callStart>start+1000)return match;
        if(Math.abs(seconds*1000-audioMs)>2000)return match;
        return match==0?type:-1;
    }
    // FIX: ambiguous labels fall back to the full number. Keep titles independent.
    static String contactLabel(String previous,String value){
        if(value==null)return "";
        String clean=value.replaceAll("[\\p{Cntrl}]+"," ").trim();
        return clean.length()<=160&&(previous==null||previous.trim().equals(clean))?clean:"";
    }
    boolean matches(String query,String alias,String contact){
        return matches(query,alias)||contact.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }
    boolean matches(String query,String alias){
        String q=query.trim().toLowerCase(Locale.ROOT);
        if(q.isEmpty()||caption.contains(q)||alias.toLowerCase(Locale.ROOT).contains(q)
            ||number.toLowerCase(Locale.ROOT).contains(q))return true;
        String digits=q.replaceAll("[ +()\\-\\s]","");
        if(digits.isEmpty()||!digits.matches("[0-9]+"))return false;
        if(number.contains(digits))return true;
        // FIX: search the alternative prefix while typing, never infer an identity from a suffix.
        if(!number.matches("(?:\\+?7|8)[0-9]{10}"))return false;
        String suffix=number.substring(number.length()-10);
        return ("7"+suffix).startsWith(digits)||(!q.startsWith("+")&&("8"+suffix).startsWith(digits));
    }
    public int compareTo(Tracks other){return other.date.compareTo(date);}
    // FIX: while prepared but never started, keep only the latest chosen position.
    static boolean sendSeek(boolean started,boolean starting,int offset){
        return starting ? !started && offset>0 : started;
    }
    static int seek(int at,int delta,int length){return (int)Math.max(0L,Math.min((long)at+delta,length));}
}
