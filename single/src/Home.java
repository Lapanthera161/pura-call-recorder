package local.pura;
import android.app.Activity;
import android.os.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;

import android.view.*;
import android.content.*;

public final class Home extends Player {
    private PuraStyle s;
    private TextView state,stepText,subtitle;
    private LinearLayout status;
    private ImageButton menu;
    private PopupWindow popup;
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
            // FIX: keep old pinned links working, retire the duplicate dynamic entry.
            sm.removeDynamicShortcuts(java.util.Collections.singletonList("latest"));
            if(sm.getDynamicShortcuts().stream().noneMatch(s->"calls".equals(s.getId())&&UiText.t("Записи звонков").contentEquals(s.getShortLabel()))){
                sm.pushDynamicShortcut(new android.content.pm.ShortcutInfo.Builder(this,"calls")
                    .setShortLabel(UiText.t("Записи звонков"))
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
            if(LATEST.equals(action))library(true);
        }else if(Intent.ACTION_SEND.equals(action)||Intent.ACTION_PROCESS_TEXT.equals(action)){
            setIntent(new Intent(this,Home.class));
            String n="";
            try{
                CharSequence raw=i.getCharSequenceExtra(Intent.ACTION_SEND.equals(action)?Intent.EXTRA_TEXT:Intent.EXTRA_PROCESS_TEXT);
                if("text/plain".equals(i.getType())&&raw!=null&&raw.length()<=70)n=Tracks.caller(raw.toString());
            }catch(RuntimeException invalid){/* malformed share */}
            if(n.isEmpty())App.self.notice(UiText.t("Выбери один номер телефона для поиска"));
            else startActivity(new Intent(this,Player.class).putExtra("caller",n));
            finish();
        }
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);handleShortcut(i);}
    @Override public void onCreate(Bundle b){
        // FIX: exported launcher accepts only the validated shortcut actions below.
        Intent launch=getIntent();
        setIntent(new Intent(this,Home.class));
        super.onCreate(b);
        updates=new Updates(this,s,null);
        shortcut();
        if(b==null){
            handleShortcut(launch);
            // FIX: only a normal launch. A shared number or opening a recording must not trigger setup.
            if(launch!=null&&Intent.ACTION_MAIN.equals(launch.getAction())
                    &&launch.hasCategory(Intent.CATEGORY_LAUNCHER))FirstSetup.offer(this);
        }
    }
    @Override boolean isHome(){return true;}
    @Override void homeHeader(LinearLayout root,LinearLayout header,Runnable reload){
        s=new PuraStyle(this);
        menu=new ImageButton(this);
        menu.setContentDescription(UiText.t("Меню"));menu.setImageDrawable(s.icon("home_menu"));
        menu.setScaleType(ImageView.ScaleType.CENTER);s.press(menu);
        menu.setOnClickListener(v->showMenu());
        header.addView(menu,dp(48),dp(48));
        status=s.card(root);
        status.setPadding(dp(16),dp(16),dp(16),dp(16));
        LinearLayout top=s.box(true);status.addView(top,-1,-2);
        ImageView wave=s.image(top,"calls",42);wave.setPadding(dp(8),dp(8),dp(8),dp(8));
        wave.setColorFilter(s.c.onAction);wave.setBackground(s.shape(s.c.action,22));
        LinearLayout titles=s.box(false);titles.setPadding(dp(12),0,0,0);top.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        state=s.text(titles,UiText.t("Проверка службы"),19,s.c.ink);state.setTypeface(Typeface.DEFAULT_BOLD);
        subtitle=s.text(titles,"",14,s.c.sub);subtitle.setPadding(0,dp(3),0,0);
        stepText=s.text(status,"",15,s.c.sub);stepText.setPadding(0,dp(12),0,0);
        connect=s.pill(status,UiText.t("Разрешить подключение"),v->action());
        top.setOnClickListener(v->reload.run());
        wave.setContentDescription(UiText.t("Обновить список"));
        wave.setOnClickListener(v->reload.run());
    }
    @Override void homeSelection(boolean active){
        status.setVisibility(active?View.GONE:View.VISIBLE);
        menu.setVisibility(active?View.GONE:View.VISIBLE);
    }
    private void item(LinearLayout list,String name,int color,Runnable run){
        TextView row=s.text(list,name,17,color);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(52));row.setPadding(dp(18),dp(9),dp(18),dp(9));
        s.press(row);
        row.setOnClickListener(v->{dismissMenu();run.run();});
    }
    private void dismissMenu(){if(popup!=null)popup.dismiss();}
    private void showMenu(){
        if(popup!=null)return;
        LinearLayout list=s.box(false);list.setPadding(0,dp(6),0,dp(6));
        item(list,UiText.t("Настройки"),s.c.ink,()->startActivity(new Intent(this,SettingsHub.class)));
        item(list,UiText.t("Диагностика"),s.c.ink,()->startActivity(new Intent(this,DiagnosticsActivity.class)));
        item(list,UiText.t("Обновления"),s.c.ink,updates::show);
        if(App.self.enabled())item(list,UiText.t("Отключить службу"),s.c.danger,this::confirmStop);
        else item(list,UiText.t("Включить службу"),s.c.accent,this::action);
        s.divider(list,0);
        item(list,UiText.t("О приложении"),s.c.ink,()->startActivity(new Intent(this,About.class)));
        ScrollView scroll=new ScrollView(this);scroll.addView(list);
        int width=Math.min(dp(244),Math.max(dp(160),getWindow().getDecorView().getWidth()-dp(32)));
        popup=new PopupWindow(scroll,width,ViewGroup.LayoutParams.WRAP_CONTENT,true);
        popup.setBackgroundDrawable(s.shape(s.c.paper==Color.BLACK?0xff303033:s.c.card,21));
        popup.setElevation(dp(14));popup.setOutsideTouchable(true);
        popup.setOnDismissListener(()->popup=null);
        popup.showAsDropDown(menu,0,-dp(2),Gravity.END);
    }
    private boolean inUse(){
        App a=App.self;
        if(!a.busy&&!a.attached&&!a.call())return false;
        a.notice(UiText.t("Дождись завершения вызова"));return true;
    }
    private void confirmStop(){
        if(inUse())return;
        new android.app.AlertDialog.Builder(this).setTitle(UiText.t("Отключить службу?"))
            .setMessage(UiText.t("Запись звонков и автозапуск по Wi-Fi отключатся. Для повторного запуска потребуется компьютер. Сохранённые записи останутся на телефоне."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Отключить"),(d,w)->{
                if(!inUse()){App.self.allow(false);update();}
            }).show();
    }
    // FIX: show a fixed activation command but never run arbitrary commands on the phone.
    static final String CMD="adb -d shell 'p=$(pm path --user 0 com.huawei.phone.recorder | head -1 | cut -d: -f2); test $(am get-current-user) = 0 && test -f \"$p\" || exit 1; via=usb; "+Session.LAUNCH+"'";
    static void instructions(Activity host){
        // FIX: ready to paste from the existing platform-tools folder, no PATH edit.
        String windowsCommand=".\\adb.exe"+CMD.substring(3);
        TextView t=new TextView(host);t.setTextIsSelectable(true);
        PuraStyle s=new PuraStyle(host);t.setPadding(s.dp(22),s.dp(10),s.dp(22),0);
        t.setText(UiText.t("Pura Start 2.1.0 не запускает эту версию по USB. Если уже настроен автозапуск, подключись к доверенной сети Wi-Fi.\n\nДля запуска по USB подключи только этот телефон к доверенному ПК и подтверди отладку. Открой PowerShell в папке с adb.exe и выполни команду ниже.\n\n")+windowsCommand+UiText.t("\n\nПеред отключением проверь статус «Готово к записи». Не подтверждай отладку на чужих устройствах."));
        ScrollView scroll=new ScrollView(host);scroll.addView(t);
        new android.app.AlertDialog.Builder(host).setTitle(UiText.t("Запуск через USB")).setView(scroll)
            .setPositiveButton(UiText.t("Закрыть"),null).setNeutralButton(UiText.t("Скопировать команду"),(d,w)->
                host.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Pura",windowsCommand))).show();
    }
    void action(){
        App a=App.self;
        if(a.enabled()){a.connect();instructions(this);return;}
        new android.app.AlertDialog.Builder(this).setTitle(UiText.t("Подключать службу записи?"))
            .setMessage(UiText.t("Служба получает права ADB после запуска с доверенного компьютера. Во время обычного звонка кнопка «Запись» сохранит оба голоса в Sounds/CallRecord. Заранее получи согласие собеседника. Pura не предупреждает его автоматически."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Разрешить"),(d,w)->{
                a.allow(true);update();
            }).show();
    }
    // FIX: if setup was closed before startup, resume on the home screen with the chosen scope.
    private boolean waitingForFolder;
    @Override boolean resumeSetupFolder(){
        int scope=FirstSetup.deferred(this);
        if(scope==0||!App.self.enabled())return false;
        if(inUse())return true;
        if(App.self.permission())pickFolder(scope==SetupPolicy.WRITE);
        else instructions(this);
        return true;
    }
    void update(){
        App a=App.self;boolean live=a.permission();
        boolean waiting=FirstSetup.deferred(this)!=0&&a.enabled()&&!live;
        if(waiting||waitingForFolder)showFolderStep(waiting);
        waitingForFolder=waiting;
        state.setText(live?UiText.t("Готово к записи"):a.enabled()?UiText.t("Нужен запуск службы"):UiText.t("Настройка записи"));
        boolean auto=a.mode()!=RecordingRules.Mode.MANUAL&&!a.paused();
        subtitle.setText(a.paused()?UiText.t("Автозапись приостановлена"):auto?a.mode().label():UiText.t("Ручная запись"));
        String hint=live?(a.paused()?UiText.t("Нет доступа к контактам. Открой настройки записи или записывай вручную."):""):a.enabled()?
            (WifiRecovery.enabled(a)?WifiRecovery.detail(a):UiText.t("Нажми «Как запустить», чтобы получить команду для компьютера.")):UiText.t("Разреши подключение службы, затем запусти её с компьютера.");
        if(!live&&a.folderError)hint=Diagnostics.Event.FOLDER_SETUP.text();
        stepText.setText(hint);stepText.setVisibility(hint.isEmpty()?View.GONE:View.VISIBLE);
        connect.setVisibility(live?android.view.View.GONE:android.view.View.VISIBLE);
        connect.setText(a.enabled()?UiText.t("Как запустить"):UiText.t("Разрешить подключение"));
        connect.setEnabled(!a.busy&&!a.attached&&!a.call());
    }
    private final Runnable refresh=new Runnable(){public void run(){update();WifiOffer.tick(Home.this);state.postDelayed(this,1500);}};
    @Override protected void onResume(){super.onResume();WifiOffer.enter(this);App.self.connect();refresh.run();updates.onResume();}
    @Override protected void onPause(){WifiOffer.leave(this);dismissMenu();state.removeCallbacks(refresh);super.onPause();}
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        super.dump(prefix,fd,pw,args);
        boolean live=App.self.permission();
        if(args!=null&&java.util.Arrays.asList(args).contains("pura-support"))
            pw.println("PuraCheck "+SetupReport.flags(App.self));
        pw.println("PuraLaunch "+App.self.launchText(live));
        pw.println("PuraSingle enabled="+App.self.enabled()+" live="+live+" recording="+App.self.busy+" auto="+(App.self.mode()!=RecordingRules.Mode.MANUAL)+" mode="+App.self.mode()+" "+App.self.diagnostic+" updates="+Updates.status());
    }
}
