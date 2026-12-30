package local.pura;
// FIX: the service, consent to local recovery and a completed pairing are independent.
final class WifiPolicy {
    // FIX: the code stays in phone memory and can only be offered during a foreground session.
    static boolean offer(int uid,boolean home,boolean idle,long created,long now,String pin){
        return uid==2000&&home&&idle&&created>=0&&now>=created&&now-created<90000&&code(pin);
    }
    static boolean reuse(boolean paired,boolean granted,boolean key){return paired&&granted&&key;}
    static boolean eligible(boolean consent,boolean opt,boolean paired,boolean wifi,boolean live,boolean call){
        return consent&&opt&&paired&&wifi&&!live&&!call;
    }
    static boolean allowed(int developer,int usb){return developer==1&&usb==1;}
    static boolean code(String value){return value!=null&&value.matches("[0-9]{10}");}
    static boolean port(int value){return value>=1024&&value<=65535&&value!=5555;}
    static boolean needsEnable(int status,boolean pairing){return status==0&&!pairing;}
    // FIX: boost only the first attempt after boot or APK replacement. A quota refusal must not lose recovery.
    interface Submit {boolean schedule(boolean expedited,long delayMs);}
    static boolean enqueue(int attempt,boolean priority,Submit submit){
        if(!retry(attempt))return false;
        if(priority&&attempt==0&&submit.schedule(true,0))return true;
        return submit.schedule(false,new long[]{3000,20000,90000}[attempt]);
    }
    // FIX: a busy line is not a failed connection. Keep the attempt number unchanged.
    static boolean defer(boolean recording,boolean dialer,boolean inCall){return recording||dialer||inCall;}
    static boolean retry(int count){return count>=0&&count<3;}
}
