package local.pura;

// FIX: only attribute a SIM when exactly one logical slot is off-hook and the other is idle.
final class PhonePolicy {
    static int line(int[] slots,int[] states){
        if(slots.length!=states.length||slots.length>2)return 0;
        int line=0,seen=0;
        for(int i=0;i<slots.length;i++){
            int slot=slots[i];
            if(slot<0||slot>1||(seen&(1<<slot))!=0)return 0;
            seen|=1<<slot;
            if(states[i]==0)continue;
            if(states[i]!=2||line!=0)return 0;
            line=slot+1;
        }
        return line;
    }
    static String label(int line){return line==1||line==2?"SIM "+line:"";}
    static int desired(boolean consent,boolean paused,boolean automatic){
        return consent?(automatic&&!paused?1:0):-1;
    }
    static boolean bit(int n){return n==0||n==1;}
    static boolean updateAllowed(int current,int previous,int next){
        return bit(current)&&bit(next)&&(previous==-1||current==previous);
    }
    // FIX: Huawei keeps a single collapsed cloud header even for an empty list.
    static boolean empty(boolean scrollable,int children,int rows,int visible){
        return !scrollable&&children<=1&&rows<=1&&visible==0;
    }
    // FIX: require a fresh, unambiguous navigation target in the same window as the tap.
    static boolean close(boolean eligible,boolean busy,boolean playing,int shown,int active,int arrows){
        return eligible&&!busy&&!playing&&shown>=0&&shown==active&&arrows==1;
    }
    static boolean offer(boolean recorder,boolean callFolder,boolean list,boolean empty,boolean locked){
        return recorder&&callFolder&&list&&empty&&!locked;
    }
}
