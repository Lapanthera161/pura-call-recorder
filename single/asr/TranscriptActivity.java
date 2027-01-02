package local.pura;

import android.app.*;
import android.provider.CalendarContract;
import java.time.*;
import java.time.format.DateTimeFormatter;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import java.util.*;
import static local.pura.SpeechRules.*;
import static local.pura.UiText.t;

// FIX: transcript and edits live only as long as this screen.
public final class TranscriptActivity extends SpeechPage {
    private SpeechEngine.Result result;
    private int me=UNKNOWN;
    private boolean group,manual,profileError,summary;
    private String contact="";
    private float[] lastProfile;
    private final List<TextView> labels=new ArrayList<>();
    private TextView assignment;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);screen(t("Расшифровка"));
        if(getIntent().getData()==null){finish();return;}
        group=getIntent().getBooleanExtra("group",false);
        String name=getIntent().getStringExtra("contact");
        if(name!=null && !group)contact=name;
        home();
    }
    private void voice(){stop();startActivity(new Intent(this,VoiceSetup.class));}
    @Override void home(){
        reset();stop();result=null;manual=false;me=UNKNOWN;labels.clear();
        LinearLayout c=s.card(list);
        title(c,getIntent().getStringExtra("date"));
        info(c,t("Русская речь · до 3 минут. Обработка на телефоне. Текст и правки доступны до закрытия экрана."));
        button(c,t("Начать расшифровку"),this::begin);
        s.action(c,t("Мой голос"),"calls",v->voice());
        info(c,t("Без образца Pura подпишет реплики номерами голосов. Можно указать свой голос вручную."));
    }
    private void begin(){
        process(t("Расшифровка"),stage->{
            SpeechEngine engine=SpeechEngine.load(this);
            float[] x=SpeechEngine.read(this,getIntent().getData());
            return engine.run(x,true,stage);
        },r->{result=r;identify();render();});
    }
    private void identify(){
        float[] next=null;profileError=false;
        try{next=store.read();}catch(Exception e){profileError=true;}
        if(!manual || !Arrays.equals(lastProfile,next)){
            manual=false;me=group?UNKNOWN:owner(next,result.speakers);
        }
        lastProfile=next;
    }
    @Override protected void onResume(){
        super.onResume();
        if(result!=null){identify();if(!summary)refresh();}
    }
    private String generic(int id){
        return id==BOTH?t("Вместе"):id<0?t("Речь"):t("Голос")+" "+(id+1);
    }
    private String label(int id){
        if(group || me<0 || id<0)return generic(id);
        if(id==me)return t("Я");
        return contact.isEmpty()?t("Собеседник"):contact;
    }
    private void refresh(){
        assignment.setText(profileError?t("Не удалось прочитать профиль. Создай образец заново."):
            me<0?t("Голоса без имён"):(manual?t("Выбрано вручную"):t("Совпадение с образцом"))+" · "+generic(me)+" — "+t("Я"));
        for(int i=0;i<labels.size();i++){
            Line line=result.lines.get(i);
            TextView v=labels.get(i);
            v.setText(label(line.id)+"     "+clock(line.time));
            v.setTextColor(me>=0 && line.id==me?s.c.accent:s.c.sub);
        }
    }
    private void choose(){
        new AlertDialog.Builder(this).setTitle(t("Какой голос твой?"))
            .setItems(new String[]{generic(0),generic(1),t("Оставить без имён")},(d,i)->{
                me=i==2?UNKNOWN:i;manual=true;refresh();
            }).show();
    }
    private void edit(Line line){
        int n=result.speakers.length;
        String[] items=new String[n+2];
        for(int i=0;i<n;i++)items[i]=label(i);
        items[n]=generic(BOTH);items[n+1]=generic(UNKNOWN);
        new AlertDialog.Builder(this).setTitle(t("Кто говорит?")).setItems(items,(d,i)->{
            line.id=i<n?i:i==n?BOTH:UNKNOWN;refresh();
        }).show();
    }
    // FIX: tabs share the same in-memory result and speaker corrections.
    private void tab(LinearLayout bar,boolean notes,String text){
        TextView v=s.text(bar,text,15,notes==summary?s.c.onAction:s.c.ink);
        v.setLayoutParams(new LinearLayout.LayoutParams(0,s.dp(48),1));
        v.setGravity(android.view.Gravity.CENTER);
        if(notes==summary)v.setBackground(s.shape(s.c.action,23));
        v.setSelected(notes==summary);
        v.setOnClickListener(view->{if(summary!=notes){summary=notes;render();}});
    }
    private void quote(LinearLayout card,Line l){
        TextView v=info(card,"▶  "+clock(l.time)+"   "+label(l.id)+"\n"+excerpt(l.text));
        v.setTextColor(s.c.ink);v.setTextSize(16);v.setLineSpacing(s.dp(3),1);
        v.setOnClickListener(x->listen(getIntent().getData(),Math.max(0,l.time-.15f),0));
    }
    private String excerpt(String text){
        if(text.length()<=170)return text;
        int n=text.lastIndexOf(' ',166);
        return text.substring(0,n>60?n:166)+"…";
    }
    private void showNotes(){
        CallNotes notes=new CallNotes(result.lines);
        LinearLayout c=s.card(list);
        title(c,t("Кратко"));
        info(c,t("Выдержки из разговора. Нажми на цитату, чтобы сверить её с записью."));
        if(notes.main.isEmpty())info(c,t("Мало речи для конспекта."));
        for(Line l:notes.main)quote(c,l);
        LinearLayout plans=s.card(list);
        title(plans,t("Договорённости"));
        if(notes.agreed.isEmpty())info(plans,t("Явного подтверждения в ответе не найдено."));
        for(Line l:notes.agreed){
            quote(plans,l);
            quote(plans,result.lines.get(result.lines.indexOf(l)+1));
        }
        LinearLayout dates=s.card(list);
        title(dates,t("Даты и время"));
        long time=getIntent().getLongExtra("callTime",-1);
        LocalDate day=time>0?Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate():null;
        Set<String> seen=new HashSet<>();
        if(day!=null){
            for(Line line:result.lines){
                for(CallDates.Slot slot:CallDates.find(line.text,day)){
                    if(!seen.add(slot.date+"/"+slot.time+"/"+slot.phrase))continue;
                    String when=(slot.date==null?t("Уточни дату"):slot.date.format(DATE))+"   "+
                        (slot.time==null?(slot.phrase.isEmpty()?t("Уточни время"):slot.phrase):slot.time.toString());
                    title(dates,when);
                    quote(dates,line);
                    s.action(dates,t("В календарь"),null,v->draft(slot));
                    s.divider(dates,0);
                }
            }
        }
        if(seen.isEmpty())info(dates,t("Точную дату или время не удалось выделить."));
        info(dates,t("Напоминание выбери в календаре. Проверь дату и время перед сохранением."));
        s.action(dates,t("Добавить вручную"),null,v->draft(new CallDates.Slot(null,null,"")));
        s.action(s.card(list),t("К расшифровке"),null,v->{summary=false;render();});
    }
    private static final String EVENT_TYPE="vnd.android.cursor.dir/event";
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.uuuu",Locale.ROOT);
    private void draft(CallDates.Slot slot){
        stop();
        LocalDate d=slot.date==null?LocalDate.now():slot.date;
        new DatePickerDialog(this,(view,y,m,day)->{
            LocalDate date=LocalDate.of(y,m+1,day);
            LocalTime time=slot.time==null?LocalTime.now().withSecond(0).withNano(0):slot.time;
            new TimePickerDialog(this,(picker,h,min)->{
                LocalDateTime value=date.atTime(h,min);
                if(value.isBefore(LocalDateTime.now())){
                    new AlertDialog.Builder(this).setTitle(t("Эта дата уже прошла"))
                        .setMessage(date.format(DATE)+"  "+value.toLocalTime())
                        .setNegativeButton(t("Отмена"),null)
                        .setPositiveButton(t("Изменить"),(a,b)->draft(new CallDates.Slot(LocalDate.now(),value.toLocalTime(),""))).show();
                    return;
                }
                ZoneId zone=ZoneId.systemDefault();
                if(zone.getRules().getValidOffsets(value).size()!=1){notice(t("Уточни время"));return;}
                long begin=value.atZone(zone).toInstant().toEpochMilli();
                Intent intent=new Intent(Intent.ACTION_INSERT)
                    .setDataAndType(CalendarContract.Events.CONTENT_URI,EVENT_TYPE)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,begin)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,begin+30*60*1000L)
                    .putExtra(CalendarContract.Events.TITLE,t("Событие из звонка"));
                try{startActivity(intent);}
                catch(android.content.ActivityNotFoundException unavailable){
                    try{startActivity(intent.setType(EVENT_TYPE));}
                    catch(RuntimeException e){notice(t("Не удалось открыть календарь."));}
                }catch(SecurityException denied){notice(t("Не удалось открыть календарь."));}
            },time.getHour(),time.getMinute(),true).show();
        },d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();
    }
    private void render(){
        reset();labels.clear();
        LinearLayout bar=s.box(true);bar.setBackground(s.shape(s.c.card,26));
        bar.setPadding(s.dp(3),s.dp(3),s.dp(3),s.dp(3));list.addView(bar,-1,-2);
        tab(bar,false,t("Расшифровка"));tab(bar,true,t("Конспект"));
        if(summary){showNotes();return;}
        LinearLayout first=s.card(list);
        title(first,clock(result.seconds)+"   ·   "+t("Голосов")+" "+result.speakers.length);
        assignment=info(first,"");
        if(!group && result.speakers.length==2){
            s.action(first,t("Указать свой голос"),null,v->choose());
            s.divider(first,0);
        }
        s.action(first,t("Мой голос"),"calls",v->voice());
        info(first,t("Коснись текста, чтобы слушать с этой реплики. Нажми на подпись, чтобы исправить говорящего."));
        for(Line line:result.lines){
            LinearLayout c=s.card(list);
            TextView who=title(c,"");who.setTextSize(15);who.setMinHeight(s.dp(44));
            who.setOnClickListener(v->edit(line));labels.add(who);
            TextView words=info(c,line.text);words.setTextSize(18);words.setTextColor(s.c.ink);
            words.setMinHeight(s.dp(48));words.setLineSpacing(s.dp(4),1);
            words.setOnClickListener(v->listen(getIntent().getData(),Math.max(0,line.time-.15f),0));
        }
        refresh();
    }
}
