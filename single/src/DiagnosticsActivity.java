package local.pura;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.List;

// FIX: only visible while opened by the owner. No service activation, ADB or network actions.
public final class DiagnosticsActivity extends Activity {
    private PuraStyle s;
    private App app;
    private TextView state,hint,launch,power,clear,sync;
    private LinearLayout history;
    private int revision=-1;

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        app=App.self;
        s=new PuraStyle(this);
        LinearLayout root=s.box(false);
        root.setBackgroundColor(s.c.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets m=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(m.left+s.dp(16),m.top+s.dp(6),m.right+s.dp(16),m.bottom);return in;
        });
        setContentView(root);
        s.header(root,UiText.t("Диагностика"),true);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=s.box(false);
        body.setPadding(0,0,0,s.dp(25));scroll.addView(body);
        LinearLayout card=s.card(body);
        card.setPadding(s.dp(16),s.dp(16),s.dp(16),s.dp(12));
        state=s.text(card,"",19,s.c.ink);state.setTypeface(Typeface.DEFAULT_BOLD);
        hint=s.text(card,"",15,s.c.sub);hint.setPadding(0,s.dp(6),0,s.dp(8));
        launch=s.text(card,"",15,s.c.ink);
        launch.setPadding(0,0,0,s.dp(5));
        power=s.text(card,"",14,s.c.sub);
        s.pill(body,UiText.t("Скопировать отчёт"),v->copy());
        s.note(body,UiText.t("Отчёт для поддержки содержит настройки, ограничения фона и события. Без номеров, имён, звука, адресов сети и кодов."));
        // FIX: provide the same snapshot on screen and in the manual support report.
        sync=s.text(body,"",15,s.c.ink);
        sync.setPadding(s.dp(15),s.dp(8),s.dp(15),s.dp(8));
        LinearLayout title=s.box(true);title.setPadding(s.dp(15),s.dp(6),0,0);body.addView(title);
        TextView heading=s.text(title,UiText.t("События"),17,s.c.ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        clear=s.text(title,UiText.t("Очистить"),15,s.c.accent);
        clear.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        clear.setMinHeight(s.dp(48));clear.setGravity(Gravity.CENTER);
        clear.setPadding(s.dp(12),0,s.dp(12),0);s.press(clear);
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(UiText.t("Очистить журнал событий?"))
            .setMessage(UiText.t("Записи разговоров и настройки сохранятся."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Очистить"),(d,w)->{
                app.summary.clearReport();app.journal.clear();update();
            }).show());
        history=s.card(body);
        s.note(body,UiText.t("Здесь хранятся последние ")+Diagnostics.LIMIT+UiText.t(" событий по часам телефона. Долгая пауза между запросами сама по себе не доказывает, что EMUI приостановила Pura. Питание по USB не подтверждает связь с компьютером."));
    }
    private void update(){
        boolean live=app.permission();
        state.setText(live?UiText.t("Служба на связи"):app.enabled()?UiText.t("Нет связи со службой"):UiText.t("Подключение отключено"));
        state.setTextColor(live?s.c.accent:s.c.ink);
        hint.setText(live?UiText.t("Pura получает ответ от службы записи."):app.enabled()?
            UiText.t("Если связь не восстановилась, подключи телефон к доверенному компьютеру и запусти Pura Start."):
            UiText.t("На главном экране нажми «Разрешить подключение»."));
        String method=app.launchText(live);
        launch.setText(method);
        launch.setVisibility(method.isEmpty()?View.GONE:View.VISIBLE);
        power.setText(app.journal.powerText());
        String snapshot=app.summary.report();
        sync.setVisibility(snapshot.isEmpty()?View.GONE:View.VISIBLE);
        if(!snapshot.contentEquals(sync.getText()))sync.setText(snapshot);
        int current=app.journal.revision();
        if(revision==current)return;
        revision=current;
        List<Diagnostics.Entry> events=app.journal.events();
        clear.setVisibility(events.isEmpty()&&snapshot.isEmpty()?View.GONE:View.VISIBLE);
        history.removeAllViews();
        if(events.isEmpty())s.text(history,UiText.t("Событий пока нет"),16,s.c.sub).setPadding(0,s.dp(18),0,s.dp(18));
        for(Diagnostics.Entry entry:events){
            if(history.getChildCount()>0)s.divider(history,0);
            TextView time=s.text(history,entry.stamp(),14,s.c.sub);
            time.setPadding(0,s.dp(12),0,s.dp(3));
            TextView reason=s.text(history,entry.message(),16,entry.event.problem?s.c.danger:s.c.ink);
            reason.setPadding(0,0,0,s.dp(12));
        }
    }
    private boolean collecting;
    // FIX: reading power policy, exit history and keystore must not block taps or recording.
    private void copy(){
        if(collecting)return;
        collecting=true;
        new Thread(()->{
            String check;
            try{check=SetupReport.report(app);}catch(RuntimeException e){
                // FIX: an unavailable power or Wi-Fi check must not hide the sync result.
                check=UiText.t("Часть проверок недоступна")+"\n"+app.summary.report();
            }
            String snapshot=check;
            runOnUiThread(()->{
                collecting=false;
                if(!isFinishing()&&!isDestroyed()&&hasWindowFocus())copyNow(snapshot);
            });
        },"Pura-Report").start();
    }
    private void copyNow(String snapshot){
        update();
        ClipData data=ClipData.newPlainText(UiText.t("Диагностика Pura"),app.journal.report(state.getText().toString(),launch.getText().toString()+"\n"+snapshot));
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        data.getDescription().setExtras(extras);
        try{getSystemService(ClipboardManager.class).setPrimaryClip(data);}
        catch(RuntimeException denied){app.notice(UiText.t("Не удалось скопировать отчёт"));}
    }
    private final Runnable refresh=new Runnable(){
        public void run(){update();state.postDelayed(this,1500);}
    };
    @Override public void onResume(){super.onResume();refresh.run();}
    @Override public void onPause(){state.removeCallbacks(refresh);super.onPause();}
}
