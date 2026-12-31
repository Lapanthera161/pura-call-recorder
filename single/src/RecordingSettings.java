package local.pura;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.view.*;
import android.widget.*;
import java.util.*;
import static local.pura.RecordingRules.*;

// FIX: edits stay local to the screen until the owner confirms the new recording policy.
public final class RecordingSettings extends Activity {
    private static final int PICK=20, OUTSIDE_ACCESS=21, PICK_ACCESS=22;
    private static final String READ=android.Manifest.permission.READ_CONTACTS;
    private PuraStyle s;
    private final Map<String,String> list=new TreeMap<>();
    private final Map<Mode,RadioButton> radios=new EnumMap<>(Mode.class);
    private Mode draft;
    private TextView hint;
    private Switch sync;
    private LinearLayout selection,items;
    private Button apply;
    private App app;
    private int dp(int d){return s.dp(d);}
    private TextView line(LinearLayout p,String text,int size,int color){
        TextView v=s.text(p,text,size,color);v.setPadding(0,dp(8),0,dp(8));return v;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        app=App.self;draft=app.mode();list.putAll(app.selected());
        if(state!=null){
            draft=restore(state.getString("draft"),false);
            Bundle saved=state.getBundle("draftList");
            if(saved!=null){list.clear();for(String k:saved.keySet())list.put(k,saved.getString(k,""));}
        }
        s=new PuraStyle(this);
        LinearLayout root=s.box(false);root.setGravity(Gravity.TOP);root.setBackgroundColor(s.c.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left+dp(16),i.top+dp(6),i.right+dp(16),i.bottom+dp(6));return in;
        });
        setContentView(root);
        s.header(root,UiText.t("Настройки записи"),true);
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=s.box(false);scroll.addView(body);
        // FIX: same private library for the protected dialer alias and the launcher.
        s.action(s.card(body),UiText.t("Записи разговоров"),"history",v->startActivity(new Intent(this,Player.class)));
        s.note(body,UiText.t("Сейчас · ")+app.mode().label()).setPadding(dp(16),dp(20),dp(8),0);
        LinearLayout modes=s.card(body);
        for(Mode m:Mode.values()){
            if(!radios.isEmpty())s.divider(modes,0);
            RadioButton radio=new RadioButton(this);radio.setSaveEnabled(false);
            radio.setText(m.label());radio.setMinHeight(dp(56));radio.setTextSize(17);radio.setTextColor(s.c.ink);
            radio.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);radio.setTextDirection(View.TEXT_DIRECTION_LTR);
            radio.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);radio.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            radio.setButtonTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{s.c.accent,s.c.outline}));
            radio.setPadding(0,dp(10),dp(10),dp(10));radio.setOnClickListener(v->{draft=m;render();});
            s.press(radio);modes.addView(radio,-1,-2);radios.put(m,radio);
        }
        hint=s.note(body,"");
        selection=s.card(body);
        s.action(selection,UiText.t("Выбрать контакт"),null,v->pick());
        s.divider(selection,0);
        s.action(selection,UiText.t("Добавить номер"),null,v->enter());
        items=s.box(false);selection.addView(items);
        s.note(body,UiText.t("Режим изменится после сохранения. Чтобы остановить запись во время разговора, нажми «Запись»."));
        if("HUAWEI".equalsIgnoreCase(android.os.Build.MANUFACTURER)){
            LinearLayout extra=s.card(body);
            sync=new Switch(this);sync.setText(UiText.t("Синхронизация с «Вызовами»"));
            sync.setTextSize(16);sync.setTextColor(s.c.ink);sync.setSwitchPadding(dp(12));
            sync.setMinHeight(dp(54));sync.setSaveEnabled(false);
            sync.setOnClickListener(v->toggleSync());extra.addView(sync,-1,-2);
            s.note(body,UiText.t("Переключатель обновляет статус автозаписи в «Вызовах» для сохранённого режима. Готовность службы смотри в Pura."));
        }
        apply=s.pill(root,UiText.t("Сохранить"),v->save());
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("draft",draft.name());
        Bundle saved=new Bundle();list.forEach(saved::putString);state.putBundle("draftList",saved);
    }
    @Override public void onResume(){super.onResume();render();}
    // FIX: direct user opt-in only. Never mirror an uncommitted radio selection.
    private void toggleSync(){
        boolean before=app.summary.opted();
        sync.setChecked(before);
        if(before){app.summary.change(false);sync.setChecked(app.summary.opted());return;}
        // FIX: explain a blocked attempt before asking for consent. Recheck on confirmation.
        if(!app.summary.ready(true))return;
        new AlertDialog.Builder(this).setTitle(UiText.t("Обновлять статус автозаписи в «Вызовах»?"))
            .setMessage(UiText.t("Pura будет менять системную настройку автозаписи Huawei для сохранённого режима. Это может ограничить перевод во время звонка. Сам режим записи не изменится.\n\nВыключи синхронизацию до удаления Pura, чтобы вернуть исходное значение."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Включить"),(d,w)->{
                if(app.summary.requestEnable())offerCreate();
                sync.setChecked(app.summary.opted());
            }).show();
    }
    // FIX: a second, explicit choice for a new system setting. No automatic creation.
    private void offerCreate(){
        new AlertDialog.Builder(this).setTitle(UiText.t("Создать параметр Huawei?"))
            .setMessage(UiText.t("На этом телефоне не найден системный параметр enable_record_auto_key. Pura попробует создать его и проверить значение для сохранённого режима. Надпись в «Вызовах» может не измениться.\n\nПеред удалением Pura выключи синхронизацию при работающей службе. Pura попробует удалить созданный параметр, если значение не менялось извне."))
            .setNegativeButton(UiText.t("Отмена"),null)
            .setOnDismissListener(d->app.summary.cancelCreate())
            .setPositiveButton(UiText.t("Создать и проверить"),(d,w)->{
                app.summary.create();sync.setChecked(app.summary.opted());
            }).show();
    }
    private void render(){
        if(sync!=null)sync.setChecked(app.summary.opted());
        for(Mode m:Mode.values())radios.get(m).setChecked(m==draft);
        selection.setVisibility(draft==Mode.SELECTED?View.VISIBLE:View.GONE);
        String msg;
        switch(draft){
            case ALL:msg=UiText.t("Входящие и исходящие звонки по SIM после ответа.");break;
            case SELECTED:msg=UiText.t("Только добавленные номера. Для контакта с несколькими номерами добавь каждый нужный номер отдельно.");break;
            case OUTSIDE:msg=UiText.t("Только определившиеся номера, которых нет в телефонной книге. ")+
                (app.readable()?UiText.t("При ошибке поиска автозаписи не будет."):UiText.t("Для проверки нужен доступ к контактам. Без доступа автозапись этого режима приостановлена."));break;
            default:msg=UiText.t("Начинай запись кнопкой в звонилке после ответа.");
        }
        if(!app.enabled())msg=UiText.t("Сначала разреши подключение службы на главном экране Pura.");
        hint.setText(msg);
        apply.setEnabled(app.enabled()&&(draft!=Mode.SELECTED||!list.isEmpty()));
        apply.setAlpha(apply.isEnabled()?1f:.48f);
        items.removeAllViews();
        if(draft!=Mode.SELECTED)return;
        line(items,list.isEmpty()?UiText.t("Добавь хотя бы один номер."):UiText.t("Номеров в списке · ")+list.size(),14,s.c.sub);
        list.forEach((n,name)->{
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);items.addView(row);
            TextView contact=line(row,name.isEmpty()?n:name+"\n"+n,16,s.c.ink);
            contact.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            ImageButton remove=new ImageButton(this);remove.setContentDescription(UiText.t("Убрать ")+n);
            remove.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);remove.setColorFilter(s.c.sub);
            remove.setBackgroundColor(Color.TRANSPARENT);row.addView(remove,dp(48),dp(48));
            remove.setOnClickListener(v->{list.remove(n);render();});
        });
    }
    private void add(String n,String name){
        if(n.isEmpty()){app.notice(UiText.t("Не удалось прочитать номер. Введи его вручную."));return;}
        if(list.containsKey(n))app.notice(UiText.t("Этот номер уже в списке"));
        if(!list.containsKey(n)||!name.isEmpty())list.put(n,name);
        draft=Mode.SELECTED;render();
    }
    private void enter(){
        EditText number=new EditText(this);number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        number.setHint("+7 …");number.setSingleLine(true);number.setPadding(dp(24),dp(16),dp(24),dp(16));
        AlertDialog d=new AlertDialog.Builder(this).setTitle(UiText.t("Добавить номер")).setView(number)
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Добавить"),null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=key(number.getText().toString());
            if(n.isEmpty()){number.setError(UiText.t("Нужен номер из 5–15 цифр без добавочного"));return;}
            add(n,"");d.dismiss();
        });
    }
    private void pick(){
        try{startActivityForResult(new Intent(Intent.ACTION_PICK,Phone.CONTENT_URI),PICK);}
        catch(ActivityNotFoundException|SecurityException e){app.notice(UiText.t("Выбор контакта недоступен. Добавь номер вручную."));}
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())||!android.provider.ContactsContract.AUTHORITY.equals(uri.getAuthority())){
            app.notice(UiText.t("Выбери номер в системных контактах или введи его вручную."));return;
        }
        try(Cursor c=getContentResolver().query(uri,new String[]{Phone.NUMBER,Phone.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()){
                String n=key(c.getString(0)),label=c.getString(1);
                if(c.moveToNext()){app.notice(UiText.t("Выбери один номер."));return;}
                add(n,label==null?"":label);return;
            }
        }catch(SecurityException ex){
            if(!app.readable()){
                new AlertDialog.Builder(this).setTitle(UiText.t("Нет доступа к выбранному номеру"))
                    .setMessage(UiText.t("Можно разрешить чтение контактов и выбрать номер заново или ввести его вручную."))
                    .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Разрешить"),(d,w)->requestPermissions(new String[]{READ},PICK_ACCESS)).show();
                return;
            }
        }catch(RuntimeException ignored){}
        app.notice(UiText.t("Не удалось получить номер. Введи его вручную."));
    }
    private void save(){
        if(draft==Mode.MANUAL){commit();return;}
        if(draft==Mode.OUTSIDE&&!app.readable()){
            requestPermissions(new String[]{READ},OUTSIDE_ACCESS);return;
        }
        if(draft==app.mode() && (draft!=Mode.SELECTED||list.equals(app.selected()))){commit();return;}
        String scope=draft==Mode.SELECTED?UiText.t("Выбрано номеров · ")+list.size():draft.label();
        new AlertDialog.Builder(this).setTitle(UiText.t("Включить автозапись?"))
            .setMessage(scope+UiText.t(". Запись начнётся после ответа по SIM. Собеседник не получит уведомление. Получи согласие заранее."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Включить"),(d,w)->commit()).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code!=OUTSIDE_ACCESS&&code!=PICK_ACCESS)return;
        if(!app.readable()){
            app.notice(UiText.t("Нет доступа. Настройки не изменены."));render();return;
        }
        if(code==PICK_ACCESS)pick();else if(draft==Mode.OUTSIDE)save();
    }
    private void commit(){
        if(!app.save(draft,list)){app.notice(UiText.t("Проверь настройки после завершения звонка."));return;}
        if(app.summary.opted()&&!app.summary.change(true)){finish();return;}
        app.notice(UiText.t("Сохранено · ")+app.mode().label());finish();
    }
}
