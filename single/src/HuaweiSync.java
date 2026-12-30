package local.pura;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.*;

// FIX: opt-in mirror of the configured policy. Never query the dialer or drive a call.
// Restore only if our last write is still current. Do not retry over an external edit.
final class HuaweiSync {
    private final SharedPreferences p;
    private final App app;
    HuaweiSync(App a){app=a;p=a.getSharedPreferences("huawei_summary",Context.MODE_PRIVATE);}
    boolean opted(){return p.getBoolean("on",false);}
    private static int send(IBinder engine,int expected,int desired){
        if(engine==null)return -1;
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken("local.pura.v3");
            in.writeInt(expected);in.writeInt(desired);
            if(!engine.transact(4,in,out,0))return -1;
            out.readException();return out.dataAvail()==4?out.readInt():-1;
        }catch(RemoteException|RuntimeException unavailable){return -1;}
        finally{in.recycle();out.recycle();}
    }
    boolean change(boolean enable){
        if(!enable&&!opted())return true;
        if(!"HUAWEI".equalsIgnoreCase(Build.MANUFACTURER)||app.attached||app.busy||app.call())return false;
        int original=p.getInt("original",-1),last=p.getInt("last",-1);
        int target=enable?PhonePolicy.desired(true,app.paused(),app.mode()!=RecordingRules.Mode.MANUAL):original;
        int previous=send(app.engine,last,target);
        if(previous==-2){
            p.edit().clear().apply();
            app.notice(UiText.t("Настройка Huawei изменилась. Синхронизация отключена."));
            return false;
        }
        if(!PhonePolicy.bit(previous)){
            app.notice(UiText.t("Не удалось обновить подпись Huawei. Проверь службу и повтори после разговора."));
            return false;
        }
        if(enable)p.edit().putBoolean("on",true).putInt("original",opted()?original:previous)
            .putInt("last",target).apply();
        else p.edit().clear().apply();
        return true;
    }
    void refresh(){
        if(opted()&&app.engine!=null&&!app.busy&&!app.attached&&!app.call())change(true);
    }
}
