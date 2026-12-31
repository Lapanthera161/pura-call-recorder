package local.pura;

import android.content.Context;
import android.os.Build;
import android.os.IBinder;
import android.os.Bundle;
import android.content.AttributionSource;
import android.telephony.*;
import java.util.List;

// FIX: no phone numbers, subscriber identities, call log, or arbitrary setting names.
final class PhoneBridge {
    private static final String FLAG="enable_record_auto_key";
    // FIX: require call audio AND exactly one off-hook subscription. Keep the logical slot
    // for the existing SIM label, never expose the subscription ID outside this worker.
    static final class Probe {
        volatile int slot;
        int check(Context context){
            try{
                if(!Logic.inCall(context.getSystemService(android.media.AudioManager.class).getMode()))
                    return CallGuard.NO_AUDIO;
                return line(context);
            }catch(SecurityException denied){return CallGuard.DENIED;}
            catch(RuntimeException|LinkageError unavailable){return CallGuard.ERROR;}
        }
        private int line(Context context){
            SubscriptionManager sm=context.getSystemService(SubscriptionManager.class);
            TelephonyManager tm=context.getSystemService(TelephonyManager.class);
            List<SubscriptionInfo> subscriptions=sm.getActiveSubscriptionInfoList();
            if(subscriptions==null||subscriptions.isEmpty())return CallGuard.ERROR;
            if(subscriptions.size()>2)return CallGuard.MULTIPLE;
            int[] slots=new int[subscriptions.size()],states=new int[slots.length];
            int current=-1;
            for(int i=0;i<slots.length;i++){
                SubscriptionInfo info=subscriptions.get(i);
                slots[i]=info.getSimSlotIndex();
                int id=info.getSubscriptionId();
                if(!SubscriptionManager.isValidSubscriptionId(id))return CallGuard.ERROR;
                states[i]=tm.createForSubscriptionId(id).getCallStateForSubscription();
                if(states[i]==TelephonyManager.CALL_STATE_OFFHOOK)current=id;
                else if(states[i]!=TelephonyManager.CALL_STATE_IDLE)return CallGuard.MULTIPLE;
            }
            if(current<0)return CallGuard.IDLE;
            int active=PhonePolicy.line(slots,states);
            if(active==0)return CallGuard.MULTIPLE;
            if(slot==0)slot=active;
            return current;
        }
    }
    // FIX: same provider lifecycle as the session handshake. The shell process has no
    // application-owned resolver. Keep the actual caller UID and one fixed setting.
    // FIX: a null value alone does not establish that the row is absent.
    private enum Op {GET, PUT, CHECK_ABSENT, REMOVE}
    private static String access(Op op,String value) throws Exception {
        Class<?> api=Class.forName("android.app.IActivityManager");
        Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        android.os.Binder token=new android.os.Binder();
        Object holder=api.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class)
            .invoke(am,"settings",0,token,"PuraSummary");
        if(holder==null)throw new IllegalStateException();
        try{
            Object provider=holder.getClass().getField("provider").get(holder);
            AttributionSource source=new AttributionSource.Builder(android.os.Process.myUid())
                .setPackageName("com.android.shell").build();
            Class<?> type=Class.forName("android.content.IContentProvider");
            if(op==Op.CHECK_ABSENT){
                android.net.Uri uri=android.provider.Settings.Secure.getUriFor(FLAG);
                try(android.database.Cursor cursor=(android.database.Cursor)type.getMethod("query",
                        AttributionSource.class,android.net.Uri.class,String[].class,Bundle.class,
                        Class.forName("android.os.ICancellationSignal"))
                        .invoke(provider,source,uri,new String[]{"name"},null,null)){
                    if(cursor==null||cursor.getColumnIndex("name")<0)throw new IllegalStateException();
                    return cursor.getCount()==0?"absent":null;
                }
            }
            Bundle input=new Bundle();input.putInt("_user",0);
            if(op==Op.PUT){
                if(!"0".equals(value)&&!"1".equals(value))throw new IllegalArgumentException();
                input.putString("value",value);
            }
            String method=op==Op.PUT?"PUT_secure":op==Op.REMOVE?"DELETE_secure":"GET_secure";
            Bundle result=(Bundle)type
                .getMethod("call",AttributionSource.class,String.class,String.class,String.class,Bundle.class)
                .invoke(provider,source,"settings",method,FLAG,input);
            // FIX: PUT may return an empty response. Only the subsequent GET verifies it.
            if(op==Op.PUT)return null;
            if(result==null)throw new IllegalStateException();
            if(op==Op.REMOVE){
                if(result.getInt("result_rows_deleted",-1)!=1)throw new IllegalStateException();
                return null;
            }
            if(!result.containsKey("value"))throw new IllegalStateException();
            return result.getString("value");
        }finally{
            api.getMethod("removeContentProviderExternal",String.class,IBinder.class).invoke(am,"settings",token);
        }
    }
    // FIX: only this fixed key in the primary profile, no caller-supplied paths.
    private static final HuaweiStatus.Access SETTING=new HuaweiStatus.Access(){
        public String request(String v)throws Exception{return access(v==null?Op.GET:Op.PUT,v);}
        public boolean absent()throws Exception{return "absent".equals(access(Op.CHECK_ABSENT,null));}
        public void remove()throws Exception{access(Op.REMOVE,null);}
    };
    static HuaweiStatus update(int expected,int desired){
        if(!"HUAWEI".equalsIgnoreCase(Build.MANUFACTURER))return HuaweiStatus.failure(HuaweiStatus.Result.UNSUPPORTED);
        return HuaweiStatus.update(SETTING,expected,desired);
    }
}
