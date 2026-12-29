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
    private TextView mode,wifi,stop,record,summary,permission,folder,ready;
    private Switch journal,library;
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
        if(getIntent().getBooleanExtra("transitions",false)){transitions();return;}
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
        summary=description(other,s.action(other,"Переходы из вызовов","history",v->
            startActivity(new Intent(this,SettingsHub.class).putExtra("transitions",true))));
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
        if(journal!=null){journalStatus();return;}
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
    // FIX: the accessibility component and both preference keys survive upgrades.
    private void transitions(){
        LinearLayout page=screen(this,s,"Переходы из вызовов");
        LinearLayout choices=s.card(page);
        journal=option(choices,"Плеер из журнала вызовов",
            "Нажми ▶ у звонка. Если запись найдена точно, она продолжит играть в Pura.");
        s.divider(choices,0);
        library=option(choices,"Список из меню «Вызовы»",
            "Четыре точки → «Записи разговоров». Вместо пустого списка откроются «Мои записи» без звука.");
        ready=s.note(page,"");
        LinearLayout access=s.card(page);
        permission=description(access,s.action(access,"Специальные возможности","tune",v->{
            try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
            catch(RuntimeException e){App.self.notice("Открой специальные возможности в настройках");}
        }));
        s.divider(access,36);
        folder=description(access,s.action(access,"Папка CallRecord","history",v->
            startActivity(new Intent(this,Player.class).putExtra("manageAccess",true))));
        // FIX: Huawei decides whether to show Play before Pura receives any playback request.
        s.note(page,"Значок ▶ показывает Huawei. Если контакт сохранён с +7, при наборе через 8 значка может не быть. Для следующего звонка набери номер с +7. Уже сделанную запись ищи в Pura → Мои записи.");
        TextView why=s.note(page,"Зачем нужен доступ");
        why.setTypeface(Typeface.DEFAULT_BOLD);why.setTextColor(s.c.ink);
        s.note(page,"Huawei сначала открывает «Диктофон». Служба проверяет структуру его окна, нажимает стрелку «Назад» и открывает Pura. Она не читает текст и не выполняет жестов.");
        s.note(page,"На пустом экране «Вызовы» может остаться кнопка ручного перехода. Чтобы убрать и её, отключи службу в специальных возможностях. Для записи звонков этот доступ не нужен.");
    }
    private Switch option(LinearLayout card,String title,String hint){
        Switch sw=new Switch(this);
        sw.setText(title);sw.setTextSize(17);sw.setTextColor(s.c.ink);
        sw.setMinHeight(dp(48));sw.setSwitchPadding(dp(12));sw.setShowText(false);
        sw.setPadding(0,dp(9),0,dp(2));card.addView(sw,-1,-2);
        TextView help=s.text(card,hint,14,s.c.sub);help.setPadding(0,0,dp(12),dp(13));
        help.setOnClickListener(v->sw.performClick());
        sw.setOnClickListener(v->{
            if(sw==journal)JournalPlayback.enable(this,sw.isChecked());
            else JournalPlayback.enableList(this,sw.isChecked());
            journalStatus();
        });
        return sw;
    }
    private void journalStatus(){
        boolean play=JournalPlayback.opted(this),list=JournalPlayback.list(this);
        String modes=play&&list?"Плеер и список":play?"Только плеер":list?"Только список":"Переходы выключены";
        boolean connected=RecorderButton.connected,read=JournalPlayback.folder(this)!=null;
        String next=!play&&!list?"":!connected?"Включи службу в специальных возможностях":
            !read?"Разреши чтение папки CallRecord":!JournalPlayback.available(App.self)?
            (App.self.call()||App.self.attached?"Дождись завершения вызова":"Проверь службу записи в Pura"):"";
        if(summary!=null){summary.setText(next.isEmpty()?modes:modes+" · "+next);return;}
        journal.setChecked(play);library.setChecked(list);
        permission.setText(connected?"Служба Pura подключена":"Включи «Pura · Переходы из вызовов»");
        folder.setText(read?"Чтение разрешено":"Выбери Sounds → CallRecord. Достаточно чтения");
        ready.setText(!next.isEmpty()?next:play||list?"Переходы готовы":"Можно включить один переход или оба");
        ready.setTextColor(!next.isEmpty()?s.c.accent:s.c.sub);
    }
}
