package local.pura;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import android.accessibilityservice.AccessibilityServiceInfo;
import java.util.function.BooleanSupplier;

// FIX: only allowlisted facts. Neither an unconfigured feature nor an optimization proves a crash.
final class SetupReport {
    private static String bit(BooleanSupplier probe){
        try{return probe.getAsBoolean()?"1":"0";}catch(RuntimeException refused){return "?";}
    }
    private static String setting(Context a,String name){
        try{return state(Settings.Global.getInt(a.getContentResolver(),name,-1));}
        catch(RuntimeException denied){return "?";}
    }
    private static String state(int n){return n==1?"1":n==0?"0":"?";}
    private static boolean active(App a){
        AccessibilityManager manager=a.getSystemService(AccessibilityManager.class);
        ComponentName wanted=new ComponentName(a,RecorderButton.class);
        for(AccessibilityServiceInfo service:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            if(wanted.equals(ComponentName.unflattenFromString(service.getId())))return true;
        return false;
    }
    // Safe for a specific dump request. Never read contacts, call history or the contents of a folder.
    static String flags(App a){
        SharedPreferences ui=a.getSharedPreferences("titles",0);
        return "allow="+bit(a::enabled)+" live="+bit(a::permission)+" recording="+bit(()->a.busy)
            +" paused="+bit(a::paused)+" contacts="+bit(()->a.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0)
            +" names="+bit(()->ui.getBoolean("showContacts",false))
            +" log="+bit(()->a.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG)==0)
            +" directions="+bit(()->ui.getBoolean("directions",false))
            +" folder="+bit(()->JournalPlayback.folder(a)!=null)+" delete="+bit(()->Player.canDelete(a))
            +" player="+bit(()->JournalPlayback.opted(a))+" list="+bit(()->JournalPlayback.list(a))
            +" accessibility="+bit(()->active(a))+" bound="+bit(()->RecorderButton.connected)
            +" saver="+bit(()->a.getSystemService(PowerManager.class).isPowerSaveMode())
            +" exempt="+bit(()->a.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(Session.PKG))
            +" restricted="+bit(()->a.getSystemService(ActivityManager.class).isBackgroundRestricted())
            +" developer="+setting(a,Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
            +" usb="+setting(a,Settings.Global.ADB_ENABLED)+" charging="+setting(a,"allow_charging_adb")
            +" wifi="+bit(()->WifiRecovery.connected(a))+" auto="+bit(()->WifiRecovery.enabled(a))
            +" paired="+bit(()->WifiRecovery.paired(a))+" grant="+bit(()->WifiRecovery.granted(a))
            +" wireless="+state(WifiRecovery.wireless(a))+" cleanup="+bit(()->WifiRecovery.pending(a))
            +" job="+bit(()->WifiRecovery.scheduled(a))+" loss_sample="+bit(a.journal::sampled)+" emui_launch=?";
    }
    private static String exit(App a){
        try{
            for(ApplicationExitInfo info:a.getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(Session.PKG,0,4)){
                if(!Session.PKG.equals(info.getProcessName()))continue;
                String reason;
                switch(info.getReason()){
                    case ApplicationExitInfo.REASON_LOW_MEMORY:reason="low-memory";break;
                    case ApplicationExitInfo.REASON_ANR:reason="ANR";break;
                    case ApplicationExitInfo.REASON_CRASH:reason="crash";break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE:reason="native-crash";break;
                    case ApplicationExitInfo.REASON_USER_REQUESTED:reason="user-requested";break;
                    case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:reason="resource-usage";break;
                    case ApplicationExitInfo.REASON_SIGNALED:reason="signal";break;
                    default:reason="Android #"+info.getReason();
                }
                return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).format(info.getTimestamp())+" · "+reason;
            }
        }catch(RuntimeException denied){}
        return "—";
    }
    static String report(App a){
        String values=flags(a)+" key="+state(LocalClient.keyState());
        StringBuilder text=new StringBuilder("Android API "+Build.VERSION.SDK_INT+" · "+a.mode().label());
        text.append('\n').append(UiText.t("1 — да, 0 — нет, ? — нет данных"));
        // FIX: include the last attempt even if enabling sync failed.
        String sync=a.summary.report();
        if(!sync.isEmpty())text.append('\n').append(sync);
        int[] counts={4,4,4,2,3,3,4,6};int group=0;
        for(String row:new String[]{
            UiText.t("Подключение, связь, запись, автозапись на паузе"),
            UiText.t("Контакты, имена, журнал, направление"),
            UiText.t("Папка, удаление, плеер, список"),
            UiText.t("Спецвозможности, подключение службы переходов"),
            UiText.t("Энергосбережение, исключение из оптимизации, ограничение фона"),
            UiText.t("Режим разработчика, USB, отладка при зарядке"),
            UiText.t("Wi-Fi, автозапуск, сопряжение, доступ к настройкам"),
            UiText.t("Отладка по Wi-Fi, ожидает отключения, задача, снимок сбоя, запуск EMUI, ключ")}){
            int count=counts[group++];
            String[] parts=values.split(" ",count+1);
            text.append('\n').append(row).append('\n');
            for(int i=0;i<count&&i<parts.length;i++)text.append(i==0?"":" ").append(parts[i]);
            values=parts.length>count?parts[count]:"";
        }
        text.append('\n').append(UiText.t("Последняя проверка Wi-Fi")).append(" · ").append(WifiRecovery.lastCheck(a));
        text.append('\n').append(UiText.t("Последнее завершение приложения по данным Android")).append(" · ").append(exit(a));
        text.append('\n').append(UiText.t("Диспетчер запуска Huawei проверь вручную. Текущие ограничения не доказывают причину остановки службы."));
        return text.toString();
    }
}
