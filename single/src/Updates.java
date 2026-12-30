package local.pura;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

// FIX: one anonymous HTTPS GET to a fixed repository, no background scheduler or APK installation.
final class Updates {
    private static final String REPO="Lapanthera161/pura-call-recorder";
    private static final AtomicBoolean checking=new AtomicBoolean();
    private final Activity host;
    private final SharedPreferences store;
    private final TextView label;
    private static volatile String status="idle";
    static String status(){return status;}
    private String available(){
        String tag=store.getString("tag","");
        return ReleasePolicy.newer(tag,Session.NAME)?tag:"";
    }
    private void refresh(){
        if(label==null)return;
        String tag=available();
        label.setText(tag.isEmpty()?UiText.t("Обновления"):UiText.t("Доступна Pura ")+tag.substring(1));
    }
    Updates(Activity host,PuraStyle style,LinearLayout card){
        this.host=host;
        store=host.getSharedPreferences("updates",Context.MODE_PRIVATE);
        label=card==null?null:style.action(card,UiText.t("Обновления"),"details",v->show());
        refresh();
    }
    void onResume(){
        refresh();
        if(ReleasePolicy.due(store.getBoolean("daily",false),store.getLong("last",0),System.currentTimeMillis()))check(false);
    }
    void show(){
        LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);
        int px=Math.round(host.getResources().getDisplayMetrics().density*22);
        l.setPadding(px,px/2,px,0);
        Switch daily=new Switch(host);daily.setText(UiText.t("Раз в сутки при открытии"));
        daily.setChecked(store.getBoolean("daily",false));daily.setSwitchPadding(px/2);
        daily.setMinimumHeight(px*2);l.addView(daily,-1,-2);
        TextView info=new TextView(host);
        info.setText(UiText.t("Установлена ")+Session.NAME+UiText.t(". Проверяем только стабильные версии на GitHub. GitHub видит сетевой адрес. Номера, файлы и отчёты не отправляются."));
        l.addView(info);
        daily.setOnCheckedChangeListener((v,on)->store.edit().putBoolean("daily",on).apply());
        String tag=available();
        AlertDialog.Builder d=new AlertDialog.Builder(host).setTitle(UiText.t("Обновления Pura")).setView(l)
            .setNegativeButton(UiText.t("Закрыть"),null).setPositiveButton(UiText.t("Проверить сейчас"),(w,i)->check(true));
        if(!tag.isEmpty())d.setNeutralButton(UiText.t("Версия ")+tag.substring(1),(w,i)->offer(tag));
        d.show();
    }
    private void offer(String tag){
        if(!ReleasePolicy.newer(tag,Session.NAME))return;
        new AlertDialog.Builder(host).setTitle(UiText.t("Доступна Pura ")+tag.substring(1))
            .setMessage(UiText.t("Открой релиз на GitHub и скачай подписанный APK и Pura Start для этой версии. После обновления снова запусти службу по USB."))
            .setNegativeButton(UiText.t("Позже"),null).setPositiveButton(UiText.t("Открыть GitHub"),(d,i)->{
                try{host.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+REPO+"/releases/tag/"+tag)));}
                catch(RuntimeException e){App.self.notice(UiText.t("Не удалось открыть браузер"));}
            }).show();
    }
    private void check(boolean manual){
        if(!checking.compareAndSet(false,true)){
            if(manual)App.self.notice(UiText.t("Проверка уже идёт"));return;
        }
        status="checking";
        store.edit().putLong("last",System.currentTimeMillis()).apply();
        if(manual)App.self.notice(UiText.t("Проверяем GitHub…"));
        new Thread(()->{
            String result="";
            try{result=fetch();store.edit().putString("tag",result).apply();}
            catch(Exception unavailable){/* keep last valid result */}
            finally{status=result.isEmpty()?"unavailable":"checked";checking.set(false);}
            final String tag=result;
            host.runOnUiThread(()->{
                if(host.isDestroyed()||host.isFinishing())return;
                refresh();
                if(!host.hasWindowFocus()&&!manual)return;
                if(tag.isEmpty()){if(manual)App.self.notice(UiText.t("Не удалось проверить GitHub. Попробуй позже."));return;}
                if(ReleasePolicy.newer(tag,Session.NAME)){
                    if(manual||store.getBoolean("daily",false))offer(tag);
                }else if(manual)App.self.notice(UiText.t("Новых стабильных версий нет. На GitHub ")+tag.substring(1));
            });
        },"pura-updates").start();
    }
    static String fetch() throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.github.com/repos/"+REPO+"/releases/latest").openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);
        c.setConnectTimeout(6000);c.setReadTimeout(7000);
        c.setRequestProperty("User-Agent","Pura-Update-Check");
        c.setRequestProperty("Accept","application/vnd.github+json");
        try{
            if(c.getResponseCode()!=200)throw new IOException();
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            try(InputStream input=c.getInputStream()){
                byte[] buf=new byte[8192];
                for(int n;(n=input.read(buf))!=-1;){
                    if(body.size()+n>524288)throw new IOException();
                    body.write(buf,0,n);
                }
            }
            JSONObject release=new JSONObject(new String(body.toByteArray(),StandardCharsets.UTF_8));
            String tag=release.getString("tag_name");
            if(release.getBoolean("draft")||release.getBoolean("prerelease")||!ReleasePolicy.tag(tag))throw new IOException();
            return tag;
        }finally{c.disconnect();}
    }
}
