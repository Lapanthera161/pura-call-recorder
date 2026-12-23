package local.pura;
import java.util.Locale;
public final class Logic {
    public static boolean allowed(int id,int code){return id==1001 && code>=1 && code<=6;}
    public static boolean inCall(int mode){return mode==2;}
    public static String number(String raw){
        if(raw==null||raw.length()>70)return "unknown";
        String n=raw.replaceAll("[ ()\\-\\s\\u00a0]","");
        return n.matches("\\+?[0-9]{3,20}") ? n : "unknown";
    }
    public static String clock(long seconds){
        long m=seconds/60,s=seconds%60;
        return m<60?String.format(Locale.ROOT,"%02d:%02d",m,s):String.format(Locale.ROOT,"%02d:%02d:%02d",m/60,m%60,s);
    }
}
