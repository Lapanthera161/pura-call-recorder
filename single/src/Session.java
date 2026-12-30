package local.pura;
// FIX: only accept the specific embedded service started by the device owner through ADB.
final class Session {
    static final String PKG="com.huawei.phone.recorder", AUTH=PKG+".single";
    static final int VERSION=2111;
    static final String NAME="2.1.1", GUIDE="2.1.0";
    // FIX: probe before any server starts. A slow Binder handshake must never trigger a second launch.
    // The USB and Wi-Fi commands set a fixed via value. Keep in sync with Activation (wifi_check.py).
    static final String LAUNCH="if /system/bin/setsid /system/bin/true </dev/null >/dev/null 2>&1; then runner=setsid; elif test -x /system/bin/nohup; then runner=nohup; else exit 1; fi; CLASSPATH=\"$p\" PURA_START=$via-$runner /system/bin/$runner app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &";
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
