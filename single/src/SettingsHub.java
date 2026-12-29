package local.pura;
import android.app.Activity;
import android.os.*;
import android.content.*;
import android.view.*;
import android.graphics.*;
import android.widget.*;

// FIX: keep phone settings and the player as their own destinations, with one entry for all preferences.
public final class SettingsHub extends Activity {
    private PuraStyle s;
    private TextView mode,wifi,stop,record,journal,library;
    private Updates updates;
    private int dp(int d){return s.dp(d);}
    static LinearLayout screen(Activity owner,PuraStyle s,String title){
        LinearLayout root=s.box(false);root.setBackgroundColor(s.c.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets m=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(m.left+s.dp(16),m.top+s.dp(6),m.right+s.dp(16),m.bottom);return in;
        });
        owner.setContentView(root);s.header(root,title,true);
        ScrollView scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=s.box(false);list.setPadding(0,0,0,s.dp(22));scroll.addView(list);return list;
    }
    private TextView description(LinearLayout card,TextView row){
        row.setMinHeight(dp(38));row.setPadding(0,dp(12),0,dp(2));
        TextView hint=s.text(card,"",14,s.c.sub);hint.setPadding(dp(36),0,0,dp(12));
        hint.setOnClickListener(v->{if(row.isEnabled())row.performClick();});return hint;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);s=new PuraStyle(this);
        LinearLayout list=screen(this,s,"Настройки");
        LinearLayout calls=s.card(list);
        record=s.action(calls,"Настройки записи","calls",v->startActivity(new Intent(this,RecordingSettings.class)));
        mode=description(calls,record);
        s.divider(calls,36);
        s.action(calls,"Доступ к записям и контактам","history",v->
            startActivity(new Intent(this,Player.class).putExtra("manageAccess",true)));
        s.note(list,"Файлы → Внутренняя память → Sounds → CallRecord. В имени файла может быть номер.");
        LinearLayout service=s.card(list);
        wifi=description(service,s.action(service,"Автозапуск по Wi-Fi","again",v->startActivity(new Intent(this,WifiSetup.class))));
        s.divider(service,36);
        s.action(service,"Диспетчер запуска Huawei","tune",v->powerHelp());
        s.divider(service,36);
        s.action(service,"Команда запуска","usb",v->Home.instructions(this));
        LinearLayout other=s.card(list);
        journal=description(other,s.action(other,"Плеер из журнала вызовов","history",v->journalHelp()));
        s.divider(other,36);
        library=description(other,s.action(other,"Список из меню «Вызовы»","calls",v->libraryHelp()));
        s.divider(other,36);
        s.action(other,"Кнопка в «Диктофоне»","history",v->recorderHelp());
        s.divider(other,36);
        s.action(other,"Добавить в шторку","tiles",v->addTile());
        s.divider(other,36);
        // Обновления доступны здесь, ежедневная проверка также работает с главной.
        updates=new Updates(this,s,other);
        stop=s.action(s.card(list),"Отключить службу",null,v->{
            App a=App.self;
            if(a.attached||a.busy||a.call())return;
            a.allow(false);if(!a.enabled())finish();
        });
        stop.setTextColor(s.c.danger);stop.setCompoundDrawables(null,null,null,null);
    }
    @Override protected void onResume(){
        super.onResume();App a=App.self;
        record.setEnabled(!a.attached&&!a.busy&&!a.call());
        mode.setText(a.mode().label+(a.mode()==RecordingRules.Mode.SELECTED?" · "+a.selected().size():""));
        wifi.setText(WifiRecovery.summary(a));
        journalStatus();
        stop.setVisibility(a.enabled()?View.VISIBLE:View.GONE);
        stop.setEnabled(record.isEnabled());updates.onResume();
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
    private void powerHelp(){
        new android.app.AlertDialog.Builder(this).setTitle("Ручное управление запуском")
            .setMessage("1. Открой Настройки → Приложения → Диспетчер запуска. Если пункта нет, найди «Запуск приложений» в поиске настроек.\n\n2. Найди Pura Запись и выключи автоматическое управление только для неё.\n\n3. В ручном управлении включи «Автозапуск», «Косвенный запуск» и «Работа в фоновом режиме». Подтверди выбор.\n\nЭто помогает сохранить связь в фоне. Если восстановление по Wi-Fi недоступно, запусти Pura Start через USB.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Открыть настройки",(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                catch(RuntimeException e){App.self.notice("Открой системные настройки вручную");}
            }).show();
    }
    private void journalStatus(){
        String active=JournalPlayback.folder(this)==null?"Выбери папку CallRecord":
            !RecorderButton.connected?"Включи службу в специальных возможностях":
            !JournalPlayback.available(App.self)?"Ожидание службы Pura":"Включён";
        journal.setText(JournalPlayback.opted(this)?active:"Выключен");
        library.setText(JournalPlayback.list(this)?active:"Выключен");
    }
    private void libraryHelp(){
        boolean on=JournalPlayback.list(this);
        new android.app.AlertDialog.Builder(this).setTitle("Список из меню «Вызовы»")
            .setMessage("При выборе «Вызовы» → четыре точки → «Записи разговоров» Pura проверит, что открыт пустой список и нет звука. Служба «Pura · Кнопка в Диктофоне» нажмёт стрелку «Назад» и откроет «Мои записи» без воспроизведения. Если переход не распознан, останется обычная кнопка.\n\nДля отдельного звонка есть независимая настройка «Плеер из журнала вызовов».")
            .setNegativeButton("Отмена",null)
            .setPositiveButton(on?"Выключить":"Включить",(d,w)->{
                JournalPlayback.enableList(this,!on);
                journalStatus();
                if(!on)setupJournal();
            }).setNeutralButton(on?"Проверить":null,(d,w)->setupJournal()).show();
    }
    private void journalHelp(){
        boolean on=JournalPlayback.opted(this);
        new android.app.AlertDialog.Builder(this).setTitle("Плеер из журнала вызовов")
            .setMessage("При нажатии ▶ в журнале Pura проверит окно «Диктофона» и активную запись в папке CallRecord. При точном совпадении служба нажмёт стрелку «Назад» в «Диктофоне» и откроет эту запись в «Моих записях». Первые секунды могут прозвучать в Huawei.\n\nНужны служба Pura, доступ на чтение папки и «Pura · Кнопка в Диктофоне» в специальных возможностях. Служба проверяет структуру окна без чтения текста. Имя файла и позиция нужны только для перехода.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton(on?"Выключить":"Включить",(d,w)->{
                JournalPlayback.enable(this,!on);
                journalStatus();
                if(!on)setupJournal();
            })
            .setNeutralButton(on?"Проверить":null,(d,w)->setupJournal()).show();
    }
    private void setupJournal(){
        if(JournalPlayback.folder(this)==null){
            startActivity(new Intent(this,Player.class).putExtra("manageAccess",true));return;
        }
        if(!RecorderButton.connected){recorderHelp();return;}
        App.self.notice(JournalPlayback.available(App.self)?"Настройка сохранена":"Проверь службу Pura после разговора");
    }
    private void recorderHelp(){
        new android.app.AlertDialog.Builder(this).setTitle("Кнопка в «Диктофоне»")
            .setMessage("Необязательно. На пустом экране «Вызовы» появится кнопка «Закрыть и открыть в Pura». Одним нажатием ты закроешь пустое окно стрелкой «Назад» и откроешь свои записи без воспроизведения. Пока играет звук, кнопка недоступна. Для автоматических переходов отдельно включи плеер или список в настройках Pura.\n\nДля этого нужно вручную включить «Pura · Кнопка в Диктофоне» в специальных возможностях. Система даёт службе доступ к интерфейсу. Pura проверяет только структуру экрана диктофона, не читает текст и не выполняет жестов.\n\nОтключить можно там же. Если система ограничивает доступ, используй плитку в шторке.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Спец. возможности",(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
                catch(RuntimeException e){App.self.notice("Открой специальные возможности в настройках");}
            }).show();
    }
}
