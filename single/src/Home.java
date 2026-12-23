package local.pura;
import android.app.Activity;
import android.os.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;

public class Home extends Activity {
    TextView state; Button connect;
    private TextView line(LinearLayout view,String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(3,1.08f);t.setPadding(0,20,0,20);view.addView(t);return t;
    }
    TextView stepText,subtitle,modeHint;
    Switch all;
    // FIX: require an explicit choice on this phone before the first automatic recording.
    void mode(LinearLayout parent){
        LinearLayout row=panel(parent,Color.WHITE);
        all=new Switch(this);
        all.setText("Все звонки");all.setTextSize(19);all.setTextColor(0xff172832);
        all.setTypeface(Typeface.DEFAULT_BOLD);all.setMinHeight(dp(48));
        all.setSwitchPadding(dp(12));all.setSaveEnabled(false);
        row.addView(all,new LinearLayout.LayoutParams(-1,-2));
        modeHint=line(row,"",15,0xff46606b);
        all.setOnClickListener(v->{
            App a=App.self;
            if(!all.isChecked()){a.setAll(false);update();return;}
            all.setChecked(false);
            new android.app.AlertDialog.Builder(this).setTitle("Записывать все звонки?")
                .setMessage("После ответа запись входящих и исходящих звонков по SIM будет начинаться автоматически. Собеседник не получит уведомление. Получи согласие заранее. Кнопка «Запись» в звонилке остановит текущую запись.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Включить",(d,w)->{a.setAll(true);update();}).show();
        });
    }
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private Button button(LinearLayout view,String label,boolean primary,android.view.View.OnClickListener listener){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(16);b.setText(label);
        b.setTextColor(primary?Color.WHITE:0xff006857);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(14));bg.setColor(primary?0xff006857:0xffe1f1ec);
        b.setBackground(bg);b.setPadding(dp(10),dp(12),dp(10),dp(12));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        view.addView(b,lp);b.setOnClickListener(listener);return b;
    }
    private LinearLayout panel(LinearLayout parent,int color){
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);
        l.setPadding(dp(18),dp(12),dp(18),dp(14));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(22));bg.setColor(color);l.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
        parent.addView(l,lp);return l;
    }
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
    private void handleShortcut(android.content.Intent i){
        if(i!=null&&(LIBRARY.equals(i.getAction())||LATEST.equals(i.getAction()))){
            setIntent(new android.content.Intent(this,Home.class));
            library(LATEST.equals(i.getAction()));
        }
    }
    @Override protected void onNewIntent(android.content.Intent i){super.onNewIntent(i);handleShortcut(i);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff7fbfa);
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(22),dp(18),dp(22),dp(35));scroll.addView(l);
        scroll.setOnApplyWindowInsetsListener((v,in)->{Insets s=in.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(s.left,s.top,s.right,s.bottom);return in;});
        setContentView(scroll);
        // FIX: request dark icons against the light status bar, including edge-to-edge EMUI.
        int darkIcons=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            |android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(darkIcons,darkIcons);
        LinearLayout header=new LinearLayout(this);header.setGravity(android.view.Gravity.CENTER_VERTICAL);l.addView(header);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        header.addView(icon,dp(42),dp(42));
        TextView title=line(header,"Pura Запись",25,0xff142e33);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(12),dp(10),0,dp(10));title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));

        line(header,"1.3.0",14,0xff46606b);
        LinearLayout status=panel(l,0xff005c51);
        state=line(status,"Проверка службы",22,Color.WHITE);state.setTypeface(Typeface.DEFAULT_BOLD);
        subtitle=line(status,"",14,0xffa8e7d5);
        stepText=line(status,"",16,0xfff0fffa);
        connect=button(status,"Разрешить подключение",false,v->action());
        mode(l);
        LinearLayout records=panel(l,Color.WHITE);
        button(records,"Мои записи",true,v->library(false));
        button(records,"Последняя запись",false,v->library(true));
        line(records,"Файлы → Внутренняя память → Sounds → CallRecord. В имени файла M4A может быть полный номер.",14,0xff46606b);
        LinearLayout help=panel(l,Color.WHITE);
        line(help,"Встроенная служба",19,0xff172832).setTypeface(Typeface.DEFAULT_BOLD);
        line(help,"Отдельный Shizuku не нужен. После перезагрузки подключи телефон к доверенному компьютеру и выполни команду запуска. Затем кабель можно отсоединить.",15,0xff46606b);
        command=button(help,"Команда запуска",false,v->instructions());
        off=button(help,"Отключить службу",false,v->{
            if(!App.self.attached&&!App.self.busy){
                App.self.allow(false);update();
            }
        });
        shortcut();
        if(b==null)handleShortcut(getIntent());
    }
    Button off,command;
    // FIX: show a fixed activation command but never run arbitrary commands on the phone.
    static final String CMD="adb -d shell 'p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); test -f \"$p\" || exit 1; CLASSPATH=\"$p\" nohup app_process /system/bin --nice-name=pura_single local.pura.SingleServer </dev/null >/dev/null 2>&1 &'";
    void instructions(){
        TextView t=new TextView(this);t.setTextIsSelectable(true);
        t.setPadding(dp(22),dp(10),dp(22),0);
        t.setText("Разреши подключение в Pura. На доверенном ПК с Android Platform Tools открой PowerShell. Подключи только этот телефон, подтверди отладку по USB и выполни команду.\\n\\n"+CMD+"\\n\\nПеред отключением проверь статус «Готово к записи». Не подтверждай отладку на чужих устройствах.");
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
        boolean auto=a.all();
        all.setChecked(auto);
        modeHint.setText(auto?"Автозапись входящих и исходящих по SIM. Получи согласие собеседника заранее.":"Ручная запись. Включи для автоматического старта после ответа.");
        subtitle.setText((auto?"Автозапись включена":"Ручная запись")+(a.attached?" · Звонилка подключена":""));
        stepText.setText(live?(auto?"После ответа проверь таймер. Для остановки нажми «Запись».":"С согласия собеседника нажми «Запись» после ответа. Для остановки нажми ещё раз."):a.enabled()?
            "Запусти службу по USB. Pura сама проверит связь.":"Разреши подключение встроенной службы. Затем запусти её с компьютера.");
        connect.setVisibility(live?android.view.View.GONE:android.view.View.VISIBLE);
        connect.setText(a.enabled()?"Как запустить":"Разрешить подключение");
        command.setVisibility(live?android.view.View.VISIBLE:android.view.View.GONE);
        off.setVisibility(a.enabled()?android.view.View.VISIBLE:android.view.View.GONE);
        boolean idle=!a.busy&&!a.attached&&!a.call();
        all.setEnabled(idle && a.enabled());
        off.setEnabled(idle);connect.setEnabled(idle);
    }
    private final Runnable refresh=new Runnable(){public void run(){update();state.postDelayed(this,1500);}};
    @Override protected void onResume(){super.onResume();App.self.connect();refresh.run();}
    @Override protected void onPause(){state.removeCallbacks(refresh);super.onPause();}
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("PuraSingle enabled="+App.self.enabled()+" live="+App.self.permission()+" recording="+App.self.busy+" auto="+App.self.all()+" "+App.self.diagnostic);
    }
}
