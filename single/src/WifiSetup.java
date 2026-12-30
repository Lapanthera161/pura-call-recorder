package local.pura;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.text.*;
import android.graphics.*;

// FIX: only a local, foreground owner action can pair the application. No codes in intents or preferences.
public final class WifiSetup extends Activity {
    private TextView title,detail,hint;
    private Button start;
    private TextView disable,pairing,reuse;
    private PuraStyle s;
    private boolean running;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);s=new PuraStyle(this);
        LinearLayout l=SettingsHub.screen(this,s,UiText.t("Автозапуск по Wi-Fi"));
        LinearLayout state=s.card(l);
        state.setPadding(s.dp(16),s.dp(16),s.dp(16),s.dp(14));
        title=s.text(state,"",20,s.c.ink);title.setTypeface(Typeface.DEFAULT_BOLD);
        detail=s.text(state,"",15,s.c.sub);detail.setPadding(0,s.dp(9),0,s.dp(5));
        start=s.pill(state,"",v->begin());
        hint=s.note(l,"");
        LinearLayout setup=s.card(l);
        s.action(setup,UiText.t("Доступ и безопасность"),"details",v->security());
        reuse=s.action(setup,UiText.t("Включить с сохранённым ключом"),"again",v->confirm(true));
        pairing=s.action(setup,UiText.t("Повторить сопряжение"),"usb",v->confirm());
        disable=s.action(s.card(l),UiText.t("Выключить автозапуск"),null,v->{
            WifiRecovery.disable(App.self);refresh();
        });
        disable.setTextColor(s.c.danger);disable.setCompoundDrawables(null,null,null,null);
        s.note(l,UiText.t("Только для своей защищённой сети. Параметры разработчика и отладка по USB должны оставаться включёнными. Режим записи звонков не меняется."));
    }
    private void security(){
        new AlertDialog.Builder(this).setTitle(UiText.t("Доступ и безопасность"))
            .setMessage(UiText.t("Pura Start запрашивает право менять системные настройки. При восстановлении Pura временно включает отладку по Wi-Fi, если она выключена. Пока она включена, к телефону могут подключиться ранее авторизованные устройства.\n\nВыключение автозапуска прекращает попытки. Отозвать разрешение можно в Pura Start. Доверие к сети и ключу Android хранит отдельно."))
            .setPositiveButton(UiText.t("Понятно"),null).show();
    }
    private void instructions(){
        new AlertDialog.Builder(this).setTitle(UiText.t("Один раз с компьютером"))
            .setMessage(UiText.t("1. Подключись к домашнему Wi-Fi и разреши подключение службы на главной Pura.\n\n2. Подключи USB в режиме «Только зарядка». Отмени подключение к PC Manager. В Pura Start с поддержкой 2.1.1 выбери «Настроить Wi-Fi».\n\n3. Подтверди свою сеть на ПК и нажми «Связать» на главной Pura. Если запроса нет, нажми «Ввести код» в настройках Wi-Fi Pura и введи десять цифр с ПК. Заверши настройку на ПК. Код не пересылай. Включи ручное управление запуском в EMUI.\n\n4. Для проверки отсоедини кабель, перезагрузи телефон и разблокируй его в той же сети. Дождись «Готово к записи»."))
            .setPositiveButton(UiText.t("Понятно"),null).show();
    }
    private void begin(){
        if(WifiRecovery.enabled(App.self)){attempt(null);return;}
        if(!WifiRecovery.granted(App.self))instructions();else confirm();
    }
    private void confirm(){confirm(false);}
    private void confirm(boolean saved){
        if(!App.self.enabled()){App.self.notice(UiText.t("Сначала разреши подключение на главной"));return;}
        if(!WifiRecovery.granted(App.self)){instructions();return;}
        new AlertDialog.Builder(this).setTitle(UiText.t("Разрешить восстановление?"))
            .setMessage(UiText.t("Pura получит доступ к локальному ADB с правами shell и сможет временно включать беспроводную отладку. Android проверяет доверие к точке Wi-Fi. Другие доверенные устройства тоже смогут подключиться в это время.\n\nДоступ к системным настройкам и доверие Android сохраняются отдельно. Включай только на своём телефоне и в домашней сети."))
            .setPositiveButton(UiText.t("Продолжить"),(d,w)->{if(saved)attempt(null,true);else pairDialog();}).setNegativeButton(UiText.t("Отмена"),null).show();
    }
    private EditText field(LinearLayout fields,String label,int max){
        EditText e=new EditText(this);e.setHint(label);e.setSingleLine();e.setSaveEnabled(false);
        e.setInputType(InputType.TYPE_CLASS_NUMBER|(InputType.TYPE_NUMBER_VARIATION_PASSWORD));
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});fields.addView(e,-1,-2);return e;
    }
    private void pairDialog(){
        LinearLayout fields=s.box(false);fields.setPadding(s.dp(22),0,s.dp(22),0);
        EditText pin=field(fields,UiText.t("Код из 10 цифр"),10);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(UiText.t("Сопряжение с этим телефоном"))
            .setView(fields).setPositiveButton(UiText.t("Связать"),null).setNegativeButton(UiText.t("Отмена"),null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.show();
        d.getButton(-1).setOnClickListener(v->{
            if(!WifiPolicy.code(pin.getText().toString())){pin.setError(UiText.t("Нужно 10 цифр"));return;}
            String code=pin.getText().toString();pin.setText("");d.dismiss();attempt(code);
        });
    }
    private void attempt(String code){attempt(code,false);}
    private void attempt(String code,boolean saved){
        if(running)return;
        running=true;refresh();
        java.util.function.Consumer<String> done=result->runOnUiThread(()->{
            running=false;
            if(!isFinishing()&&!isDestroyed()){refresh();detail.setText(result);}
        });
        if(saved)WifiRecovery.reuse(App.self,done);else WifiRecovery.manual(App.self,code,done);
    }
    private void refresh(){
        App a=App.self;
        boolean on=WifiRecovery.enabled(a);
        boolean granted=WifiRecovery.granted(a);
        title.setText(running?UiText.t("Проверяем подключение…"):WifiRecovery.summary(a));
        detail.setText(running?UiText.t("Оставь Wi-Fi включённым."):WifiRecovery.detail(a));
        hint.setText(on?UiText.t("Если служба не восстановилась, используй обычный запуск по USB."):UiText.t("Для первой настройки нужны Pura Start с поддержкой 2.1.1 для Windows и USB-кабель."));
        start.setText(on?UiText.t("Проверить сейчас"):granted?UiText.t("Ввести код"):UiText.t("Как настроить с компьютером"));
        pairing.setVisibility(on&&granted?View.VISIBLE:View.GONE);
        reuse.setVisibility(!on&&granted&&WifiRecovery.paired(a)?View.VISIBLE:View.GONE);
        reuse.setEnabled(!running);
        pairing.setEnabled(!running);start.setEnabled(!running);disable.setVisibility(on?View.VISIBLE:View.GONE);
        ((View)disable.getParent()).setVisibility(on?View.VISIBLE:View.GONE);
    }
    @Override public void onResume(){super.onResume();refresh();}
}
