package local.pura;

import android.content.*;
import android.os.BatteryManager;
import android.provider.Settings;
import static local.pura.Diagnostics.Event.*;

// FIX: a small local history. Mutations are serialized, disk writes are asynchronous.
// USB power is context only. A charger can supply power even when ADB is unavailable.
final class ServiceJournal {
    private final SharedPreferences store;
    private final Diagnostics log;
    private final Context app;
    private int lossGeneration;
    private Boolean usb;
    private boolean enabled;
    private static long now(){return System.currentTimeMillis();}
    ServiceJournal(Context context,boolean allow){
        app=context.getApplicationContext();
        store=context.getSharedPreferences("service_history",Context.MODE_PRIVATE);
        log=new Diagnostics(store.getString("events",""));
        int boot=-1;
        try{boot=Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
        catch(RuntimeException ignored){}
        enabled=allow;
        log.start(now(),boot,Session.VERSION,allow);
        save();
        try{
            context.registerReceiver(new BroadcastReceiver(){
                @Override public void onReceive(Context c,Intent intent){
                    int plugged=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
                    if(plugged>=0)power((plugged&BatteryManager.BATTERY_PLUGGED_USB)!=0);
                }
            },new IntentFilter(Intent.ACTION_BATTERY_CHANGED),Context.RECEIVER_NOT_EXPORTED);
        }catch(RuntimeException ignored){/* no USB context on this device */}
    }
    private void save(){store.edit().putString("events",log.encode()).apply();}
    private synchronized void power(boolean powered){
        if(enabled&&usb!=null&&usb!=powered)add(powered?USB_ON:USB_OFF);
        usb=powered;
    }
    synchronized String powerText(){
        return usb==null?UiText.t("Нет данных о питании по USB"):usb?UiText.t("Есть питание по USB"):UiText.t("Нет питания по USB");
    }
    synchronized void observe(boolean allowed,boolean present,boolean alive,boolean ping){
        enabled=allowed;
        int old=log.revision();
        log.observe(now(),allowed,present,alive,ping);
        if(log.revision()!=old){
            save();
            if(log.last()==DIED||log.last()==NO_RESPONSE)sampleLoss(++lossGeneration);
        }
    }
    // FIX: snapshot actual restrictions after a lost connection, off the recording and Binder threads.
    // The sample is context, not a diagnosis. Never keep raw exit descriptions or system logs.
    private static String fact(java.util.function.BooleanSupplier f){
        try{return f.getAsBoolean()?"1":"0";}catch(RuntimeException unavailable){return "?";}
    }
    private void sampleLoss(int token){
        store.edit().remove("powerAtLoss").apply();
        new Thread(()->{
            long at=now();
            String summary=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).format(at)
                +" saver="+fact(()->app.getSystemService(android.os.PowerManager.class).isPowerSaveMode())
                +" restricted="+fact(()->app.getSystemService(android.app.ActivityManager.class).isBackgroundRestricted())
                +" exempt="+fact(()->app.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(app.getPackageName()))
                +" usb_debug="+setting(Settings.Global.ADB_ENABLED)+" charge_debug="+setting("allow_charging_adb");
            synchronized(this){
                if(token==lossGeneration)store.edit().putString("powerAtLoss",summary).apply();
            }
        },"Pura-Loss").start();
    }
    private String setting(String name){
        try{int v=Settings.Global.getInt(app.getContentResolver(),name,-1);return v==1?"1":v==0?"0":"?";}
        catch(RuntimeException denied){return "?";}
    }
    boolean sampled(){return store.contains("powerAtLoss");}
    void add(Diagnostics.Event event){add(event,0);}
    void add(Diagnostics.Event event,long ms){addAt(now(),event,ms);}
    synchronized void addAt(long time,Diagnostics.Event event,long ms){log.add(time,event,ms);save();}
    synchronized java.util.List<Diagnostics.Entry> events(){return log.newest();}
    synchronized int revision(){return log.revision();}
    synchronized void clear(){
        lossGeneration++;store.edit().remove("powerAtLoss").apply();log.clear();save();
    }
    synchronized String report(String state,String launch){
        return UiText.t("Pura Запись ")+Session.NAME+" ("+Session.VERSION+")\n"+state+"\n"+
            (launch.isEmpty()?"":launch+"\n")+powerText()+
            (sampled()?"\n"+UiText.t("После потери связи")+" · "+store.getString("powerAtLoss",""):"")+
            UiText.t("\nВремя телефона, от новых событий к старым\n")+log.report();
    }
}
