package local.pura;
import java.util.Locale;
public final class Logic {
    // FIX: an approval is never an instruction to start. One command, one binding, 1.2 s maximum.
    public enum Step { WAIT, START, NO_UI, NO_CALL, CANCEL }
    public static final class StartGate {
        private final long deadline,session;
        private final Object original;
        public StartGate(long issued,long session,Object adapter){
            deadline=issued+1200;this.session=session;original=adapter;
        }
        public Step check(long now,long current,boolean bound,Object adapter,boolean alive,boolean call){
            if(!bound||current!=session||(original!=null&&adapter!=original))return Step.CANCEL;
            if(adapter!=null&&!alive)return Step.NO_UI;
            if(now>=deadline)return adapter==null?Step.NO_UI:Step.NO_CALL;
            return adapter!=null&&alive&&call?Step.START:Step.WAIT;
        }
    }
    // FIX: retry a missed time refresh only while the original indicator is still attached.
    public static final class TimerGuard {
        private int misses;
        public boolean keep(boolean updated,boolean attached){
            if(updated)misses=0;else misses++;
            return attached&&misses<3;
        }
    }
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
