package local.pura;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static local.pura.SetupPolicy.*;

// FIX: a single, private setup flow. No authorization is inferred from opening a screen.
public final class FirstSetup extends Activity {
    private static final String SEEN="setup_seen", SHOW="show";
    private static final String CONTACTS=android.Manifest.permission.READ_CONTACTS;
    private static final String CALLS=android.Manifest.permission.READ_CALL_LOG;
    private static final int CHOOSE=0, RUN=1, RESULT=2, EXPLAIN=3;
    private int show,chosen,phase,pending,waiting;
    private boolean resumed;
    private PuraStyle s;
    private LinearLayout body;
    private TextView status;
    private CheckBox read,remove,play,list;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("single",0);}
    private static SharedPreferences titles(Context c){return c.getSharedPreferences("titles",0);}
    private static boolean granted(Context c,String key){
        return c.checkSelfPermission(key)==PackageManager.PERMISSION_GRANTED;
    }
    private static int grants(Context c){
        int flags=0;
        if(granted(c,CONTACTS))flags|=NAMES;
        if(granted(c,CALLS))flags|=LOG;
        if(JournalPlayback.folder(c)!=null)flags|=FOLDER;
        if(Player.canDelete(c))flags|=WRITE;
        if(RecorderButton.connected)flags|=ACCESS;
        return flags;
    }
    private static int ready(Context c){
        int flags=grants(c);
        if(!titles(c).getBoolean("showContacts",false))flags&=~NAMES;
        if(!titles(c).getBoolean("directions",false))flags&=~LOG;
        if(App.self.enabled())flags|=SERVICE;
        if(JournalPlayback.opted(c))flags|=PLAY;
        if(JournalPlayback.list(c))flags|=LIST;
        return flags;
    }
    static void offer(Home home){
        App app=App.self;
        if(app.busy||app.attached||app.call()||home.isFinishing())return;
        SharedPreferences store=prefs(home);
        int seen=store.getInt(SEEN,-1);
        if((seen&CURRENT)==CURRENT&&seen>=0)return;
        boolean upgrade=true;
        try{
            PackageInfo info=home.getPackageManager().getPackageInfo(home.getPackageName(),0);
            upgrade=info.lastUpdateTime>info.firstInstallTime||store.contains("allow");
        }catch(PackageManager.NameNotFoundException ignored){}
        int missing=SetupPolicy.offer(upgrade,seen,CURRENT,ready(home));
        if(missing==0){store.edit().putInt(SEEN,Math.max(0,seen)|CURRENT).apply();return;}
        home.startActivity(new Intent(home,FirstSetup.class).putExtra(SHOW,missing));
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        s=new PuraStyle(this);
        show=getIntent().getIntExtra(SHOW,CURRENT)&CURRENT;
        SharedPreferences store=prefs(this);
        store.edit().putInt(SEEN,store.getInt(SEEN,0)|CURRENT).apply();
        if(b!=null){
            chosen=b.getInt("chosen");phase=b.getInt("phase");
            pending=b.getInt("pending");waiting=b.getInt("waiting");
        }else{
            // Existing choices are never disabled. Only new installations start with all read options selected.
            chosen=show&~ready(this)&~(WRITE|ACCESS);
            if(!getIntent().hasExtra(SHOW)){
                if(store.contains("allow"))chosen&=~SERVICE;
                if(titles(this).contains("showContacts"))chosen&=~NAMES;
                if(titles(this).contains("directions"))chosen&=~LOG;
                if(store.contains("journal_play"))chosen&=~PLAY;
                if(store.contains("journal_list"))chosen&=~LIST;
            }
        }
        if(phase==RESULT)results();
        else if(phase==EXPLAIN)explain();
        else choices();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putInt("chosen",chosen);b.putInt("phase",phase);
        b.putInt("pending",pending);b.putInt("waiting",waiting);
    }
    private void choices(){
        status=null;
        LinearLayout footer=s.box(false);
        body=SettingsHub.screen(this,s,UiText.t("Мастер настройки"),footer);
        read=remove=play=list=null;
        s.note(body,UiText.t("Отметь нужные функции. Pura запросит доступ по очереди. Любой шаг можно пропустить."));
        int done=ready(this);
        LinearLayout card=s.card(body);
        option(card,SERVICE,done,UiText.t("Подключение службы"),UiText.t("Разрешить подключение к службе с правами ADB. Для запуска нужен Pura Start на доверенном ПК. Получи согласие собеседника. Pura его не предупреждает."));
        option(card,NAMES,done,UiText.t("Имена из контактов"),UiText.t("Показывать имя вместо номера в списке записей."));
        option(card,LOG,done,UiText.t("Журнал вызовов"),UiText.t("Определять входящие и исходящие по номеру, времени и длительности."));
        option(card,FOLDER,done,UiText.t("Папка CallRecord"),UiText.t("Выбери Sounds → CallRecord для списка и плеера. Если папки нет, создай её в Sounds или выбери после первой записи."));
        option(card,WRITE,done,UiText.t("Удаление записей"),UiText.t("Доступ на изменение файлов в CallRecord. Удаление всегда с подтверждением."));
        option(card,PLAY,done,UiText.t("Плеер из журнала вызовов"),UiText.t("Открывать нужный разговор по кнопке ▶."));
        option(card,LIST,done,UiText.t("Список из меню «Вызовы»"),UiText.t("Открывать записи Pura через четыре точки."));
        if((show&(PLAY|LIST|ACCESS))!=0)
            s.note(body,UiText.t("Оба перехода требуют чтения CallRecord и службы «Pura · Переходы из вызовов» в специальных возможностях. Служба проверяет окно «Диктофона» и нажимает «Назад» для перехода. Текст не читает."));
        s.pill(footer,UiText.t("Начать настройку"),v->begin());
        link(footer,UiText.t("Пропустить"),this::finish);
    }
    private void option(LinearLayout card,int bit,int done,String name,String hint){
        if((show&bit)==0)return;
        if(card.getChildCount()>0)s.divider(card,0);
        boolean complete=(done&bit)!=0;
        CheckBox check=new CheckBox(this);
        check.setText(name);check.setTextSize(16);check.setTextColor(s.c.ink);
        check.setMinHeight(s.dp(44));check.setSaveEnabled(false);
        check.setChecked(complete||(chosen&bit)!=0);check.setEnabled(!complete);
        if(bit==FOLDER)read=check;
        if(bit==WRITE)remove=check;
        if(bit==PLAY)play=check;
        if(bit==LIST)list=check;
        card.addView(check,-1,-2);
        TextView detail=s.text(card,complete?UiText.t("Уже настроено"):hint,14,s.c.sub);
        detail.setPadding(s.dp(32),0,0,s.dp(10));
        check.setOnCheckedChangeListener((v,on)->{
            chosen=on?chosen|bit:chosen&~bit;
            // FIX: never request a folder the owner explicitly deselected.
            if(on&&(bit&(WRITE|PLAY|LIST))!=0&&read!=null)read.setChecked(true);
            if(!on&&bit==FOLDER){
                for(CheckBox other:new CheckBox[]{remove,play,list})
                    if(other!=null&&other.isEnabled())other.setChecked(false);
            }
        });
        if(!complete)detail.setOnClickListener(v->check.performClick());
    }
    private void link(LinearLayout parent,String text,Runnable action){
        TextView t=s.text(parent,text,16,s.c.accent);
        t.setGravity(Gravity.CENTER);t.setMinHeight(s.dp(48));s.press(t);t.setOnClickListener(v->action.run());
    }
    private boolean busy(){App a=App.self;return a.busy||a.attached||a.call();}
    private void begin(){
        if(phase!=CHOOSE)return;
        if(busy()){App.self.notice(UiText.t("Дождись завершения вызова"));return;}
        phase=RUN;
        if((chosen&SERVICE)!=0&&!App.self.enabled())App.self.allow(true);
        if((chosen&PLAY)!=0)JournalPlayback.enable(this,true);
        if((chosen&LIST)!=0)JournalPlayback.enableList(this,true);
        int access=grants(this);
        activate(chosen&access);
        pending=steps(chosen,access);
        if((ready(this)&show&(PLAY|LIST))!=0&&(access&ACCESS)==0)pending|=ACCESS;
        advance();
    }
    private void activate(int flags){
        if((flags&NAMES)!=0)titles(this).edit().putBoolean("showContacts",true).apply();
        if((flags&LOG)!=0)titles(this).edit().putBoolean("directions",true).apply();
    }
    private void advance(){
        if(phase!=RUN||!resumed||waiting!=0||isFinishing()||isDestroyed())return;
        if(busy()){results();return;}
        if(pending==0){results();return;}
        int step=Integer.lowestOneBit(pending);
        // Ask for the folder before opening system accessibility settings, even with write selected.
        if((pending&WRITE)!=0&&step==ACCESS)step=WRITE;
        pending&=~step;
        if((grants(this)&step)!=0){activate(step);advance();return;}
        if(step==ACCESS){explain();return;}
        waiting=step;
        try{
            if(step==LOG||step==NAMES)requestPermissions(new String[]{step==LOG?CALLS:CONTACTS},step);
            else startActivityForResult(Player.folderIntent(step==WRITE),step);
        }catch(RuntimeException e){waiting=0;App.self.notice(UiText.t("Android не открыл запрос доступа"));advance();}
    }
    // FIX: explain the two actions before leaving Pura. Never toggle system services programmatically.
    private void explain(){
        phase=EXPLAIN;
        body=SettingsHub.screen(this,s,UiText.t("Специальные возможности"));
        s.note(body,UiText.t("Для переходов открой «Установленные службы» или «Загруженные приложения». Включи «Pura · Переходы из вызовов» и вернись назад."));
        s.note(body,UiText.t("Служба работает только с окном «Диктофона». Она проверяет его структуру и нажимает «Назад», чтобы открыть список или плеер Pura. Для самой записи звонков этот доступ не требуется."));
        s.pill(body,UiText.t("Открыть специальные возможности"),v->{
            if(waiting!=0||phase!=EXPLAIN)return;
            if(busy()){results();return;}
            phase=RUN;
            waiting=ACCESS;
            try{startActivityForResult(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),ACCESS);}
            catch(RuntimeException e){waiting=0;App.self.notice(UiText.t("Открой специальные возможности в настройках"));advance();}
        });
        link(body,UiText.t("Пропустить"),this::results);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(waiting!=code||(code!=NAMES&&code!=LOG))return;
        if(results.length==1&&results[0]==PackageManager.PERMISSION_GRANTED)activate(grants(this)&code);
        waiting=0;advance();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(waiting==0||waiting!=code)return;
        if((code==FOLDER||code==WRITE)&&result==RESULT_OK&&data!=null)Player.retainFolder(this,data,code==WRITE);
        waiting=0;advance();
    }
    private void results(){
        phase=RESULT;
        LinearLayout footer=s.box(false);
        body=SettingsHub.screen(this,s,UiText.t("Результат настройки"),footer);
        status=s.note(body,"");status.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout card=s.card(body);
        if(!App.self.permission())s.action(card,UiText.t("Запуск через USB"),"usb",v->Home.instructions(this));
        s.action(card,UiText.t("Диспетчер запуска Huawei"),"tune",v->SettingsHub.powerHelp(this));
        s.action(card,UiText.t("Автозапуск по Wi-Fi"),"again",v->startActivity(new Intent(this,WifiSetup.class)));
        s.action(card,UiText.t("Настройки записи"),"calls",v->startActivity(new Intent(this,RecordingSettings.class)));
        s.note(body,UiText.t("Для работы в фоне в Диспетчере запуска включи ручное управление и все три переключателя. Автозапуск по Wi-Fi настраивается отдельно через Pura Start."));
        s.pill(footer,UiText.t("Готово"),v->finish());
        link(footer,UiText.t("Повторить выбор"),()->{phase=CHOOSE;chosen&=~ready(this);choices();});
        updateStatus();
    }
    private void updateStatus(){
        if(status==null)return;
        int flags=ready(this);
        boolean routes=(flags&(PLAY|LIST))!=0;
        String text=App.self.permission()?UiText.t("Готово к записи"):(flags&SERVICE)==0?UiText.t("Подключение не разрешено"):UiText.t("Для записи запусти Pura Start на ПК");
        text+=UiText.t("\n\nИмена из контактов · ")+((flags&NAMES)!=0?UiText.t("включены"):UiText.t("выключены"));
        text+=UiText.t("\nНаправление звонков · ")+((flags&LOG)!=0?UiText.t("включено"):UiText.t("выключено"));
        text+="\nCallRecord · "+((flags&WRITE)!=0?UiText.t("чтение и удаление"):(flags&FOLDER)!=0?UiText.t("только чтение"):UiText.t("папка не выбрана"));
        text+=UiText.t("\nПереходы · ")+(!routes?UiText.t("выключены"):(flags&ACCESS)==0?UiText.t("нужны специальные возможности"):
            (flags&FOLDER)==0?UiText.t("нужен доступ к папке"):JournalPlayback.available(App.self)?UiText.t("готовы"):UiText.t("ожидают службу записи"));
        if(routes&&(flags&ACCESS)==0&&(flags&FOLDER)==0)text+=UiText.t(" и доступ к папке");
        status.setText(text);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(phase==RUN)advance();
        if(phase==RESULT){updateStatus();status.postDelayed(refresh,800);}
    }
    private final Runnable refresh=()->{if(resumed&&phase==RESULT&&!isDestroyed())updateStatus();};
    @Override protected void onPause(){
        resumed=false;if(status!=null)status.removeCallbacks(refresh);super.onPause();
    }
}
