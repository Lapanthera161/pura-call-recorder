package local.pura;
import android.app.Activity;
import android.os.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;
import rikka.shizuku.Shizuku;
public class Home extends Activity {
    TextView state; Button connect;
    private TextView line(LinearLayout view,String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(3,1.08f);t.setPadding(0,20,0,20);view.addView(t);return t;
    }
    TextView stepText,subtitle;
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
    private int step(){return BootCheck.live();}
    private TextView diagnostic;
    private Button automation;
    // FIX: explicit one-time user setup. No clipboard access or token in saved UI state.
    private void configureStart(){
        if(AutoStart.enabled(this)){
            new android.app.AlertDialog.Builder(this).setTitle("Отключить запуск из Pura?")
                .setMessage("Pura удалит код. Собственная настройка запуска в Shizuku останется без изменений.")
                .setNegativeButton("Отмена",null).setPositiveButton("Отключить",(d,w)->{
                    AutoStart.disable(this);update();
                }).show();return;
        }
        if(!App.self.trustedFork()){App.self.notice("Нужен Shizuku от thedjchi с поддержкой автоматизации");return;}
        EditText token=new EditText(this);
        token.setSingleLine(true);token.setHint("Код auth · 24 символа");
        token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        token.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        token.setSaveEnabled(false);
        FrameLayout field=new FrameLayout(this);
        field.setPadding(dp(22),0,dp(22),0);field.addView(token);
        android.app.AlertDialog d=new android.app.AlertDialog.Builder(this)
            .setTitle("Автозапуск Shizuku")
            .setMessage("В Shizuku открой «Просмотр намерений» и скопируй значение auth из последнего поля. Вставь его здесь один раз. Не отправляй код другим людям. Он будет зашифрован на телефоне.\n\nПосле разблокировки Pura попросит Shizuku запуститься. Shizuku может включить отладку по Wi-Fi. Нужны доверенная сеть и разрешённая отладка. Звонки не записываются автоматически.")
            .setView(field).setPositiveButton("Включить",null)
            .setNeutralButton("В Shizuku",(dialog,w)->manager()).setNegativeButton("Отмена",null).create();
        d.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnDismissListener(dialog->token.setText(""));
        d.show();
        d.getButton(-1).setOnClickListener(v->{
            String s=token.getText().toString().trim();
            if(!Startup.valid(s)){token.setError("Нужны только 24 латинские буквы и цифры из поля auth");return;}
            if(!AutoStart.save(this,s)){token.setError("Не удалось сохранить код. Проверь Shizuku");return;}
            d.dismiss();update();
        });
    }
    private LinearLayout panel(LinearLayout parent,int color){
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);
        l.setPadding(dp(18),dp(12),dp(18),dp(14));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(22));bg.setColor(color);l.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
        parent.addView(l,lp);return l;
    }
    private void manager(){
        try{
            if(!App.self.trustedManager())return;
            android.content.Intent i=getPackageManager().getLaunchIntentForPackage(Setup.MANAGER);
            if(i==null)throw new IllegalStateException();
            startActivity(i);
        }catch(Exception e){App.self.notice("Открой Shizuku с главного экрана");}
    }
    private void next(){
        try{
            switch(step()){
                case Setup.MISSING:
                    new android.app.AlertDialog.Builder(this).setTitle("Скачать Shizuku?")
                        .setMessage("Это отдельное приложение. Сторонняя сборка thedjchi 13.7.0 позволяет одобренным приложениям выполнять действия с правами ADB. Устанавливай её, только если доверяешь автору.\n\nБраузер откроет APK с GitHub. Подтверди установку в Android и вернись в Pura. Если у тебя уже есть APK из комплекта, открой его через «Файлы».")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Открыть в браузере",(dialog,which)->{
                            try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(Setup.APK)));}
                            catch(RuntimeException e){App.self.notice("Открой APK Shizuku из комплекта установки");}
                        }).show();break;
                case Setup.UNKNOWN:
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+Setup.MANAGER)));break;
                case Setup.OFFLINE:
                    if(AutoStart.enabled(this)&&AutoStart.send(this))
                        App.self.notice("Запрос отправлен. Дождись статуса «Готово к записи»");
                    else manager();
                    break;
                case Setup.GRANT:
                    if(Shizuku.checkSelfPermission()==0||Shizuku.shouldShowRequestPermissionRationale())manager();
                    else Shizuku.requestPermission(31);
                    break;
                default:App.self.connect();update();break;
            }
        }catch(Exception e){App.self.notice("Проверь настройки Shizuku");}
    }
    private void update(){
        App a=App.self;
        int n=step();
        String[] title={"1 из 3 · Установи Shizuku","Проверь компаньон","2 из 3 · Запусти службу","3 из 3 · Дай доступ Pura","Подключение к службе","Готово к записи"};
        String[] hint={"Для записи обоих голосов нужен Shizuku. Открой его APK из комплекта или скачай через браузер. Затем вернись в Pura.",
          "Компаньон отключён или у него неизвестная подпись. Pura не подключится.",
          "Открой Shizuku и следуй инструкции «Запуск с помощью компьютера» или пройди сопряжение по Wi-Fi, если оно доступно. Когда служба запустится, вернись в Pura.",
          "Разреши доступ только для «Pura Запись». Нужен запуск Shizuku в режиме ADB.",
          "Если подключение занимает больше пяти секунд, нажми «Повторить подключение».",
          "С согласия собеседника нажми «Запись» во время разговора. Для остановки нажми ещё раз или заверши вызов."};
        String[] cta={"Скачать Shizuku","Сведения о приложении","Открыть Shizuku","Настроить доступ","Повторить подключение","Открыть Shizuku"};
        state.setText(a.busy?"Идёт запись":title[n]);
        stepText.setText(hint[n]);
        subtitle.setText((a.companion.isEmpty()?"Shizuku":"Shizuku "+a.companion)+"  ·  "+(Shizuku.pingBinder()?"служба на связи":"нет связи")+
            "\n"+(a.attached?"Звонилка подключена":"Ожидание звонка")+("—".equals(a.last)?"":"\n"+a.last));
        // FIX: separate the last background observation from the current status.
        int last=BootCheck.result(this);
        boolean enabled=AutoStart.enabled(this);
        automation.setText(enabled?"Отключить автозапуск":"Настроить автозапуск");
        automation.setEnabled(!a.busy);
        if(enabled && n==Setup.OFFLINE){
            cta[n]="Запросить запуск";
            stepText.setText("Подключись к доверенной сети Wi-Fi. Если служба не ответит, открой Shizuku и проверь сопряжение.");
        }
        android.content.SharedPreferences p=BootCheck.prefs(this);
        String report=Startup.report(last,p.getInt("round",0),p.getInt("sent",0),p.getBoolean("ok",false));
        if(last==Setup.OFFLINE && n==Setup.READY)report="При загрузке связи не было. Сейчас служба подключена.";
        diagnostic.setText((enabled?"Автозапуск из Pura включён":"Автозапуск из Pura выключен")+
            (report.isEmpty()?"":"\nПроверка после загрузки\n"+report));
        connect.setVisibility(n==Setup.READY?android.view.View.GONE:android.view.View.VISIBLE);
        connect.setText(cta[n]);connect.setEnabled(!a.busy);
    }
    private final Runnable refresh=new Runnable(){public void run(){update();state.postDelayed(this,1500);}};
    // FIX: explicit shortcut to the private library. No URI or filename accepted.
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
        line(header,"1.1.0",14,0xff46606b);
        LinearLayout status=panel(l,0xff005c51);
        state=line(status,"Подключение…",22,Color.WHITE);state.setTypeface(Typeface.DEFAULT_BOLD);
        subtitle=line(status,"",14,0xffa8e7d5);
        stepText=line(status,"",16,0xfff0fffa);
        connect=button(status,"Проверить",false,v->next());
        LinearLayout records=panel(l,Color.WHITE);
        button(records,"Мои записи",true,v->library(false));
        button(records,"Последняя запись",false,v->library(true));
        line(records,"Файлы → Внутренняя память → Sounds → CallRecord. В имени файла M4A может быть полный номер.",14,0xff46606b);
        LinearLayout boot=panel(l,Color.WHITE);
        line(boot,"После перезагрузки",19,0xff172832).setTypeface(Typeface.DEFAULT_BOLD);
        diagnostic=line(boot,"",15,0xff46606b);
        automation=button(boot,"Настроить автозапуск",false,v->configureStart());
        button(boot,"Как настроить запуск",false,v->new android.app.AlertDialog.Builder(this)
            .setTitle("Запуск после перезагрузки")
            .setMessage("Настройки → Приложения → Диспетчер запуска. Для Shizuku и Pura Запись отключи автоматическое управление. Включи «Автозапуск», «Косвенный запуск» и «Работа в фоновом режиме».\n\nВ Shizuku включи «Запуск при загрузке». В Pura нажми «Настроить автозапуск» и введи код из Shizuku. Используй только доверенную сеть Wi-Fi.\n\nПосле разблокировки Pura проверит связь. Если служба недоступна, Pura с сохранённым кодом отправит до двух запросов. Если отладка по Wi-Fi недоступна, потребуется компьютер. Запись включается только кнопкой.")
            .setPositiveButton("Понятно",null)
            .setNeutralButton("Настройки",(dlg,which)->{try{startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS));}catch(Exception e){App.self.notice("Открой настройки телефона");}}).show());
        shortcut();
        if(b==null)handleShortcut(getIntent());
    }
    @Override protected void onResume(){super.onResume();App.self.connect();refresh.run();}
    @Override protected void onPause(){state.removeCallbacks(refresh);super.onPause();}
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("Pura110 step="+step()+" bootStep="+BootCheck.result(this)+" round="+BootCheck.prefs(this).getInt("round",-1)+" recording="+App.self.busy+" connected="+(App.self.engine!=null)+" auto="+AutoStart.enabled(this)+" sent="+BootCheck.prefs(this).getInt("sent",0)+" dispatched="+BootCheck.prefs(this).getBoolean("ok",false));
    }
}
