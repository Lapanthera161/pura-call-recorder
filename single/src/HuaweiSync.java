package local.pura;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.*;
import java.time.Instant;
import java.time.ZoneId;
import local.pura.HuaweiStatus.Result;

// FIX: opt-in mirror of the configured policy. Never query the dialer or drive a call.
// Restore only if our last write is still current. Do not retry over an external edit.
final class HuaweiSync {
    private final SharedPreferences p;
    private final App app;
    HuaweiSync(App a){app=a;p=a.getSharedPreferences("huawei_summary",Context.MODE_PRIVATE);}
    boolean opted(){return p.getBoolean("on",false);}
    private static boolean huawei(){return "HUAWEI".equalsIgnoreCase(Build.MANUFACTURER);}
    private static HuaweiStatus send(IBinder engine,int expected,int desired){
        if(engine==null)return HuaweiStatus.failure(Result.OFFLINE);
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken("local.pura.v3");
            in.writeInt(expected);in.writeInt(desired);
            if(!engine.transact(4,in,out,0))return HuaweiStatus.failure(Result.BAD_REPLY);
            out.readException();
            String result=out.readString();
            if(out.dataAvail()!=8)return HuaweiStatus.failure(Result.BAD_REPLY);
            return HuaweiStatus.reply(result,out.readInt(),out.readInt(),desired);
        }catch(RemoteException unavailable){return HuaweiStatus.failure(Result.OFFLINE);}
        catch(RuntimeException invalid){return HuaweiStatus.failure(Result.BAD_REPLY);}
        finally{in.recycle();out.recycle();}
    }
    private int target(boolean enable){
        return enable?PhonePolicy.desired(true,app.paused(),app.mode()!=RecordingRules.Mode.MANUAL)
            :p.getInt("original",-1);
    }
    // FIX: record rejected taps as well as worker replies. Commit consent and facts together.
    private synchronized void save(SharedPreferences.Editor edit,boolean enable,int target,HuaweiStatus status){
        edit.putLong("attempt",System.currentTimeMillis()).putBoolean("sync",enable)
            .putInt("target",target).putString("result",status.result.name())
            .putInt("before",status.before).putInt("after",status.after).apply();
    }
    boolean ready(boolean enable){
        Result block=app.attached||app.busy||app.call()?Result.IN_CALL:!app.permission()?Result.OFFLINE:null;
        if(block==null)return true;
        save(p.edit(),enable,target(enable),HuaweiStatus.failure(block));
        app.notice(reason(block));
        return false;
    }
    boolean change(boolean enable){
        if(!enable&&!opted())return true;
        if(!huawei()||!ready(enable))return false;
        int original=p.getInt("original",-1),last=p.getInt("last",-1);
        int target=target(enable);
        HuaweiStatus status=send(app.engine,last,target);
        SharedPreferences.Editor edit=p.edit();
        if(status.result==Result.EXTERNAL||(status.success()&&!enable)){
            edit.remove("on").remove("original").remove("last");
        }else if(status.success()){
            edit.putBoolean("on",true).putInt("original",opted()?original:status.before).putInt("last",target);
        }
        save(edit,enable,target,status);
        if(status.result==Result.EXTERNAL)
            app.notice(UiText.t("Настройка Huawei изменилась. Синхронизация отключена."));
        else if(!status.success())
            app.notice(UiText.t("Не удалось обновить статус автозаписи Huawei. ")+reason(status.result));
        return status.success();
    }
    void refresh(){
        if(opted()&&app.engine!=null&&!app.busy&&!app.attached&&!app.call())change(true);
    }
    // FIX: keep the original value required for restoration when the user clears diagnostics.
    synchronized void clearReport(){
        p.edit().remove("attempt").remove("sync").remove("target")
            .remove("result").remove("before").remove("after").apply();
    }
    private static String bit(int value){return PhonePolicy.bit(value)?Integer.toString(value):"?";}
    // FIX: display a dated snapshot, never re-read or change the device setting for diagnostics.
    synchronized String report(){
        if(!huawei())return "";
        String header=UiText.t("Статус автозаписи Huawei")+" · "+
            UiText.t(opted()?"Синхронизация включена":"Синхронизация выключена");
        long time=p.getLong("attempt",0);
        if(time==0)return header+"\n"+UiText.t("Попыток пока не было");
        Result result;
        try{result=Result.valueOf(p.getString("result",""));}
        catch(IllegalArgumentException unknown){return header+"\n"+UiText.t("Нет данных о последней попытке");}
        int before=p.getInt("before",-1);
        String presence=PhonePolicy.bit(before)||result==Result.INVALID?"Параметр найден":
            result==Result.NO_VALUE?"Параметр без значения":"Наличие параметра неизвестно";
        return header+"\n"+UiText.t("Последняя попытка")+" · "+
            Diagnostics.CLOCK.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))+
            "\n"+UiText.t(p.getBoolean("sync",true)?"Синхронизация с режимом Pura":"Восстановление исходного значения")+
            "\n"+UiText.t(presence)+" · enable_record_auto_key"+
            "\n"+UiText.t("До попытки")+" "+bit(before)+" · "+UiText.t("Ожидалось")+" "+bit(p.getInt("target",-1))+
            " · "+UiText.t("После проверки")+" "+bit(p.getInt("after",-1))+
            "\n"+reason(result)+" ["+result.name()+"]";
    }
    private static String reason(Result result){
        switch(result){
            case UPDATED:return UiText.t("Статус обновлён");
            case UNCHANGED:return UiText.t("Статус уже совпадал");
            case EXTERNAL:return UiText.t("Настройка изменена вне Pura");
            case OFFLINE:return UiText.t("Нет связи со службой записи");
            case IN_CALL:return UiText.t("Идёт звонок или запись");
            case UNSUPPORTED:return UiText.t("Параметр не поддерживается");
            case BAD_REPLY:return UiText.t("Служба не подтвердила запрос");
            case NO_VALUE:return UiText.t("Телефон не вернул значение при чтении");
            case INVALID:return UiText.t("Параметр имеет неизвестное значение");
            case READ_DENIED:return UiText.t("Нет доступа к чтению");
            case READ_ERROR:return UiText.t("Ошибка чтения параметра");
            case WRITE_DENIED:return UiText.t("Нет доступа к изменению");
            case WRITE_ERROR:return UiText.t("Ошибка записи параметра");
            case VERIFY_DENIED:return UiText.t("Нет доступа при проверке");
            case VERIFY_ERROR:return UiText.t("Ошибка повторного чтения");
            case VERIFY_NO_VALUE:return UiText.t("При проверке телефон не вернул значение");
            case VERIFY_INVALID:return UiText.t("При проверке получено неизвестное значение");
            case MISMATCH:return UiText.t("Статус после проверки отличается от ожидаемого");
            default:return UiText.t("Нет данных о последней попытке");
        }
    }
}
