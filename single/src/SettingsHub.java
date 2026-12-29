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
    private TextView mode,wifi,stop,record;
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
    private void recorderHelp(){
        new android.app.AlertDialog.Builder(this).setTitle("Кнопка в «Диктофоне»")
            .setMessage("Необязательно. На пустом экране «Вызовы» появится кнопка «Закрыть и открыть в Pura». Одним нажатием ты закроешь пустое окно стрелкой «Назад» и откроешь свои записи без воспроизведения. Пока играет звук, кнопка недоступна.\n\nДля этого нужно вручную включить «Pura · Кнопка в Диктофоне» в специальных возможностях. Система даёт службе доступ к интерфейсу. Pura проверяет только структуру экрана диктофона, не читает текст и не выполняет жестов.\n\nОтключить можно там же. Если система ограничивает доступ, используй плитку в шторке.")
            .setNegativeButton("Закрыть",null).setPositiveButton("Спец. возможности",(d,w)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
                catch(RuntimeException e){App.self.notice("Открой специальные возможности в настройках");}
            }).show();
    }
}
