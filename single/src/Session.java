package local.pura;
// FIX: only accept the specific embedded service started by the device owner through ADB.
final class Session {
    static final String PKG="com.huawei.phone.recorder", AUTH=PKG+".single";
    static final int VERSION=1905;
    static final String NAME="1.9.0";
    // FIX: EMUI requests this decision on answer. A positive reply never starts audio itself.
    static boolean autoRecord(boolean all,boolean ready,boolean attached,boolean busy){
        return all && ready && attached && !busy;
    }
    static String socket(int uid){return AUTH+"."+uid+"."+VERSION;}
    static boolean accept(int caller,boolean enabled,boolean connected,int version){
        return caller==2000 && enabled && !connected && version==VERSION;
    }
    static boolean ready(boolean enabled,boolean alive,boolean responding){return enabled&&alive&&responding;}
    static int retry(int attempt){return attempt>=0 && attempt<5 ? 300<<attempt : -1;}
}
