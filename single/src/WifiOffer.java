package local.pura;

import android.app.*;
import android.os.*;
import android.view.WindowManager;

// FIX: a one-use, in-memory offer for an unlocked owner. UI state belongs to the main thread.
final class WifiOffer {
    private static Home screen;
    private static AlertDialog prompt;
    private static String pin;
    private static int sender;
    private static long created;
    private static final Runnable expire=WifiOffer::clear;
    static void enter(Home home){screen=home;}
    static void leave(Home home){if(screen==home){screen=null;clear();}}
    private static void clear(){
        pin=null;created=0;
        App.self.handler.removeCallbacks(expire);
        AlertDialog old=prompt;prompt=null;
        if(old!=null)old.dismiss();
    }
    private static boolean idle(App a){
        KeyguardManager km=a.getSystemService(KeyguardManager.class);
        return a.enabled()&&!a.busy&&!a.attached&&!a.call()&&km!=null&&!km.isDeviceLocked();
    }
    static void receive(App a,String method,Bundle data){
        int uid=Binder.getCallingUid();
        if(uid!=2000)return;
        if("wifi-end".equals(method)){a.handler.post(expire);return;}
        if(data==null)return;
        long at=data.getLong("created",-1);
        String code=data.getString("pin");
        a.handler.post(()->{
            long now=SystemClock.elapsedRealtime();
            if(!WifiPolicy.offer(uid,screen!=null&&screen.hasWindowFocus(),idle(a),at,now,code))return;
            clear();pin=code;created=at;sender=uid;
            a.handler.postDelayed(expire,90000-(now-at));
            tick(screen);
        });
    }
    private static boolean valid(Home home){
        return home!=null&&screen==home&&!home.isFinishing()&&!home.isDestroyed()
            &&WifiPolicy.offer(sender,true,idle(App.self),created,SystemClock.elapsedRealtime(),pin);
    }
    static void tick(Home home){
        if(pin==null)return;
        if(!valid(home)){clear();return;}
        if(prompt!=null||!home.hasWindowFocus()||!WifiRecovery.granted(home)||WifiRecovery.wireless(home)!=1)return;
        AlertDialog d=new AlertDialog.Builder(home).setTitle(UiText.t("Включить автозапуск по Wi-Fi?"))
            .setMessage(UiText.t("Подтверди, только если ты сейчас настраиваешь Pura Start на своём компьютере в домашней сети. Код уже передан. Pura получит доступ к локальному ADB и сможет временно включать беспроводную отладку. В это время смогут подключаться ранее разрешённые устройства."))
            .setNegativeButton(UiText.t("Отмена"),null)
            .setPositiveButton(UiText.t("Связать"),(dialog,which)->{
                if(dialog!=prompt||!valid(home)||!WifiRecovery.granted(home)||WifiRecovery.wireless(home)!=1){
                    clear();return;
                }
                String once=pin;clear();
                App a=App.self;
                a.notice(UiText.t("Проверяем подключение…"));
                WifiRecovery.manual(a,once,result->a.handler.post(()->{
                    if(screen==home&&!home.isFinishing()&&!home.isDestroyed())
                        new AlertDialog.Builder(home).setTitle(UiText.t("Автозапуск по Wi-Fi"))
                            .setMessage(result+UiText.t("\n\nНажми «Завершить» на компьютере."))
                            .setPositiveButton(UiText.t("Готово"),null).show();
                    else a.notice(result);
                }));
            }).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnDismissListener(dialog->{if(prompt==dialog)clear();});
        prompt=d;d.show();
    }
}
