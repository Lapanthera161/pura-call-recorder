package local.pura;
import android.app.Activity;
import android.os.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;

import android.view.*;
import android.content.*;

public class Home extends Activity {
    private PuraStyle s;
    private TextView state,stepText,subtitle,modeHint,settings,off,command;
    private Button connect;
    private Updates updates;
    private int dp(int d){return s.dp(d);}
    private static final String LIBRARY="local.pura.OPEN_LIBRARY";
    private static final String LATEST="local.pura.OPEN_LATEST";
    private void library(boolean latest){
        startActivity(new android.content.Intent(this,Player.class).putExtra("latest",latest));
    }
    private void shortcut(){
        try{
            android.content.pm.ShortcutManager sm=getSystemService(android.content.pm.ShortcutManager.class);
            // FIX: fast path to a working player, never auto-start sound.
            if(sm.getDynamicShortcuts().stream().noneMatch(s->"latest".equals(s.getId()))){
                sm.pushDynamicShortcut(new android.content.pm.ShortcutInfo.Builder(this,"latest")
                    .setShortLabel("Последняя запись").setRank(0)
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this,android.R.drawable.ic_media_play))
                    .setIntent(new android.content.Intent(this,Home.class).setAction(LATEST)).build());
            }
            if(sm.getDynamicShortcuts().stream().noneMatch(s->"calls".equals(s.getId()))){
                sm.pushDynamicShortcut(new android.content.pm.ShortcutInfo.Builder(this,"calls")
                    .setShortLabel("Записи звонков")
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this,android.R.drawable.ic_media_play))
                    .setIntent(new android.content.Intent(this,Home.class).setAction(LIBRARY)).build());
            }
        }catch(RuntimeException ignored){}
    }
    // FIX: accept only a user-selected number. Never open external paths or start audio.
    private void handleShortcut(Intent i){
        if(i==null)return;
        String action=i.getAction();
        if(LIBRARY.equals(action)||LATEST.equals(action)){
            setIntent(new Intent(this,Home.class));
            library(LATEST.equals(action));
        }else if(Intent.ACTION_SEND.equals(action)||Intent.ACTION_PROCESS_TEXT.equals(action)){
            setIntent(new Intent(this,Home.class));
            String n="";
            try{
                CharSequence raw=i.getCharSequenceExtra(Intent.ACTION_SEND.equals(action)?Intent.EXTRA_TEXT:Intent.EXTRA_PROCESS_TEXT);
                if("text/plain".equals(i.getType())&&raw!=null&&raw.length()<=70)n=Tracks.caller(raw.toString());
            }catch(RuntimeException invalid){/* malformed share */}
            if(n.isEmpty())App.self.notice("Выбери один номер телефона для поиска");
            else startActivity(new Intent(this,Player.class).putExtra("caller",n));
            finish();
        }
    }
    private void addTile(){
        String manual="Открой изменение значков в панели управления и найди «Записи разговоров»";
        try{
            getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                new ComponentName(this,JournalTile.class),"Записи разговоров",
                android.graphics.drawable.Icon.createWithResource(this,getResources().getIdentifier("pura_calls","drawable",getPackageName())),
                getMainExecutor(),result->{
                    if(result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)App.self.notice("Значок добавлен");
                    else if(result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)App.self.notice("Значок уже добавлен");
                    else if(result<0||result>=1000)App.self.notice(manual);
                });
        }catch(RuntimeException unsupported){App.self.notice(manual);}
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);handleShortcut(i);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        s=new PuraStyle(this);
        LinearLayout root=s.box(false);root.setGravity(Gravity.TOP);root.setBackgroundColor(s.c.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets m=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(m.left+dp(16),m.top+dp(6),m.right+dp(16),m.bottom);return in;
        });
        setContentView(root);
        s.header(root,"Pura Запись",false);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout l=s.box(false);l.setPadding(0,0,0,dp(22));scroll.addView(l);
        LinearLayout status=s.card(l);
        status.setPadding(dp(16),dp(16),dp(16),dp(14));
        LinearLayout top=s.box(true);status.addView(top,-1,-2);
        ImageView wave=s.image(top,"calls",42);wave.setPadding(dp(8),dp(8),dp(8),dp(8));
        wave.setColorFilter(s.c.onAction);wave.setBackground(s.shape(s.c.action,22));
        LinearLayout titles=s.box(false);titles.setPadding(dp(12),0,0,0);top.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        state=s.text(titles,"Проверка службы",19,s.c.ink);state.setTypeface(Typeface.DEFAULT_BOLD);
        subtitle=s.text(titles,"",14,s.c.sub);subtitle.setPadding(0,dp(3),0,0);
        stepText=s.text(status,"",15,s.c.sub);stepText.setPadding(0,dp(12),0,0);
        connect=s.pill(status,"Разрешить подключение",v->action());
        LinearLayout records=s.card(l);
        s.action(records,"Мои записи","history",v->library(false));
        s.divider(records,36);
        s.action(records,"Последняя запись","calls",v->library(true));
        s.divider(records,36);
        settings=s.action(records,"Настройки записи","tune",v->startActivity(new Intent(this,RecordingSettings.class)));
        settings.setMinHeight(dp(44));settings.setPadding(0,dp(12),0,dp(2));
        modeHint=s.text(records,"",14,s.c.sub);modeHint.setPadding(dp(36),0,0,dp(12));
        modeHint.setOnClickListener(v->{if(settings.isEnabled())settings.performClick();});
        s.note(l,"Файлы → Внутренняя память → Sounds → CallRecord. Папку создаёт служба при первой попытке записи. Имя файла может содержать номер.");
        LinearLayout help=s.card(l);
        s.action(help,"Диагностика","details",v->startActivity(new Intent(this,DiagnosticsActivity.class)));
        s.divider(help,36);
        s.action(help,"Добавить в шторку","tiles",v->addTile());
        command=s.action(help,"Команда запуска","usb",v->instructions());
        off=s.action(help,"Отключить службу",null,v->{
            if(!App.self.attached&&!App.self.busy&&!App.self.call()){App.self.allow(false);update();}
        });
        off.setTextColor(s.c.danger);off.setCompoundDrawables(null,null,null,null);
        // FIX: explain EMUI background control separately from activating the audio worker.
        LinearLayout huawei=s.card(l);
        s.action(huawei,"Автозапуск и энергосбережение","tune",v->powerHelp());
        s.divider(huawei,36);
        s.action(huawei,"Кнопка в «Диктофоне»","history",v->recorderHelp());
        s.divider(huawei,36);
        updates=new Updates(this,s,huawei);
        s.note(l,"После перезагрузки запусти Pura Start на доверенном компьютере через USB. Затем кабель можно отсоединить.");
        TextView version=s.note(l,"Pura Запись  "+Session.NAME);version.setGravity(Gravity.CENTER);
        shortcut();
        if(b==null)handleShortcut(getIntent());
    }
    // FIX: show a fixed activation command but never run arbitrary commands on the phone.
    static final String CMD="adb -d shell 'p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); test -f \"$p\" || exit 1; CLASSPATH=\"$p\" nohup app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &'";
    private void powerHelp(){
        new android.app.AlertDialog.Builder(this).setTitle("Ручное управление запуском")
            .setMessage("1. Открой Настройки → Приложения → Диспетчер запуска. Если пункта нет, найди «Запуск приложений» в поиске настроек.\n\n2. Найди Pura Запись и выключи автоматическое управление только для неё.\n\n3. В ручном управлении включи «Автозапуск», «Косвенный запуск» и «Работа в фоновом режиме». Подтверди выбор.\n\nЭто помогает сохранить связь в фоне. После перезагрузки снова запусти Pura Start через USB.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Открыть настройки",(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                catch(RuntimeException e){App.self.notice("Открой системные настройки вручную");}
            }).show();
    }
    private void recorderHelp(){
        new android.app.AlertDialog.Builder(this).setTitle("Кнопка в «Диктофоне»")
            .setMessage("Необязательно. На пустом экране «Вызовы» появится кнопка «Закрыть и открыть в Pura». Одним нажатием ты закроешь пустое окно стрелкой «Назад» и откроешь свои записи без воспроизведения. Пока играет звук, кнопка недоступна.\n\nДля этого нужно вручную включить «Pura · Кнопка в Диктофоне» в специальных возможностях. Система даёт службе доступ к интерфейсу. Pura проверяет только структуру экрана диктофона, не читает текст и не выполняет жестов.\n\nОтключить можно там же. Если система ограничивает доступ, используй плитку в шторке.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Спец. возможности",(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
                catch(RuntimeException e){App.self.notice("Открой специальные возможности в настройках");}
            }).show();
    }
    void instructions(){
        TextView t=new TextView(this);t.setTextIsSelectable(true);
        t.setPadding(dp(22),dp(10),dp(22),0);
        t.setText("Подключи только этот телефон к доверенному ПК и подтверди отладку по USB. В Windows открой Pura Start. Если используешь Android Platform Tools вручную, выполни в PowerShell команду ниже.\n\n"+CMD+"\n\nПеред отключением проверь статус «Готово к записи». Не подтверждай отладку на чужих устройствах.");
        ScrollView scroll=new ScrollView(this);scroll.addView(t);
        new android.app.AlertDialog.Builder(this).setTitle("Запуск через USB").setView(scroll)
            .setPositiveButton("Закрыть",null).setNeutralButton("Скопировать команду",(d,w)->
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Pura",CMD))).show();
    }
    void action(){
        App a=App.self;
        if(a.enabled()){a.connect();instructions();return;}
        new android.app.AlertDialog.Builder(this).setTitle("Подключать службу записи?")
            .setMessage("Служба получает права ADB после запуска с доверенного компьютера. Во время обычного звонка кнопка «Запись» сохранит оба голоса в Sounds/CallRecord. Заранее получи согласие собеседника. Pura не предупреждает его автоматически.")
            .setNegativeButton("Отмена",null).setPositiveButton("Разрешить",(d,w)->{
                a.allow(true);update();
            }).show();
    }
    void update(){
        App a=App.self;boolean live=a.permission();
        state.setText(live?"Готово к записи":a.enabled()?"Нужен запуск службы":"Настройка записи");
        boolean auto=a.mode()!=RecordingRules.Mode.MANUAL&&!a.paused();
        modeHint.setText(a.mode().label+(a.mode()==RecordingRules.Mode.SELECTED?" · "+a.selected().size():""));
        subtitle.setText((a.paused()?"Автозапись приостановлена":auto?"Автозапись включена":"Ручная запись")+(a.attached?" · Звонилка подключена":""));
        stepText.setText(live&&a.paused()?"Нет доступа к контактам. Открой настройки записи или записывай вручную.":live?(auto?"После ответа проверь таймер. Для остановки нажми «Запись».":"С согласия собеседника нажми «Запись» после ответа. Для остановки нажми ещё раз."):a.enabled()?
            "Запусти Pura Start по USB. События связи смотри в разделе «Диагностика».":"Разреши подключение встроенной службы. Затем запусти её с компьютера.");
        connect.setVisibility(live?android.view.View.GONE:android.view.View.VISIBLE);
        connect.setText(a.enabled()?"Как запустить":"Разрешить подключение");
        command.setVisibility(live?android.view.View.VISIBLE:android.view.View.GONE);
        off.setVisibility(a.enabled()?android.view.View.VISIBLE:android.view.View.GONE);
        boolean idle=!a.busy&&!a.attached&&!a.call();
        settings.setEnabled(idle);
        off.setEnabled(idle);connect.setEnabled(idle);
    }
    private final Runnable refresh=new Runnable(){public void run(){update();state.postDelayed(this,1500);}};
    @Override protected void onResume(){super.onResume();App.self.connect();refresh.run();updates.onResume();}
    @Override protected void onPause(){state.removeCallbacks(refresh);super.onPause();}
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("PuraSingle enabled="+App.self.enabled()+" live="+App.self.permission()+" recording="+App.self.busy+" auto="+(App.self.mode()!=RecordingRules.Mode.MANUAL)+" mode="+App.self.mode()+" "+App.self.diagnostic+" updates="+Updates.status());
    }
}
