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

// FIX: only completed results are stored. No contact name or voice vector enters a snapshot.
public final class TranscriptActivity extends SpeechPage {
    private TranscriptData result;
    private TranscriptStore saved;
    private float[][] live;
    private boolean group,profileError,summary,loadFailed,saveFailed,saving;
    private int page,revision;
    private static final int PAGE=50;
    private String contact="";
    private final List<TextView> labels=new ArrayList<>();
    private List<Paragraph> blocks=Collections.emptyList();
    private TextView assignment,status;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        summary=state==null?getIntent().getBooleanExtra("summary",false):state.getBoolean("summary");
        String title=getIntent().getStringExtra("contact");
        screen(title==null||title.isEmpty()?getIntent().getStringExtra("date"):title);
        if(title!=null&&!title.isEmpty()){
            TextView subtitle=new TextView(this);subtitle.setText(getIntent().getStringExtra("date"));
            subtitle.setTextColor(s.c.sub);subtitle.setTextSize(13);subtitle.setPadding(s.dp(56),0,0,s.dp(10));
            ((LinearLayout)footer.getParent()).addView(subtitle,1);
        }
        String hash=getIntent().getStringExtra("audioHash");
        if(getIntent().getData()==null || hash==null){finish();return;}
        saved=new TranscriptStore(this,getIntent().getData(),hash);
        group=getIntent().getBooleanExtra("group",false);
        String name=getIntent().getStringExtra("contact");
        if(name!=null && !group)contact=name;
        restore();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("summary",summary);super.onSaveInstanceState(state);
    }
    private void restore(){
        loadFailed=false;
        process(t("Расшифровка"),stage->saved.read(),r->{
            if(r==null){home();return;}
            result=r;identify();render();
        });
    }
    @Override void home(){
        reset();stop();result=null;live=null;page=0;revision++;
        saveFailed=false;saving=false;labels.clear();
        LinearLayout c=s.card(list);
        title(c,getIntent().getStringExtra("date"));
        if(saved.exists()){
            info(c,loadFailed?t("Не удалось открыть сохранённый текст. Проверь доступ к записи."):t("Расшифровка и конспект сохранены на телефоне."));
            button(c,t("Открыть расшифровку"),this::restore);
            removeAction(c);
            return;
        }
        info(c,t("Русская речь. Обработка на телефоне. Готовый текст, конспект и правки сохранятся здесь в зашифрованном виде."));
        info(c,t("До окончания обработки оставь этот экран открытым. Длинные записи займут больше времени."));
        button(c,t("Начать расшифровку"),this::begin);
        info(c,t("Без образца Pura подпишет реплики номерами голосов. Можно указать свой голос вручную."));
    }
    @Override void failed(Exception e){
        loadFailed=true;super.failed(e);
    }
    static final class Completed {
        TranscriptData data;
        float[][] speakers;
        boolean failed;
    }
    // FIX: both entry points use the same local job, encrypted store and profile checks.
    static Completed recognize(android.content.Context context,TranscriptStore saved,SpeechStore store,
        boolean group,long time,java.util.function.Consumer<String> stage)throws Exception{
        saved.verify();
        SpeechEngine.Result r=saved.run(SpeechEngine.load(context),stage);
        SpeechEngine.active();
        stage.accept(t("Сохраняю текст и конспект…"));
        Completed done=new Completed();
        done.speakers=r.speakers;
        TranscriptData data=done.data=new TranscriptData(r.lines,r.speakers.length,r.seconds);
        if(time>0)data.day=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
        data.prepare();
        try{auto(data,r.speakers,group,store);}catch(Exception unavailable){data.me=UNKNOWN;}
        SpeechEngine.active();
        try{saved.write(data);}
        catch(InterruptedException stopped){throw stopped;}
        catch(Exception failure){done.failed=true;}
        return done;
    }
    private void begin(){
        process(t("Расшифровка"),stage->recognize(this,saved,store,group,getIntent().getLongExtra("callTime",-1),stage),done->{
            result=done.data;live=done.speakers;saveFailed=done.failed;
            identify();render();
        });
    }
    static void auto(TranscriptData data,float[][] voices,boolean group,SpeechStore store)throws Exception{
        if(group || data.manual)return;
        String tag=store.tag();
        if(!tag.equals(data.profileTag)){
            data.me=voices==null?UNKNOWN:owner(store.read(),voices);
            data.profileTag=tag;
        }
    }
    private void identify(){
        profileError=false;
        try{auto(result,live,group,store);}
        catch(Exception e){profileError=true;result.me=UNKNOWN;}
    }
    @Override protected void onResume(){
        super.onResume();
        if(result!=null && !processing()){
            int before=result.me;String prior=result.profileTag;identify();
            if(live!=null && !prior.equals(result.profileTag) && !profileError)persist();
            if(summary){if(before!=result.me)render();}
            else refresh();
        }
    }
    private void removeAction(LinearLayout card){
        s.action(card,t("Удалить расшифровку"),null,v->new AlertDialog.Builder(this)
            .setTitle(t("Удалить текст, конспект и правки?"))
            .setMessage(t("Аудиозапись и голосовой профиль останутся."))
            .setNegativeButton(t("Отмена"),null)
            .setPositiveButton(t("Удалить"),(d,i)->{
                revision++;
                process(t("Удалить расшифровку"),stage->saved.delete(),ok->{
                    if(!ok)notice(t("Не удалось удалить сохранённый текст."));
                    home();
                });
            }).show());
    }
    private void savedStatus(){
        status.setText(saving?t("Сохраняю текст и конспект…"):saveFailed?t("Не удалось сохранить. Проверь свободное место и нажми здесь для повтора."):
            t("Расшифровка и конспект сохранены на телефоне."));
        status.setOnClickListener(v->{if(!saving && saveFailed)persist();});
    }
    // FIX: edits survive a quick Back. The next open or delete is serialized behind the save.
    private void persist(){
        int ticket=++revision;saving=true;
        TranscriptData copy=result.snapshot();
        status.setText(t("Сохраняю текст и конспект…"));
        SpeechEngine.queue.execute(()->{
            copy.prepare();
            boolean failed;
            try{saved.write(copy);failed=false;}catch(Exception e){failed=true;}
            boolean error=failed;
            handler.post(()->{
                if(ticket!=revision || isDestroyed() || result==null)return;
                saveFailed=error;
                saving=false;result.notes=copy.notes.link(copy.lines,result.lines);
                if(summary)render();else{savedStatus();refresh();}
            });
        });
    }
    private String generic(int id){
        return id==BOTH?t("Вместе"):id<0?t("Речь"):t("Голос")+" "+(id+1);
    }
    private String label(int id){
        if(group || result.me<0 || id<0)return generic(id);
        if(id==result.me)return t("Я");
        return contact.isEmpty()?t("Собеседник"):contact;
    }
    private void refresh(){
        assignment.setText(profileError?t("Не удалось прочитать профиль. Создай образец заново."):
            result.me<0?t("Голоса без имён"):(result.manual?t("Выбрано вручную"):t("Совпадение с образцом"))+" · "+generic(result.me)+" — "+t("Я"));
        for(int i=0;i<labels.size();i++){
            Line line=result.lines.get(blocks.get(page*PAGE+i).from);
            TextView v=labels.get(i);
            v.setText(label(line.id)+"     "+clock(line.time));
            v.setTextColor(result.me>=0 && line.id==result.me?s.c.accent:s.c.sub);
        }
    }
    private void choose(){
        new AlertDialog.Builder(this).setTitle(t("Какой голос твой?"))
            .setItems(new String[]{generic(0),generic(1),t("Оставить без имён")},(d,i)->{
                result.me=i==2?UNKNOWN:i;result.manual=true;result.profileTag="";refresh();persist();
            }).show();
    }
    // FIX: also works for a saved 2210 result. Group calls never infer the other person's identity.
    private void review(){
        if(saving || group || result.count<2)return;
        if(live!=null || result.count>6 || !store.exists()){review(live);return;}
        TranscriptData cached=result;
        process(t("Проверить голоса"),stage->{
            try{
                SpeechEngine.Result part=saved.preview(stage);
                if(part.speakers.length!=cached.count)return (float[][])null;
                // The first non-empty window establishes global ids. Never reuse an empty preview.
                for(Line line:cached.lines)if(line.id>=0 && line.time<part.seconds)return part.speakers;
            }catch(InterruptedException stopped){throw stopped;}
            catch(Exception unavailable){return null;}
            return null;
        },voices->{live=voices;render();review(voices);});
    }
    private void review(float[][] voices){
        if(group || result==null)return;
        boolean[] proposal=null;
        if(voices!=null){
            try{proposal=suggest(store.read(),voices);}catch(Exception unavailable){profileError=true;}
        }
        if(result.count==2){
            if(proposal!=null && !result.manual){
                try{result.profileTag=store.tag();result.me=proposal[0]?0:1;refresh();persist();return;}
                catch(Exception unavailable){profileError=true;}
            }
            choose();return;
        }
        final boolean[] mine=proposal==null?new boolean[result.count]:proposal;
        String[] items=new String[result.count];
        for(int i=0;i<items.length;i++){
            items[i]=generic(i);
            for(Line line:result.lines)if(line.id==i){
                items[i]+="  ·  "+clock(line.time);break;
            }
        }
        AlertDialog d=new AlertDialog.Builder(this)
            .setTitle(proposal==null?t("Отметь все свои голоса"):t("Проверь свои голоса по образцу"))
            .setMultiChoiceItems(items,mine,(box,i,checked)->mine[i]=checked)
            .setNegativeButton(t("Отмена"),null)
            .setPositiveButton(t("Применить"),null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            TranscriptData paired=result.pair(mine);
            if(paired==null){notice(t("Выбери хотя бы один голос для каждого участника."));return;}
            d.dismiss();result=paired;live=null;profileError=false;
            render();persist();
        });
    }
    // FIX: allow correcting a single part even when the displayed voice was merged manually.
    private void edit(Paragraph block){
        if(block.to==block.from+1){assign(block);return;}
        String[] parts=new String[1+block.to-block.from];
        parts[0]=t("Всю реплику");
        for(int i=block.from;i<block.to;i++){
            Line line=result.lines.get(i);
            parts[1+i-block.from]=clock(line.time)+"   "+excerpt(line.text);
        }
        new AlertDialog.Builder(this).setTitle(t("Какую часть исправить?")).setItems(parts,(d,i)->{
            int index=block.from+i-1;
            assign(i==0?block:new Paragraph(index,index+1));
        }).show();
    }
    private void assign(Paragraph block){
        int n=result.count;
        String[] items=new String[n+2];
        for(int i=0;i<n;i++)items[i]=label(i);
        items[n]=generic(BOTH);items[n+1]=generic(UNKNOWN);
        new AlertDialog.Builder(this).setTitle(t("Кто говорит?")).setItems(items,(d,i)->{
            int id=i<n?i:i==n?BOTH:UNKNOWN;
            if(result.lines.get(block.from).id==id)return;
            for(int j=block.from;j<block.to;j++)result.lines.get(j).id=id;
            render(block.from);persist();
        }).show();
    }
    // FIX: tabs share the same in-memory result and speaker corrections.
    private void tab(LinearLayout bar,boolean notes,String text){
        TextView v=s.text(bar,text,15,notes==summary?s.c.accent:s.c.sub);
        v.setLayoutParams(new LinearLayout.LayoutParams(0,s.dp(48),1));
        v.setGravity(android.view.Gravity.CENTER);
        if(notes==summary)v.setBackground(s.shape(s.c.soft,23));
        v.setSelected(notes==summary);
        v.setOnClickListener(view->{if(summary!=notes){summary=notes;render();}});
    }
    private void quote(LinearLayout card,Line l){
        TextView who=s.text(card,label(l.id)+"   ▶ "+clock(l.time),14,s.c.accent);
        who.setPadding(0,s.dp(6),0,0);
        TextView v=info(card,excerpt(Punctuation.format(l.text)));
        v.setTextColor(s.c.ink);v.setTextSize(16);v.setLineSpacing(s.dp(3),1);
        v.setOnClickListener(x->{
            if(saveFailed || saving || getCallingActivity()==null){
                listen(getIntent().getData(),Math.max(0,l.time-.15f),0);return;
            }
            setResult(RESULT_OK,new Intent().setData(getIntent().getData())
                .putExtra("audioHash",getIntent().getStringExtra("audioHash")).putExtra("offset",Math.round(l.time*1000)));
            finish();
        });
        who.setOnClickListener(x->v.performClick());
    }
    private String excerpt(String text){
        if(text.length()<=170)return text;
        int n=text.lastIndexOf(' ',166);
        return text.substring(0,n>60?n:166)+"…";
    }
    private void section(LinearLayout card,String name,String icon){
        TextView header=title(card,name);
        android.graphics.drawable.Drawable badge=s.icon(icon);badge.setTint(s.c.accent);
        header.setCompoundDrawablesRelativeWithIntrinsicBounds(badge,null,null,null);
        header.setCompoundDrawablePadding(s.dp(9));header.setGravity(android.view.Gravity.CENTER_VERTICAL);
    }
    private void showNotes(){
        CallNotes notes=result.notes;
        LinearLayout c=s.card(list);
        section(c,t("Кратко"),"notes");
        if(notes.main.isEmpty())info(c,t("Мало речи для конспекта."));
        for(Line l:notes.main)quote(c,l);
        LinearLayout plans=s.card(list);
        section(plans,t("Договорённости"),"agreed");
        if(notes.agreed.isEmpty())info(plans,t("Явного подтверждения в ответе не найдено."));
        for(Line l:notes.agreed){
            quote(plans,l);
            quote(plans,result.lines.get(result.lines.indexOf(l)+1));
        }
        LinearLayout dates=s.card(list);
        section(dates,t("Даты и время"),"calendar");
        for(TranscriptData.Mention mention:result.dates){
            CallDates.Slot slot=mention.slot;
            String when=(slot.date==null?t("Уточни дату"):slot.date.format(DATE))+"   "+
                (slot.time==null?(slot.phrase.isEmpty()?t("Уточни время"):slot.phrase):slot.time.toString());
            title(dates,when);
            quote(dates,result.lines.get(mention.index));
            s.action(dates,t("В календарь"),null,v->draft(slot));
            s.divider(dates,0);
        }
        if(result.dates.isEmpty())info(dates,t("Точную дату или время не удалось выделить."));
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
    private void render(){render(-1);}
    private void render(int anchor){
        reset();labels.clear();
        LinearLayout bar=s.box(true);bar.setBackground(s.shape(s.c.card,26));
        bar.setPadding(s.dp(3),s.dp(3),s.dp(3),s.dp(3));list.addView(bar,-1,-2);
        tab(bar,false,t("Расшифровка"));tab(bar,true,t("Конспект"));
        if(summary){
            if(saving||saveFailed){status=info(s.card(list),"");savedStatus();}
            if(result.notes!=null)showNotes();return;
        }
        LinearLayout first=s.card(list);
        title(first,clock(result.seconds)+"   ·   "+t("Голосов")+" "+result.count);
        status=info(first,"");savedStatus();
        assignment=info(first,"");
        if(!group && result.count>2){
            s.action(first,t("Здесь двое"),null,v->review());
            info(first,t("Отметь свои голоса. Остальные получат имя собеседника. Сначала можно прослушать реплики ниже."));
        }
        if(!group && result.count==2){
            if(result.me<0 && !result.manual && store.exists() && live==null)
                s.action(first,t("Проверить голоса"),null,v->review());
            s.action(first,t("Указать свой голос"),null,v->choose());
            s.divider(first,0);
        }
        info(first,t("Коснись текста, чтобы слушать с этой реплики. Нажми на подпись, чтобы исправить говорящего."));
        // FIX: calculate pages after merging adjacent turns, including restored and relabeled ones.
        blocks=paragraphs(result.lines);
        int target=-1;
        if(anchor>=0){
            for(int i=0;i<blocks.size();i++)if(blocks.get(i).to>anchor){target=i;page=i/PAGE;break;}
        }
        page=Math.min(page,Math.max(0,blocks.size()-1)/PAGE);
        int start=page*PAGE,end=Math.min(start+PAGE,blocks.size());
        if(blocks.size()>PAGE)info(first,(start+1)+" – "+end+" / "+blocks.size());
        if(page>0)s.action(first,t("Предыдущие реплики"),null,v->{page--;render();});
        for(int index=start;index<end;index++){
            Paragraph block=blocks.get(index);
            Line line=result.lines.get(block.from);
            LinearLayout c=s.card(list);
            TextView who=title(c,"");who.setTextSize(15);who.setMinHeight(s.dp(44));
            who.setOnClickListener(v->edit(block));labels.add(who);
            TextView words=info(c,Punctuation.format(block.text(result.lines)));words.setTextSize(18);words.setTextColor(s.c.ink);
            words.setMinHeight(s.dp(48));words.setLineSpacing(s.dp(4),1);
            words.setOnClickListener(v->listen(getIntent().getData(),Math.max(0,line.time-.15f),0));
            if(index==target)c.post(()->{if(c.getParent()==list)((ScrollView)list.getParent()).scrollTo(0,c.getTop());});
        }
        LinearLayout actions=s.card(list);
        if(end<blocks.size())button(actions,t("Следующие реплики"),()->{page++;render();});
        if(page>0)s.action(actions,t("Предыдущие реплики"),null,v->{page--;render();});
        removeAction(actions);
        refresh();
    }
}
