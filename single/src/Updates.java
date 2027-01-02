package local.pura;

import android.app.*;
import android.content.*;
import android.net.*;
import android.widget.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static local.pura.UiText.t;

// FIX: only a stable release from this repository, with the same package and signing certificate.
final class Updates {
    private static final String REPO="Lapanthera161/pura-call-recorder";
    private static final AtomicBoolean checking=new AtomicBoolean();
    private final Activity host;
    private final SharedPreferences store;
    private final TextView label;
    private static volatile String status="idle";
    private String waiting="";
    static String status(){return status;}
    private String available(){
        String tag=store.getString("tag","");
        return ReleasePolicy.newer(tag,Session.NAME)?tag:"";
    }
    private int mode(){return ReleasePolicy.mode(store.getInt("mode",-1),store.getBoolean("daily",false));}
    private void refresh(){
        if(label==null)return;
        String tag=available();
        label.setText(tag.isEmpty()?t("Обновления"):t("Доступна Pura ")+tag.substring(1));
    }
    Updates(Activity host,PuraStyle style,LinearLayout card){
        this.host=host;
        store=host.getSharedPreferences("updates",Context.MODE_PRIVATE);
        label=card==null?null:style.action(card,t("Обновления"),"details",v->show());
        refresh();
    }
    void onResume(){
        refresh();
        String verified=store.getString("verified","");
        if(!verified.isEmpty()&&!ReleasePolicy.newer(verified,Session.NAME)&&!checking.get()){
            UpdateFile.apk(host).delete();store.edit().remove("verified").apply();
        }
        if(!waiting.isEmpty()){
            String tag=waiting;waiting="";
            if(host.getPackageManager().canRequestPackageInstalls())check(true,tag);
            return;
        }
        if(ReleasePolicy.due(mode()!=0,store.getLong("last",0),System.currentTimeMillis()))check(false,"");
        else if(mode()!=0&&!available().isEmpty()&&store.getBoolean("notify",false)){
            store.edit().putBoolean("notify",false).apply();offer(available());
        }
    }
    void show(){
        LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);
        int px=Math.round(host.getResources().getDisplayMetrics().density*21);
        l.setPadding(px,px/2,px,0);
        RadioGroup group=new RadioGroup(host);
        String[] options={t("Вручную"),t("Уведомлять"),t("Скачивать автоматически")};
        for(int i=0;i<options.length;i++){
            RadioButton radio=new RadioButton(host);radio.setId(100+i);radio.setText(options[i]);
            radio.setMinimumHeight(px*2);group.addView(radio);
        }
        group.check(100+mode());
        group.setOnCheckedChangeListener((g,id)->store.edit().putInt("mode",id-100)
            .putBoolean("daily",id!=100).putBoolean("notify",false).apply());
        l.addView(group);
        TextView info=new TextView(host);
        info.setText(t("Установлена ")+Session.NAME+"\n"+t("Проверка при открытии раз в сутки. Автозагрузка только в сети без тарификации. Установка с подтверждением. GitHub видит сетевой адрес."));
        l.addView(info);
        String tag=available();
        ScrollView scroll=new ScrollView(host);scroll.addView(l);
        AlertDialog.Builder d=new AlertDialog.Builder(host).setTitle(t("Обновления Pura")).setView(scroll)
            .setNegativeButton(t("Закрыть"),null).setPositiveButton(t("Проверить сейчас"),(w,i)->check(true,""));
        if(!tag.isEmpty())d.setNeutralButton(t("Версия ")+tag.substring(1),(w,i)->offer(tag));
        d.show();
    }
    private boolean ready(String tag){
        return tag.equals(store.getString("verified","")) && UpdateFile.apk(host).isFile();
    }
    private boolean idle(){return !App.self.busy&&!App.self.call()&&!App.self.attached;}
    private void offer(String tag){
        if(!ReleasePolicy.newer(tag,Session.NAME))return;
        boolean downloaded=ready(tag);
        String hint=downloaded?t("APK загружен и проверен."):t("APK будет скачан с GitHub и проверен перед установкой.");
        new AlertDialog.Builder(host).setTitle(t("Доступна Pura ")+tag.substring(1))
            .setMessage(hint+"\n"+t("Android попросит подтвердить установку. После обновления проверь службу записи в Pura."))
            .setNegativeButton(t("Позже"),null)
            .setNeutralButton(t("Открыть GitHub"),(d,i)->{
                try{host.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+REPO+"/releases/tag/"+tag)));}
                catch(RuntimeException e){App.self.notice(t("Не удалось открыть браузер"));}
            }).setPositiveButton(downloaded?t("Установить"):t("Скачать и установить"),(d,i)->{
                if(idle())check(true,tag);else App.self.notice(t("Дождись завершения звонка."));
            }).show();
    }
    private void install(String tag){
        if(!idle() || !ready(tag)){App.self.notice(t("Проверь готовность обновления после звонка."));return;}
        try{
            if(!host.getPackageManager().canRequestPackageInstalls()){
                waiting=tag;
                host.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+Session.PKG)));
                return;
            }
            host.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateFile.uri(tag),UpdateFile.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(RuntimeException error){waiting="";App.self.notice(t("Не удалось открыть установщик Android."));}
    }
    private boolean auto(){
        return ReleasePolicy.auto(mode(),host.getSystemService(ConnectivityManager.class).isActiveNetworkMetered());
    }
    private void check(boolean manual,String consent){
        if(!checking.compareAndSet(false,true)){if(manual)App.self.notice(t("Проверка уже идёт"));return;}
        status="checking";
        store.edit().putLong("last",System.currentTimeMillis()).apply();
        if(manual)App.self.notice(consent.isEmpty()?t("Проверяем GitHub…"):t("Проверяю обновление…"));
        new Thread(()->{
            String found="";
            boolean verified=false;
            try{
                JSONObject release=fetch();
                found=release.getString("tag_name");
                store.edit().putString("tag",found).apply();
                if(ReleasePolicy.newer(found,Session.NAME) && (consent.equals(found) || (consent.isEmpty()&&auto()))){
                    status="downloading";
                    download(release,found,consent.isEmpty());
                    verified=true;
                }
            }catch(Exception unavailable){/* keep last valid data, never start an unverified file */}
            final String tag=found;
            final boolean canInstall=verified && !consent.isEmpty() && tag.equals(consent);
            status=found.isEmpty()?"unavailable":verified?"verified":"checked";
            checking.set(false);
            host.runOnUiThread(()->{
                boolean newer=ReleasePolicy.newer(tag,Session.NAME);
                if(host.isDestroyed()||host.isFinishing()||!host.hasWindowFocus()){
                    if(newer && mode()!=0)store.edit().putBoolean("notify",true).apply();
                    return;
                }
                refresh();
                if(tag.isEmpty()){if(manual)App.self.notice(t("Не удалось проверить GitHub. Попробуй позже."));return;}
                if(canInstall){install(tag);return;}
                if(!consent.isEmpty() && consent.equals(tag)){
                    App.self.notice(t("Файл не прошёл проверку или не загрузился. Повтори позже."));return;
                }
                if(newer){
                    if(manual||mode()!=0)offer(tag);
                }else if(manual)App.self.notice(t("Новых стабильных версий нет. На GitHub ")+tag.substring(1));
            });
        },"pura-updates").start();
    }
    private static HttpsURLConnection connect(String link)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(link).openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);
        c.setConnectTimeout(10000);c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent","Pura-Update-Check");
        c.setRequestProperty("Accept-Encoding","identity");
        return c;
    }
    static JSONObject fetch() throws Exception {
        HttpsURLConnection c=connect("https://api.github.com/repos/"+REPO+"/releases/latest");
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
            return release;
        }finally{c.disconnect();}
    }
    private void download(JSONObject release,String tag,boolean automatic)throws Exception{
        String name="Pura-"+tag.substring(1)+".apk";
        String link="https://github.com/"+REPO+"/releases/download/"+tag+"/"+name;
        JSONArray list=release.getJSONArray("assets");
        JSONObject asset=null;
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i);
            if(name.equals(row.optString("name"))){
                if(asset!=null)throw new IOException();
                asset=row;
            }
        }
        if(asset==null||!"uploaded".equals(asset.optString("state"))||!link.equals(asset.optString("browser_download_url")))throw new IOException();
        long size=asset.getLong("size");String digest=asset.getString("digest");
        if(!ReleasePolicy.asset(tag,name,size,digest))throw new IOException();
        File apk=UpdateFile.apk(host);
        if(ready(tag)&&apk.length()==size&&matches(apk,digest)&&UpdateFile.trusted(host,apk,tag))return;
        File part=new File(host.getCacheDir(),"stable.part.apk");
        HttpsURLConnection c=connect(link);
        try{
            if(c.getResponseCode()==302){
                String next=c.getHeaderField("Location");c.disconnect();
                if(!ReleasePolicy.redirect(next))throw new IOException();
                c=connect(next);
            }
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[128*1024];
                long total=0,next=0;
                for(int n;(n=in.read(buf))!=-1;){
                    if((total+=n)>size)throw new IOException();
                    if(automatic && total>=next){
                        if(!auto())throw new IOException();
                        next=total+1024*1024;
                    }
                    out.write(buf,0,n);
                }
                if(total!=size)throw new IOException();
            }
            if(!matches(part,digest)||!UpdateFile.trusted(host,part,tag))throw new IOException();
            store.edit().remove("verified").commit();
            if(!part.renameTo(apk))throw new IOException();
            store.edit().putString("verified",tag).commit();
        }finally{c.disconnect();if(part.exists())part.delete();}
    }
    private static boolean matches(File file,String digest)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){
            byte[] buf=new byte[128*1024];
            for(int n;(n=in.read(buf))!=-1;)sha.update(buf,0,n);
        }
        StringBuilder b=new StringBuilder("sha256:");
        for(byte v:sha.digest())b.append(String.format(java.util.Locale.ROOT,"%02x",v&255));
        return digest.equals(b.toString());
    }
}
