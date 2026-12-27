package local.pura;

import android.content.Context;
import android.os.Build;
import android.os.IBinder;
import android.os.Bundle;
import android.content.AttributionSource;
import android.telephony.*;
import java.util.List;

// FIX: two narrow operations. No phone numbers, subscriber IDs, call log, or arbitrary setting names.
final class PhoneBridge {
    private static final String FLAG="enable_record_auto_key";
    static int activeLine(Context context){
        try{
            SubscriptionManager sm=context.getSystemService(SubscriptionManager.class);
            TelephonyManager tm=context.getSystemService(TelephonyManager.class);
            List<SubscriptionInfo> subscriptions=sm.getActiveSubscriptionInfoList();
            int[] slots=new int[subscriptions.size()],states=new int[slots.length];
            for(int i=0;i<slots.length;i++){
                SubscriptionInfo info=subscriptions.get(i);
                slots[i]=info.getSimSlotIndex();
                states[i]=tm.createForSubscriptionId(info.getSubscriptionId()).getCallStateForSubscription();
            }
            return PhonePolicy.line(slots,states);
        }catch(RuntimeException|LinkageError unavailable){return 0;}
    }
    // FIX: same provider lifecycle as the session handshake. The shell process has no
    // application-owned resolver. Keep the actual caller UID and one fixed setting.
    private static String access(String value) throws Exception {
        Class<?> api=Class.forName("android.app.IActivityManager");
        Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        android.os.Binder token=new android.os.Binder();
        Object holder=api.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class)
            .invoke(am,"settings",0,token,"PuraSummary");
        if(holder==null)return null;
        try{
            Object provider=holder.getClass().getField("provider").get(holder);
            AttributionSource source=new AttributionSource.Builder(android.os.Process.myUid())
                .setPackageName("com.android.shell").build();
            Bundle input=new Bundle();input.putInt("_user",0);
            if(value!=null)input.putString("value",value);
            Bundle result=(Bundle)Class.forName("android.content.IContentProvider")
                .getMethod("call",AttributionSource.class,String.class,String.class,String.class,Bundle.class)
                .invoke(provider,source,"settings",value==null?"GET_secure":"PUT_secure",FLAG,input);
            return result==null?null:result.getString("value");
        }finally{
            api.getMethod("removeContentProviderExternal",String.class,IBinder.class).invoke(am,"settings",token);
        }
    }
    // Return the previous bit on success, -2 for outside edits, -1 if unsupported.
    static int update(Context c,int expected,int desired){
        if(!"HUAWEI".equalsIgnoreCase(Build.MANUFACTURER)||!PhonePolicy.bit(desired))return -1;
        try{
            int before=Integer.parseInt(access(null));
            if(!PhonePolicy.bit(before))return -1;
            if(!PhonePolicy.updateAllowed(before,expected,desired))return -2;
            if(before!=desired)access(Integer.toString(desired));
            return Integer.parseInt(access(null))==desired?before:-1;
        }catch(Exception|LinkageError denied){return -1;}
    }
}
