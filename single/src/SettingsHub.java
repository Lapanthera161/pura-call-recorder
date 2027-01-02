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
    private TextView voiceStatus,mode,wifi,record,summary,permission,folder,ready;
    private Switch journal,library;
    private int dp(int d){return s.dp(d);}
    static LinearLayout screen(Activity owner,PuraStyle s,String title){
        return screen(owner,s,title,null);
    }
    static LinearLayout screen(Activity owner,PuraStyle s,String title,LinearLayout footer){
        LinearLayout root=s.box(false);root.setBackgroundColor(s.c.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets m=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(m.left+s.dp(16),m.top+s.dp(6),m.right+s.dp(16),m.bottom);return in;
        });
        owner.setContentView(root);s.header(root,title,true);
        ScrollView scroll=new ScrollView(owner);scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(footer!=null)root.addView(footer,-1,-2);
        LinearLayout list=s.box(false);list.setPadding(0,0,0,s.dp(22));scroll.addView(list);return list;
    }
    private TextView description(LinearLayout card,TextView row){
        row.setMinHeight(dp(38));row.setPadding(0,dp(12),0,dp(2));
        TextView hint=s.text(card,"",14,s.c.sub);hint.setPadding(dp(36),0,0,dp(12));
        hint.setOnClickListener(v->{if(row.isEnabled())row.performClick();});return hint;
    }
    // FIX: let Android persist the app override and recreate visible screens. Empty = system.
    private int languageIndex(){
        LocaleList chosen=getSystemService(android.app.LocaleManager.class).getApplicationLocales();
        return chosen.isEmpty()?0:"ru".equals(chosen.get(0).getLanguage())?1:2;
    }
    private String[] languages(){return new String[]{UiText.t("Как в системе"),"Русский","English"};}
    private void chooseLanguage(){
        int current=languageIndex();
        new android.app.AlertDialog.Builder(this).setTitle(UiText.t("Язык"))
            .setSingleChoiceItems(languages(),current,(dialog,index)->{
                dialog.dismiss();
                if(index==current)return;
                try{
                    LocaleList chosen=index==0?LocaleList.getEmptyLocaleList():
                        LocaleList.forLanguageTags(index==1?"ru":"en");
                    getSystemService(android.app.LocaleManager.class).setApplicationLocales(chosen);
                }catch(RuntimeException unavailable){
                    App.self.notice(UiText.t("Не удалось изменить язык. Открой настройки приложения в Android."));
                }
            }).setNegativeButton(UiText.t("Отмена"),null).show();
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);s=new PuraStyle(this);
        if(getIntent().getBooleanExtra("transitions",false)){transitions();return;}
        LinearLayout list=screen(this,s,UiText.t("Настройки"));
        LinearLayout language=s.card(list);
        description(language,s.action(language,UiText.t("Язык"),"globe",v->chooseLanguage()))
            .setText(languages()[languageIndex()]);
        LinearLayout calls=s.card(list);
        record=s.action(calls,UiText.t("Настройки записи"),"calls",v->startActivity(new Intent(this,RecordingSettings.class)));
        mode=description(calls,record);
        s.divider(calls,36);
        // FIX: one profile entry, including when returning from creating or removing a sample.
        TextView voice=s.action(calls,UiText.t("Мой голос"),"mic",v->startActivity(new Intent(this,VoiceSetup.class)));
        voice.getCompoundDrawablesRelative()[0].setTint(s.c.accent);
        voice.setTypeface(Typeface.DEFAULT_BOLD);
        voiceStatus=description(calls,voice);
        s.divider(calls,36);
        s.action(calls,UiText.t("Доступ к записям и контактам"),"history",v->
            startActivity(new Intent(this,Player.class).putExtra("manageAccess",true)));
        s.note(list,UiText.t("Файлы → Внутренняя память → Sounds → CallRecord. В имени файла может быть номер."));
        LinearLayout service=s.card(list);
        wifi=description(service,s.action(service,UiText.t("Автозапуск по Wi-Fi"),"again",v->startActivity(new Intent(this,WifiSetup.class))));
        s.divider(service,36);
        s.action(service,UiText.t("Диспетчер запуска Huawei"),"tune",v->powerHelp());
        s.divider(service,36);
        s.action(service,UiText.t("Команда запуска"),"usb",v->Home.instructions(this));
        LinearLayout other=s.card(list);
        summary=description(other,s.action(other,UiText.t("Переходы из вызовов"),"history",v->
            startActivity(new Intent(this,SettingsHub.class).putExtra("transitions",true))));
        s.divider(other,36);
        s.action(other,UiText.t("Добавить в шторку"),"tiles",v->addTile());
        s.divider(other,36);
        s.action(other,UiText.t("Мастер настройки"),"tune",v->startActivity(new Intent(this,FirstSetup.class)));
    }
    @Override protected void onResume(){
        super.onResume();App a=App.self;
        if(journal!=null){journalStatus();return;}
        voiceStatus.setText(new SpeechStore(this).exists()?UiText.t("Образец сохранён"):UiText.t("Настроить распознавание"));
        record.setEnabled(!a.attached&&!a.busy&&!a.call());
        mode.setText(a.mode().label()+(a.mode()==RecordingRules.Mode.SELECTED?" · "+a.selected().size():""));
        wifi.setText(WifiRecovery.summary(a));
        journalStatus();
    }
    private void addTile(){
        String manual=UiText.t("Открой изменение значков в панели управления и найди «Записи разговоров»");
        try{
            getSystemService(android.app.StatusBarManager.class).requestAddTileService(
                new ComponentName(this,JournalTile.class),UiText.t("Записи разговоров"),
                android.graphics.drawable.Icon.createWithResource(this,getResources().getIdentifier("pura_calls","drawable",getPackageName())),
                getMainExecutor(),result->{
                    if(result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)App.self.notice(UiText.t("Значок добавлен"));
                    else if(result==android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)App.self.notice(UiText.t("Значок уже добавлен"));
                    else if(result<0||result>=1000)App.self.notice(manual);
                });
        }catch(RuntimeException unsupported){App.self.notice(manual);}
    }
    // FIX: on devices where Details is system-only, Settings is still available.
    static boolean openAccess(Activity host,int request){
        String component=new ComponentName(host,RecorderButton.class).flattenToString();
        Intent details=new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME,component);
        Intent list=new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key",component);
        for(Intent i:new Intent[]{details,list}){
            try{
                android.content.pm.ResolveInfo best=host.getPackageManager().resolveActivity(i,
                    android.content.pm.PackageManager.MATCH_SYSTEM_ONLY|android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                if(best!=null&&best.activityInfo!=null){
                    if(best.activityInfo.permission!=null&&host.checkSelfPermission(best.activityInfo.permission)
                            !=android.content.pm.PackageManager.PERMISSION_GRANTED)continue;
                    i.setClassName(best.activityInfo.packageName,best.activityInfo.name);
                }else if(i==details)continue;
                host.startActivityForResult(i,request);return true;
            }catch(RuntimeException unsupported){/* try the public screen */}
        }
        App.self.notice(UiText.t("Открой специальные возможности в настройках"));return false;
    }
    private void powerHelp(){powerHelp(this);}
    static void powerHelp(Activity host){
        new android.app.AlertDialog.Builder(host).setTitle(UiText.t("Ручное управление запуском"))
            .setMessage(UiText.t("1. Открой Настройки → Приложения → Диспетчер запуска. Если пункта нет, найди «Запуск приложений» в поиске настроек.\n\n2. Найди Pura Запись и выключи автоматическое управление только для неё.\n\n3. В ручном управлении включи «Автозапуск», «Косвенный запуск» и «Работа в фоновом режиме». Подтверди выбор.\n\nЭто помогает сохранить связь в фоне. Если восстановление по Wi-Fi недоступно, запусти Pura Start через USB."))
            .setNegativeButton(UiText.t("Закрыть"),null).setPositiveButton(UiText.t("Открыть настройки"),(d,w)->{
                try{host.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                catch(RuntimeException e){App.self.notice(UiText.t("Открой системные настройки вручную"));}
            }).show();
    }
    // FIX: the accessibility component and both preference keys survive upgrades.
    private void transitions(){
        LinearLayout page=screen(this,s,UiText.t("Переходы из вызовов"));
        LinearLayout choices=s.card(page);
        journal=option(choices,UiText.t("Плеер из журнала вызовов"),
            UiText.t("Нажми ▶ у звонка. Если запись найдена точно, она продолжит играть в Pura."));
        s.divider(choices,0);
        library=option(choices,UiText.t("Список из меню «Вызовы»"),
            UiText.t("Четыре точки → «Записи разговоров». Откроется список записей Pura без звука."));
        ready=s.note(page,"");
        LinearLayout access=s.card(page);
        permission=description(access,s.action(access,UiText.t("Специальные возможности"),"tune",v->{
            openAccess(this,-1);
        }));
        s.divider(access,36);
        folder=description(access,s.action(access,UiText.t("Папка CallRecord"),"history",v->
            startActivity(new Intent(this,Player.class).putExtra("manageAccess",true))));
        // FIX: Huawei decides whether to show Play before Pura receives any playback request.
        s.note(page,UiText.t("Значок ▶ показывает Huawei. Звонки через 8 и +7 могут попасть в разные группы. Набирай номер как в контактах. В Pura удерживай запись → Сведения → Все записи номера, чтобы увидеть оба варианта."));
        TextView why=s.note(page,UiText.t("Зачем нужен доступ"));
        why.setTypeface(Typeface.DEFAULT_BOLD);why.setTextColor(s.c.ink);
        s.note(page,UiText.t("Huawei сначала открывает «Диктофон». Служба проверяет структуру его окна, нажимает стрелку «Назад» и открывает Pura. Она не читает текст и не выполняет жестов."));
        s.note(page,UiText.t("На пустом экране «Вызовы» может остаться кнопка ручного перехода. Чтобы убрать и её, отключи службу в специальных возможностях. Для записи звонков этот доступ не нужен."));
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
        String modes=play&&list?UiText.t("Плеер и список"):play?UiText.t("Только плеер"):list?UiText.t("Только список"):UiText.t("Переходы выключены");
        boolean connected=RecorderButton.connected,read=JournalPlayback.folder(this)!=null;
        String next=!play&&!list?"":!connected?UiText.t("Включи службу в специальных возможностях"):
            !read?UiText.t("Разреши чтение папки CallRecord"):!JournalPlayback.available(App.self)?
            (App.self.call()||App.self.attached?UiText.t("Дождись завершения вызова"):UiText.t("Проверь службу записи в Pura")):"";
        if(summary!=null){summary.setText(next.isEmpty()?modes:modes+" · "+next);return;}
        journal.setChecked(play);library.setChecked(list);
        permission.setText(connected?UiText.t("Служба Pura подключена"):UiText.t("Включи «Pura · Переходы из вызовов»"));
        folder.setText(read?UiText.t("Чтение разрешено"):UiText.t("Выбери Sounds → CallRecord. Достаточно чтения"));
        ready.setText(!next.isEmpty()?next:play||list?UiText.t("Переходы готовы"):UiText.t("Можно включить один переход или оба"));
        ready.setTextColor(!next.isEmpty()?s.c.accent:s.c.sub);
    }
}
