package local.pura;
import android.content.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import java.util.Locale;

// FIX: one-shot USB setup for the owner, separate from the APK's recovery task.
// Only the owner's shell can run this entry. No permissions are delegated to other apps.
public final class WifiAssistant {
    private static Context ctx;
    private static Object service;
    private static Class<?> api;
    private static Object invoke(String name)throws Exception{return api.getMethod(name).invoke(service);}
    private static void init()throws Exception{
        if(android.os.Process.myUid()!=2000)throw new SecurityException();
        Looper.prepareMainLooper();
        Class<?> t=Class.forName("android.app.ActivityThread");
        try{t.getMethod("initializeMainlineModules").invoke(null);}catch(ReflectiveOperationException ignored){}
        Object thread=t.getMethod("systemMain").invoke(null);
        ctx=((Context)t.getMethod("getSystemContext").invoke(thread)).createPackageContext("com.android.shell",0);
        Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"adb");
        api=Class.forName("android.debug.IAdbManager");
        service=Class.forName("android.debug.IAdbManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
    }
    private static String point()throws Exception{
        // FIX: older firmware may lack this advisory query. Only an explicit false is definitive.
        try{if(Boolean.FALSE.equals(invoke("isAdbWifiSupported")))return "UNSUPPORTED";}
        catch(ReflectiveOperationException ignored){}
        if(ctx.getSystemService(android.app.KeyguardManager.class).isDeviceLocked()||
            ctx.getSystemService(android.media.AudioManager.class).getMode()!=android.media.AudioManager.MODE_NORMAL)
            return "LOCKED";
        ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
        Network active=cm.getActiveNetwork();
        if(active==null)return "NO_WIFI";
        android.net.NetworkInfo network=cm.getActiveNetworkInfo();
        if(network==null||network.getType()!=ConnectivityManager.TYPE_WIFI)return "NO_WIFI";
        IBinder wifi=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"wifi");
        Object source=Class.forName("android.net.wifi.IWifiManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,wifi);
        WifiInfo info=(WifiInfo)Class.forName("android.net.wifi.IWifiManager").getMethod("getConnectionInfo",String.class,String.class)
            .invoke(source,"com.android.shell",null);
        if(info==null||!active.equals(cm.getActiveNetwork()))return "NO_WIFI";
        int kind=info.getCurrentSecurityType();
        if(kind!=WifiInfo.SECURITY_TYPE_PSK&&kind!=WifiInfo.SECURITY_TYPE_SAE)return "SECURITY";
        String id=info.getBSSID();
        if(id==null||"02:00:00:00:00:00".equals(id)||!id.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}"))return "HIDDEN";
        return id.toLowerCase(Locale.ROOT);
    }
    private static String pair(String expected)throws Exception {
        if(!expected.matches("[0-9a-f]{2}(:[0-9a-f]{2}){5}")||!expected.equals(point()))return "CHANGED";
        if((int)invoke("getAdbWirelessPort")>0)return "BUSY";
        // Owner explicitly confirmed this exact access point in Pura Start. Never accept future networks.
        api.getMethod("allowWirelessDebugging",boolean.class,String.class).invoke(service,true,expected);
        for(int i=0;i<24;i++){
            int tls=(int)invoke("getAdbWirelessPort");
            if(WifiPolicy.port(tls))break;
            if(i==23)return "NO_TLS";
            Thread.sleep(150);
        }
        if(!expected.equals(point()))return "CHANGED";
        // FIX: use Android's supported pairing server with a fresh secret. Shell has no ActivityManager
        // process record for BroadcastReceiver registration. Never log the secret or put it in argv.
        java.security.SecureRandom rng=new java.security.SecureRandom();
        StringBuilder secret=new StringBuilder();
        for(int i=0;i<10;i++)secret.append(rng.nextInt(10));
        String name="Pura-"+java.util.UUID.randomUUID();
        api.getMethod("enablePairingByQrCode",String.class,String.class).invoke(service,name,secret.toString());
        // FIX: an in-process phone prompt is optional. No PIN in intents, logs, arguments or storage.
        Bundle data=new Bundle();data.putString("pin",secret.toString());
        data.putLong("created",SystemClock.elapsedRealtime());
        try{SingleServer.send("wifi-ticket",data);}catch(Exception|LinkageError unsupported){}
        return secret.toString();
    }
    public static void main(String[] args){
        String result="UNAVAILABLE";
        try{
            init();
            if(args.length==1&&"point".equals(args[0]))result=point();
            if(args.length==2&&"pair".equals(args[0]))result=pair(args[1]);
            if(args.length==1&&"finish".equals(args[0])){
                try{SingleServer.send("wifi-end",null);}catch(Exception|LinkageError ignored){}
                invoke("disablePairing");result="END";
            }
        }catch(Exception|LinkageError e){result="ERROR_"+e.getClass().getSimpleName()+"_"+e.getStackTrace()[0].getLineNumber();}
        System.out.println("PURA_SETUP "+result);
        System.exit(0);
    }
}
