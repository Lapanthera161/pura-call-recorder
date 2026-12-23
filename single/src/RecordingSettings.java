package local.pura;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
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
    private static final int INK=0xff162f30, SUB=0xff496260, GREEN=0xff006857, LIGHT=0xffe1f1ec;
    private final Map<String,String> list=new TreeMap<>();
    private final Map<Mode,RadioButton> radios=new EnumMap<>(Mode.class);
    private Mode draft;
    private TextView hint;
    private LinearLayout selection,items;
    private Button apply;
    private App app;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    private LinearLayout card(LinearLayout parent){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(shape(Color.WHITE,20));l.setPadding(dp(16),dp(8),dp(16),dp(10));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
        parent.addView(l,lp);return l;
    }
    private TextView line(LinearLayout p,String text,int size,int color){
        TextView v=new TextView(this);v.setText(text);v.setTextColor(color);v.setTextSize(size);
        v.setPadding(0,dp(8),0,dp(8));p.addView(v);return v;
    }
    private Button button(LinearLayout p,String title,boolean primary,View.OnClickListener click){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);
        b.setMinHeight(dp(48));b.setTextColor(primary?Color.WHITE:GREEN);
        b.setBackground(shape(primary?GREEN:LIGHT,14));b.setOnClickListener(click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);
        p.addView(b,lp);return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        app=App.self;draft=app.mode();list.putAll(app.selected());
        if(state!=null){
            draft=restore(state.getString("draft"),false);
            Bundle saved=state.getBundle("draftList");
            if(saved!=null){list.clear();for(String k:saved.keySet())list.put(k,saved.getString(k,""));}
        }
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfff5f9f8);
        root.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left+dp(18),i.top+dp(7),i.right+dp(18),i.bottom+dp(12));return in;
        });
        setContentView(root);
        int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        getWindow().getInsetsController().setSystemBarsAppearance(flags,flags);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);root.addView(header);
        ImageButton back=new ImageButton(this);back.setImageResource(android.R.drawable.ic_menu_revert);
        back.setBackground(shape(Color.WHITE,24));back.setColorFilter(GREEN);back.setContentDescription("Назад");
        back.setOnClickListener(v->finish());header.addView(back,dp(44),dp(44));
        TextView title=line(header,"Настройки записи",22,INK);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(12),dp(10),0,dp(10));
        ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
        line(body,"Сейчас · "+app.mode().label,14,SUB);
        LinearLayout modes=card(body);
        for(Mode m:Mode.values()){
            RadioButton radio=new RadioButton(this);radio.setSaveEnabled(false);
            radio.setText(m.label);radio.setMinHeight(dp(52));radio.setTextSize(17);radio.setTextColor(INK);
            radio.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
            radio.setPadding(dp(6),0,0,0);radio.setOnClickListener(v->{draft=m;render();});
            modes.addView(radio,-1,-2);radios.put(m,radio);
        }
        hint=line(modes,"",14,SUB);
        selection=card(body);
        button(selection,"Выбрать контакт",false,v->pick());
        button(selection,"Добавить номер",false,v->enter());
        items=new LinearLayout(this);items.setOrientation(LinearLayout.VERTICAL);selection.addView(items);
        button(body,"Мои записи",false,v->startActivity(new Intent(this,Player.class)));
        line(body,"Изменения вступят в силу после сохранения. Для остановки во время разговора нажми «Запись».",14,SUB);
        apply=button(root,"Сохранить",true,v->save());
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("draft",draft.name());
        Bundle saved=new Bundle();list.forEach(saved::putString);state.putBundle("draftList",saved);
    }
    @Override public void onResume(){super.onResume();render();}
    private void render(){
        for(Mode m:Mode.values())radios.get(m).setChecked(m==draft);
        selection.setVisibility(draft==Mode.SELECTED?View.VISIBLE:View.GONE);
        String msg;
        switch(draft){
            case ALL:msg="Входящие и исходящие звонки по SIM после ответа.";break;
            case SELECTED:msg="Только добавленные номера. Для контакта с несколькими номерами добавь каждый нужный номер отдельно.";break;
            case OUTSIDE:msg="Только определившиеся номера, которых нет в телефонной книге. "+
                (app.readable()?"При ошибке поиска автозаписи не будет.":"Для проверки нужен доступ к контактам. Без доступа автозапись этого режима приостановлена.");break;
            default:msg="Начинай запись кнопкой в звонилке после ответа.";
        }
        if(!app.enabled())msg="Сначала разреши подключение службы на главном экране Pura.";
        hint.setText(msg);
        apply.setEnabled(app.enabled()&&(draft!=Mode.SELECTED||!list.isEmpty()));
        apply.setAlpha(apply.isEnabled()?1f:.48f);
        items.removeAllViews();
        if(draft!=Mode.SELECTED)return;
        line(items,list.isEmpty()?"Добавь хотя бы один номер.":"Номеров в списке · "+list.size(),14,SUB);
        list.forEach((n,name)->{
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);items.addView(row);
            TextView contact=line(row,name.isEmpty()?n:name+"\n"+n,16,INK);
            contact.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            ImageButton remove=new ImageButton(this);remove.setContentDescription("Убрать "+n);
            remove.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);remove.setColorFilter(SUB);
            remove.setBackgroundColor(Color.TRANSPARENT);row.addView(remove,dp(48),dp(48));
            remove.setOnClickListener(v->{list.remove(n);render();});
        });
    }
    private void add(String n,String name){
        if(n.isEmpty()){app.notice("Не удалось прочитать номер. Введи его вручную.");return;}
        if(list.containsKey(n))app.notice("Этот номер уже в списке");
        if(!list.containsKey(n)||!name.isEmpty())list.put(n,name);
        draft=Mode.SELECTED;render();
    }
    private void enter(){
        EditText number=new EditText(this);number.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        number.setHint("+7 …");number.setSingleLine(true);number.setPadding(dp(24),dp(16),dp(24),dp(16));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Добавить номер").setView(number)
            .setNegativeButton("Отмена",null).setPositiveButton("Добавить",null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=key(number.getText().toString());
            if(n.isEmpty()){number.setError("Нужен номер из 5–15 цифр без добавочного");return;}
            add(n,"");d.dismiss();
        });
    }
    private void pick(){
        try{startActivityForResult(new Intent(Intent.ACTION_PICK,Phone.CONTENT_URI),PICK);}
        catch(ActivityNotFoundException|SecurityException e){app.notice("Выбор контакта недоступен. Добавь номер вручную.");}
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())||!android.provider.ContactsContract.AUTHORITY.equals(uri.getAuthority())){
            app.notice("Выбери номер в системных контактах или введи его вручную.");return;
        }
        try(Cursor c=getContentResolver().query(uri,new String[]{Phone.NUMBER,Phone.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()){
                String n=key(c.getString(0)),label=c.getString(1);
                if(c.moveToNext()){app.notice("Выбери один номер.");return;}
                add(n,label==null?"":label);return;
            }
        }catch(SecurityException ex){
            if(!app.readable()){
                new AlertDialog.Builder(this).setTitle("Нет доступа к выбранному номеру")
                    .setMessage("Можно разрешить чтение контактов и выбрать номер заново или ввести его вручную.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Разрешить",(d,w)->requestPermissions(new String[]{READ},PICK_ACCESS)).show();
                return;
            }
        }catch(RuntimeException ignored){}
        app.notice("Не удалось получить номер. Введи его вручную.");
    }
    private void save(){
        if(draft==Mode.MANUAL){commit();return;}
        if(draft==Mode.OUTSIDE&&!app.readable()){
            requestPermissions(new String[]{READ},OUTSIDE_ACCESS);return;
        }
        if(draft==app.mode() && (draft!=Mode.SELECTED||list.equals(app.selected()))){commit();return;}
        String scope=draft==Mode.SELECTED?"Выбрано номеров · "+list.size():draft.label;
        new AlertDialog.Builder(this).setTitle("Включить автозапись?")
            .setMessage(scope+". Запись начнётся после ответа по SIM. Собеседник не получит уведомление. Получи согласие заранее.")
            .setNegativeButton("Отмена",null).setPositiveButton("Включить",(d,w)->commit()).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code!=OUTSIDE_ACCESS&&code!=PICK_ACCESS)return;
        if(!app.readable()){
            app.notice("Нет доступа. Настройки не изменены.");render();return;
        }
        if(code==PICK_ACCESS)pick();else if(draft==Mode.OUTSIDE)save();
    }
    private void commit(){
        if(!app.save(draft,list)){app.notice("Проверь настройки после завершения звонка.");return;}
        app.notice("Сохранено · "+app.mode().label);finish();
    }
}
