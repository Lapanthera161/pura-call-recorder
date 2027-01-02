package local.pura;

import android.graphics.Typeface;
import android.view.*;
import android.text.*;
import android.text.style.*;
import android.widget.*;
import java.util.concurrent.Future;
import static android.view.WindowManager.LayoutParams.FLAG_SECURE;
import static local.pura.UiText.t;

// FIX: a private, disposable transcript for the selected file. The host owns playback and seeking.
final class PlayerTranscript implements RecordingView.Inline {
    private final RecordingView player;
    private final Player host;
    private final PuraStyle s;
    private final FrameLayout root;
    private final boolean protectedBefore,group;
    private final long day;
    private final TranscriptStore saved;
    private Future<?> job;
    private boolean closed,follow=true;
    private ListView list;
    private TextView resume;
    private SpeechTimeline timeline;
    private int me=SpeechRules.UNKNOWN,current=-1,anchor=-1;
    private String name="";
    private int generation;

    PlayerTranscript(RecordingView view){
        player=view;host=view.host;s=new PuraStyle(host);
        group=host.conference();day=host.callTime();
        protectedBefore=(host.getWindow().getAttributes().flags&FLAG_SECURE)!=0;
        host.getWindow().addFlags(FLAG_SECURE);
        root=new FrameLayout(host);root.setBackground(s.shape(s.c.card,22));root.setClipToOutline(true);
        saved=new TranscriptStore(host,view.file,view.hash);
        load(false);
    }
    public View view(){return root;}
    public void close(){
        closed=true;generation++;
        if(job!=null)job.cancel(true);
        root.setKeepScreenOn(false);root.removeAllViews();
        if(!protectedBefore)host.getWindow().clearFlags(FLAG_SECURE);
    }
    private TextView message(String text,String label,Runnable action){
        root.removeAllViews();
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);
        root.addView(scroll,-1,-1);
        LinearLayout box=s.box(false);box.setGravity(Gravity.CENTER);
        box.setPadding(s.dp(20),s.dp(12),s.dp(20),s.dp(12));scroll.addView(box);
        TextView status=s.text(box,text,15,s.c.sub);
        status.setGravity(Gravity.CENTER);status.setPadding(0,0,0,s.dp(12));
        if(action!=null)s.pill(box,label,v->action.run());
        return status;
    }
    private void load(boolean create){
        if(closed)return;
        if(create && (App.self.busy || App.self.call())){player.notice(t("Дождись завершения звонка."));return;}
        int ticket=++generation;
        root.setKeepScreenOn(create);
        TextView progress=message(t("Открываю…"),t("Отмена"),()->player.showText(false));
        job=SpeechEngine.queue.submit(()->{
            try{
                SpeechStore voice=new SpeechStore(host);
                TranscriptData result=saved.read();
                if(result==null && !create){
                    deliver(ticket,()->message(t("До окончания обработки оставь этот экран открытым. Длинные записи займут больше времени."),
                        t("Начать расшифровку"),()->load(true)));
                    return;
                }
                boolean unsaved=false;
                if(result==null){
                    TranscriptActivity.Completed done=TranscriptActivity.recognize(host,saved,voice,group,day,
                        status->host.runOnUiThread(()->{if(generation==ticket)progress.setText(status);}));
                    result=done.data;unsaved=done.failed;
                }else{
                    try{TranscriptActivity.auto(result,null,group,voice);}
                    catch(Exception unavailable){result.me=SpeechRules.UNKNOWN;}
                }
                SpeechEngine.active();
                SpeechTimeline display=new SpeechTimeline(result);
                int owner=result.me;
                boolean warn=unsaved;
                deliver(ticket,()->{
                    if(warn)player.notice(t("Не удалось сохранить. Проверь свободное место."));
                    render(display,owner);
                });
            }catch(Exception|LinkageError|OutOfMemoryError error){
                deliver(ticket,()->message(error instanceof SpeechEngine.Silent?
                    t("Не удалось разобрать речь. Попробуй другую запись."):
                    t("Не удалось обработать запись. Проверь доступ к файлу и свободное место."),
                    t("Открыть расшифровку"),()->host.transcript(false)));
            }
        });
    }
    private void deliver(int ticket,Runnable task){
        host.runOnUiThread(()->{
            if(closed || generation!=ticket || player.disposed || host.isDestroyed())return;
            root.setKeepScreenOn(false);job=null;task.run();
        });
    }
    private String label(int id){
        if(id==SpeechRules.BOTH)return t("Вместе");
        if(id<0)return t("Речь");
        if(group || me<0)return t("Голос")+" "+(id+1);
        if(id==me)return t("Я");
        return name.isEmpty()?t("Собеседник"):name;
    }
    public void refreshSpeaker(){
        name=host.speakerName();
        if(list!=null)for(int i=0;i<list.getChildCount();i++)((Turn)list.getChildAt(i)).caption();
    }
    private void render(SpeechTimeline display,int owner){
        timeline=display;me=owner;refreshSpeaker();root.removeAllViews();
        list=new ListView(host);list.setDivider(null);list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        list.setPadding(s.dp(18),s.dp(9),s.dp(18),s.dp(12));list.setClipToPadding(false);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return timeline.rows.size();}
            public SpeechTimeline.Row getItem(int i){return timeline.rows.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                Turn turn=recycled instanceof Turn?(Turn)recycled:new Turn();
                turn.bind(i);return turn;
            }
        });
        root.addView(list,-1,-1);
        resume=new TextView(host);resume.setText(t("К текущей фразе"));resume.setGravity(Gravity.CENTER);
        resume.setTextColor(s.c.accent);resume.setTextSize(15);resume.setElevation(s.dp(4));
        resume.setBackground(s.shape(s.c.card,24));resume.setPadding(s.dp(16),0,s.dp(16),0);
        resume.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,s.dp(46),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=s.dp(10);root.addView(resume,lp);
        resume.setOnClickListener(v->{follow=true;resume.setVisibility(View.GONE);reveal();});
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScroll(AbsListView view,int a,int b,int c){}
            public void onScrollStateChanged(AbsListView view,int state){
                if(state==SCROLL_STATE_TOUCH_SCROLL){follow=false;resume.setVisibility(View.VISIBLE);}
            }
        });
        sync(player.pos);
    }
    public void sync(int ms){
        if(timeline==null || closed)return;
        int target=timeline.at(ms);
        int near=timeline.nearest(ms);
        if(target==current && anchor==near)return;
        current=target;anchor=near;
        for(int i=0;i<list.getChildCount();i++)((Turn)list.getChildAt(i)).highlight();
        reveal();
    }
    private void reveal(){
        if(!follow || anchor<0 || closed)return;
        int target=anchor;
        list.post(()->{
            if(closed || !follow || anchor!=target || list.getHeight()==0)return;
            SpeechTimeline.Cue cue=timeline.cues.get(target);
            int i=cue.row-list.getFirstVisiblePosition();
            Turn turn=(Turn)list.getChildAt(i);
            if(turn==null || turn.index!=cue.row){
                list.setSelectionFromTop(cue.row,list.getHeight()/4);
                list.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                    public void onLayoutChange(View v,int l,int t,int r,int b,int x,int y,int z,int w){
                        v.removeOnLayoutChangeListener(this);
                        if(!closed && anchor==target && list.getChildAt(cue.row-list.getFirstVisiblePosition())!=null)reveal();
                    }
                });
                return;
            }
            Layout layout=turn.body.getLayout();
            if(layout==null)return;
            int y=turn.body.getTop()+layout.getLineTop(layout.getLineForOffset(cue.start));
            int bottom=turn.body.getTop()+layout.getLineBottom(layout.getLineForOffset(Math.max(cue.start,cue.end-1)));
            if(turn.getTop()+y<s.dp(5) || turn.getTop()+bottom>list.getHeight()-s.dp(6))
                list.setSelectionFromTop(cue.row,list.getHeight()/3-y);
        });
    }
    private final class Turn extends LinearLayout {
        final TextView who,body;
        int index,tap,lit=-1;
        SpeechTimeline.Row row;
        Spannable words;
        final BackgroundColorSpan bg=new BackgroundColorSpan(s.c.soft);
        final ForegroundColorSpan fg=new ForegroundColorSpan(s.c.accent);
        Turn(){
            super(host);setOrientation(VERTICAL);setPadding(0,s.dp(7),0,s.dp(8));
            who=s.text(this,"",14,s.c.sub);who.setTypeface(Typeface.DEFAULT_BOLD);
            who.setMinHeight(s.dp(24));who.setPadding(0,0,0,s.dp(4));who.setGravity(Gravity.CENTER_VERTICAL);
            who.setOnClickListener(v->host.transcript(false));
            body=s.text(this,"",17,s.c.sub);body.setLineSpacing(s.dp(3),1);
            body.setOnTouchListener((v,e)->{
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                    int offset=body.getOffsetForPosition(e.getX(),e.getY());
                    tap=row.first;
                    while(tap+1<row.limit && timeline.cues.get(tap+1).start<=offset)tap++;
                }
                return false;
            });
            body.setOnClickListener(v->{
                int dest=timeline.cues.get(tap).ms;
                tap=row.first;follow=true;resume.setVisibility(GONE);host.jump(dest);reveal();
            });
        }
        void bind(int i){
            index=i;row=timeline.rows.get(i);tap=row.first;lit=-1;
            body.setText(row.text,TextView.BufferType.SPANNABLE);words=(Spannable)body.getText();
            caption();paint(false);highlight();
        }
        void caption(){who.setText(label(row.speaker)+"    "+SpeechPage.clock(timeline.cues.get(row.first).ms/1000f));}
        void paint(boolean active){
            who.setTextColor(active?s.c.accent:s.c.sub);body.setTextColor(active?s.c.ink:s.c.sub);
            android.graphics.drawable.Drawable wave=active?s.icon("calls"):null;
            if(wave!=null){wave.setTint(s.c.accent);wave.setBounds(0,0,s.dp(18),s.dp(18));}
            who.setCompoundDrawablesRelative(null,null,wave,null);
        }
        void highlight(){
            int next=current>=row.first && current<row.limit?current:-1;
            if(lit==next)return;
            if(lit>=0){words.removeSpan(bg);words.removeSpan(fg);}
            if((lit<0)!=(next<0))paint(next>=0);
            lit=next;
            if(next>=0){
                SpeechTimeline.Cue cue=timeline.cues.get(next);
                words.setSpan(bg,cue.start,cue.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                words.setSpan(fg,cue.start,cue.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }
}
