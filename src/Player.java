package local.pura;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import java.util.concurrent.*;
import java.io.*;

// FIX: a private local player, separate from the dialer service and recording worker.
public class Player extends Activity {
    // FIX: let the launcher host the same list, selection and playback as the private journal screen.
    boolean isHome(){return false;}
    void homeHeader(LinearLayout root,LinearLayout header,Runnable reload){}
    void homeSelection(boolean active){}
    private static final int PICK=61;
    private PuraColors colors;
    private int CARD=Color.WHITE, INK=0xff191919, SUB=0xff666666, GREEN=0xff0a59f7, LIGHT=0xffe7edfa;
    private static final int WRITE_TREE=101, WRITE=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final int READ=Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    // FIX: a display-only option, never used for recording policy, filenames, sharing or logs.
    private static final int NAMES=102;
    private static final int DIRECTIONS=103;
    private CancellationSignal directions;
    private boolean canReadCalls(){
        return checkSelfPermission(android.Manifest.permission.READ_CALL_LOG)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    private boolean directionsAllowed(){
        return App.CATALOG&&titles.getBoolean("directions",false)&&canReadCalls();
    }
    private void changeDirections(boolean enabled){
        if(enabled&&!canReadCalls()){
            new AlertDialog.Builder(this).setTitle(UiText.t("Направление звонка"))
                .setMessage(UiText.t("Для значков входящих и исходящих Pura сверит номер, время и длительность с журналом вызовов на телефоне. Доступ необязателен. Запись и воспроизведение работают и без него."))
                .setNegativeButton(UiText.t("Отмена"),null)
                .setPositiveButton(UiText.t("Продолжить"),(d,w)->requestPermissions(new String[]{android.Manifest.permission.READ_CALL_LOG},DIRECTIONS)).show();
            return;
        }
        titles.edit().putBoolean("directions",enabled).apply();
        refreshDirections();
    }
    private void clearDirections(){
        if(directions!=null){directions.cancel();directions=null;}
        for(Row r:all)r.direction=0;
    }
    private void refreshDirections(){
        // FIX: no call history on disk. A stopped activity or revoked grant invalidates every row.
        clearDirections();adapter.notifyDataSetChanged();
        if(!foreground||folder==null||all.isEmpty()||!directionsAllowed())return;
        directions=new CancellationSignal();
        for(Row row:all)if(row.durationMs>0)lookupDirection(row);
    }
    private void lookupDirection(Row row){
        CancellationSignal signal=directions;
        if(signal==null||!foreground||row.durationMs<=0)return;
        people.execute(()->{
            if(signal.isCanceled()||!directionsAllowed())return;
            int kind=CallDirections.lookup(getContentResolver(),row.track,row.durationMs,signal);
            if(kind==0||signal.isCanceled())return;
            ui.post(()->{
                if(signal!=directions||!foreground||!directionsAllowed()||isDestroyed())return;
                row.direction=kind;adapter.notifyDataSetChanged();
            });
        });
    }
    private final ExecutorService people=Executors.newSingleThreadExecutor();
    private Map<String,String> labels=Collections.emptyMap();
    private CancellationSignal lookup;
    private boolean namesAllowed(){
        return App.CATALOG&&titles.getBoolean("showContacts",false)&&canReadNames();
    }
    private boolean canReadNames(){
        return checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    private void changeNames(boolean enabled){
        if(enabled&&!canReadNames()){
            requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},NAMES);return;
        }
        titles.edit().putBoolean("showContacts",enabled).apply();
        refreshNames();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==DIRECTIONS){
            boolean granted=results.length==1&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED&&canReadCalls();
            changeDirections(granted);
            if(!granted)App.self.notice(UiText.t("Нет доступа к журналу. Значки направления выключены"));
        }
        if(code==NAMES){
            boolean granted=results.length==1&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED&&canReadNames();
            changeNames(granted);
            if(!granted)App.self.notice(UiText.t("Доступ к контактам не выдан. В списке останутся номера"));
        }
    }
    private void clearNames(){
        if(lookup!=null){lookup.cancel();lookup=null;}
        labels=Collections.emptyMap();
    }
    private String contact(Row r){return labels.getOrDefault(Tracks.caller(r.track.number),"");}
    private void refreshNames(){
        if(!App.CATALOG||!foreground||folder==null||all.isEmpty())return;
        clearNames();
        if(!namesAllowed()){filter();return;}
        CancellationSignal signal=lookup=new CancellationSignal();
        java.util.Set<String> numbers=new java.util.LinkedHashSet<>();
        for(Row r:all)numbers.add(Tracks.caller(r.track.number));
        numbers.remove("");
        people.execute(()->{
            Map<String,String> result=new HashMap<>();
            for(String n:numbers){
                if(signal.isCanceled()||!canReadNames())return;
                String label=ContactNames.lookup(getContentResolver(),n,signal);
                if(!label.isEmpty())result.put(n,label);
            }
            ui.post(()->{
                if(lookup!=signal||!foreground||!namesAllowed()||isDestroyed())return;
                labels=result;filter();
            });
        });
    }
    private final ArrayList<Row> rows=new ArrayList<>();
    private boolean foreground,ready,drag,ended,started;
    private volatile int generation;
    private int duration,position;
    private TextView info,time,total,message;
    private Button pick,forget;
    private boolean playing,playWhenReady;
    private boolean latest;
    // FIX: pass no number, name, URI or media data via intents. Consume once in this process.
    private static final class JournalEntry {
        final long id,until;
        final String file,hash;
        final int offset;
        JournalEntry(String name,String hash,int offset){
            this.id=android.os.SystemClock.elapsedRealtimeNanos();
            this.until=android.os.SystemClock.elapsedRealtime()+8000;
            this.file=name;this.hash=hash;this.offset=offset;
        }
    }
    private static JournalEntry pending;
    private JournalEntry journal;
    // FIX: a dedicated task returns directly to Calls without reopening a previous Pura screen.
    static Intent journalList(Context c){
        return new Intent(c,Player.class).putExtra("journalId",-1L)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }
    static Intent fromJournal(Context c,String name,String hash,int offset){
        if(!App.CATALOG||Tracks.parse(name)==null||hash==null||offset<0)throw new IllegalArgumentException();
        JournalEntry e=new JournalEntry(name,hash,offset);
        pending=e;
        new Handler(Looper.getMainLooper()).postDelayed(()->{if(pending==e)pending=null;},8000);
        return journalList(c).putExtra("journalId",e.id);
    }
    private void takeJournal(){
        JournalEntry e=pending;
        if(e==null||getIntent().getLongExtra("journalId",-1)!=e.id)return;
        pending=null;
        if(android.os.SystemClock.elapsedRealtime()<=e.until)journal=e;
    }
    // FIX: cold start can finish preparing before Android gives the new window focus.
    private JournalEntry waitingForFocus;
    private void continueOnce(){
        JournalEntry e=waitingForFocus;
        if(e==null||!hasWindowFocus())return;
        waitingForFocus=null;
        if(ready&&JournalPolicy.resume(position,duration,allowContinuation(e),audio.isMusicActive()))toggle();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)continueOnce();
        if(focused && quoteHash!=null)playQuote();
    }
    @Override public void onUserInteraction(){
        waitingForFocus=null;journal=null;quoteHash=null;
        super.onUserInteraction();
    }
    private boolean allowContinuation(JournalEntry e){
        return foreground&&!isFinishing()&&android.os.SystemClock.elapsedRealtime()<=e.until&&hasWindowFocus()
            &&getSystemService(PowerManager.class).isInteractive()
            &&!getSystemService(KeyguardManager.class).isKeyguardLocked()&&!inCall();
    }
    private String callerFilter="";
    private TextView resetCaller;
    private SeekBar bar;
    private LinearLayout panel;
    private ListView list;
    private BaseAdapter adapter;
    private Uri folder,current;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private MediaPlayer media;
    private final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private static final class Row {
        final Tracks track;
        final Uri uri;
        String length="…",line="";
        long durationMs;
        int direction;
        boolean group;
        final String original,file,key,hash;
        Row(Uri tree,String original,String file,String hash){
            this.original=original;this.file=file;this.hash=hash;track=Tracks.parse(original);
            uri=CatalogStore.uri(tree,file);
            // FIX: titles saved by older versions were keyed by the original tree URI.
            key=CatalogStore.uri(tree,original).toString();
        }
    }
    private FrameLayout stage;
    private LinearLayout library;
    private RecordingView detail;
    private Row detailed;
    private boolean restoreDetail;
    private boolean restoreText;
    private static final int TRANSCRIPT=216;
    private String quoteHash;
    private int quotePosition;
    private long quoteUntil;
    // FIX: replay a tapped quote once, only while the matching detail is visible.
    private void playQuote(){
        if(quoteHash==null || !ready || !foreground || !hasWindowFocus() || detail==null)return;
        boolean match=quoteHash.equals(detailed.hash) && current!=null && current.equals(detailed.uri);
        quoteHash=null;
        if(!match || quotePosition<0 || quotePosition>=duration || SystemClock.elapsedRealtime()>quoteUntil)return;
        detail.showText(true);
        jump(quotePosition);
        if(ready && !playing && getSystemService(PowerManager.class).isInteractive()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked() && !audio.isMusicActive())toggle();
    }
    private float speed=1f;
    private String who(Row r){
        String person=contact(r);
        return r.group?UiText.t("Конференция"):person.isEmpty()?r.track.number:person;
    }
    String detailTitle(){
        Row r=detailed;
        String t=titles.getString(r.key,"");
        return t.isEmpty()?who(r):t;
    }
    // FIX: show a second surface for the selected URI without reopening a paused or playing track.
    private void openDetail(Row r){
        if(!App.CATALOG||detail!=null||!rows.contains(r))return;
        if(!r.uri.equals(current)||media==null)select(r,0);
        if(media==null)return;
        search.clearFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        detailed=r;
        detail=new RecordingView(this,colors,r.uri,r.hash,titles);
        stage.addView(detail,-1,-1);library.setVisibility(View.GONE);
        detail.requestApplyInsets();
        if(ready)detail.ready(duration);
        detail.sync(position);detail.playing(playing);
        detail.setRate(speed);
        if(restoreText){restoreText=false;detail.showText(true);}
        playQuote();
    }
    private void hideDetail(){
        if(detail==null)return;
        detail.dispose();stage.removeView(detail);detail=null;detailed=null;
        library.setVisibility(View.VISIBLE);adapter.notifyDataSetChanged();
    }
    boolean setSpeed(float rate){
        if(!ready)return false;
        try{
            if(media.isPlaying())media.setPlaybackParams(media.getPlaybackParams().setSpeed(rate));
            speed=rate;return true;
        }catch(RuntimeException problem){App.self.notice(UiText.t("Скорость недоступна"));return false;}
    }
    void detailAction(String name){
        if(detail==null||inCall()||!all.contains(detailed))return;
        pause();
        Row row=detailed;
        if(name.equals(UiText.t("Удалить"))){askDelete(Collections.singletonList(row));return;}
        if(name.equals(UiText.t("Сведения"))){details(Collections.singletonList(row));return;}
        if(name.equals(UiText.t("Отправить"))){confirmShare(Collections.singletonList(row));return;}
        if(name.equals(UiText.t("Переименовать")))rename(row);
    }
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private void style(View v,int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));v.setBackground(g);
    }
    private TextView label(LinearLayout l,String text,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0,dp(3),0,dp(3));l.addView(v);return v;
    }
    private void expand(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
    private Button action(LinearLayout l,String text,boolean primary,View.OnClickListener tap){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(15);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setPadding(dp(6),dp(6),dp(6),dp(6));
        b.setTextColor(primary?(colors==null?Color.WHITE:colors.onAction):GREEN);
        style(b,primary?(colors==null?GREEN:colors.action):LIGHT,App.CATALOG?25:13);
        if(App.CATALOG)b.setStateListAnimator(null);
        b.setOnClickListener(tap);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
        p.setMargins(dp(2),dp(3),dp(2),dp(3));l.addView(b,p);return b;
    }
    private final BroadcastReceiver unplug=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){pause();}
    };
    private void roundAction(Button button,String iconName){
        button.setText("");button.setTextColor(INK);button.setStateListAnimator(null);
        button.setPadding(dp(12),0,dp(12),0);
        button.setCompoundDrawablesWithIntrinsicBounds(icon(iconName),null,null,null);
        style(button,CARD,24);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(App.CATALOG){
            colors=new PuraColors(this);INK=colors.ink;SUB=colors.sub;GREEN=colors.accent;LIGHT=colors.soft;CARD=colors.card;
        }
        audio=getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        LinearLayout root=box(false);root.setGravity(Gravity.TOP);root.setBackgroundColor(colors==null?0xfff1f3f5:colors.paper);
        root.setOnApplyWindowInsetsListener((v,in)->{Insets s=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(s.left+dp(15),s.top+dp(6),s.right+dp(15),s.bottom+dp(6));return in;});
        stage=new FrameLayout(this);library=root;stage.addView(root,-1,-1);setContentView(stage);
        restoreDetail=App.CATALOG&&b!=null&&b.getBoolean("detail");
        restoreText=restoreDetail&&b.getBoolean("reading");
        // FIX: request dark icons against the light status bar, including edge-to-edge EMUI.
        int darkIcons=android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            |android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if(colors==null)getWindow().getInsetsController().setSystemBarsAppearance(darkIcons,darkIcons);
        LinearLayout header=box(true);root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        exit=action(header,"‹",false,v->onBackPressed());exit.setTextSize(25);exit.setContentDescription(UiText.t("Назад"));
        exit.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        heading=label(header,App.CATALOG?UiText.t("Записи разговоров"):UiText.t("Мои записи"),20,INK,true);expand(heading);
        heading.setPadding(dp(12),dp(6),dp(6),dp(6));
        if(App.CATALOG&&getResources().getConfiguration().screenWidthDp<350)heading.setTextSize(18);
        refresh=action(header,"↻",false,v->{if(folder!=null)load();else choose();});
        refresh.setTextSize(22);refresh.setContentDescription(UiText.t("Обновить список"));
        refresh.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
        if(isHome())homeHeader(root,header,()->{if(marked.isEmpty())refresh.performClick();});
        if(App.CATALOG){
            roundAction(exit,"previous");roundAction(refresh,"again");
            callerFilter=Tracks.caller(b==null?getIntent().getStringExtra("caller"):b.getString("caller"));
            if(!callerFilter.isEmpty()){
                LinearLayout filterBar=box(true);root.addView(filterBar,-1,-2);
                expand(label(filterBar,callerFilter,16,INK,true));
                resetCaller=label(filterBar,UiText.t("Показать все"),15,GREEN,false);
                resetCaller.setMinHeight(dp(48));resetCaller.setGravity(Gravity.CENTER_VERTICAL);
                resetCaller.setOnClickListener(v->{
                    if(!marked.isEmpty())return;
                    callerFilter="";filterBar.setVisibility(View.GONE);closeTrack();filter();
                });
            }
        }
        titles=getSharedPreferences("titles",0);
        search=new EditText(this);search.setSingleLine(true);search.setHint(isHome()?UiText.t("Поиск по записям"):UiText.t("Поиск"));search.setContentDescription(UiText.t("Поиск по имени, номеру, дате или названию"));
        search.setCompoundDrawablesWithIntrinsicBounds(icon("search"),null,null,null);search.setCompoundDrawablePadding(dp(9));
        search.setTextSize(15);search.setTextColor(INK);search.setHintTextColor(SUB);search.setPadding(dp(16),0,dp(16),0);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        style(search,CARD,23);
        LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(-1,dp(46));searchParams.topMargin=dp(12);
        root.addView(search,searchParams);root.setFocusableInTouchMode(true);root.requestFocus();
        if(b!=null)search.setText(b.getString("query",""));
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                if(folder==null)return;
                closeTrack();filter();
            }
        });
        message=label(root,"",14,SUB,false);
        // FIX: leave room for the folder button on small screens and for the list above the keyboard.
        if(isHome()){
            message.setMaxLines(4);
            message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        panel=box(false);style(panel,CARD,18);panel.setPadding(dp(13),dp(10),dp(13),dp(10));
        info=label(panel,"",14,GREEN,false);
        bar=new SeekBar(this);bar.setContentDescription(UiText.t("Позиция воспроизведения"));
        // FIX: stock seek bar backgrounds have low alpha even when a tint is applied.
        if(colors!=null){
            GradientDrawable track=new GradientDrawable();track.setColor(colors.track);track.setCornerRadius(dp(2));
            GradientDrawable progress=new GradientDrawable();progress.setColor(colors.accent);progress.setCornerRadius(dp(2));
            android.graphics.drawable.LayerDrawable slider=new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{track,new android.graphics.drawable.ClipDrawable(
                    progress,Gravity.START,android.graphics.drawable.ClipDrawable.HORIZONTAL)});
            slider.setId(0,android.R.id.background);slider.setId(1,android.R.id.progress);
            for(int i=0;i<2;i++){
                slider.setLayerHeight(i,dp(3));
                slider.setLayerGravity(i,Gravity.FILL_HORIZONTAL|Gravity.CENTER_VERTICAL);
            }
            bar.setProgressDrawable(slider);
        }
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
        panel.addView(bar,new LinearLayout.LayoutParams(-1,dp(48)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){drag=true;}
            public void onStopTrackingTouch(SeekBar s){drag=false;jump(s.getProgress());}
            public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user){time.setText(Logic.clock(p/1000));if(!drag)jump(p);}
            }
        });
        LinearLayout clocks=box(true);panel.addView(clocks,new LinearLayout.LayoutParams(-1,-2));
        time=label(clocks,"00:00",14,SUB,false);expand(time);total=label(clocks,"00:00",14,SUB,false);
        panel.setVisibility(View.GONE);
        list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));list.setDividerHeight(dp(8));
        list.setPadding(0,dp(5),0,dp(5));list.setClipToPadding(false);
        list.setItemsCanFocus(true);
        adapter=new BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int i){return rows.get(i);}
            public long getItemId(int i){return i;}
            // FIX: keep a separate recycling pool for the single expanded row.
            public int getViewTypeCount(){return 2;}
            public int getItemViewType(int i){return rows.get(i).uri.equals(current)?1:0;}
            public View getView(int i,View convert,ViewGroup parent){
                Row r=rows.get(i);
                boolean selected=r.uri.equals(current);
                LinearLayout container=(LinearLayout)convert;
                if(container==null){
                    container=box(false);
                    TextView day=label(container,"",14,SUB,false);day.setAccessibilityHeading(true);
                    day.setPadding(dp(14),dp(8),dp(4),dp(8));
                    LinearLayout card=box(false);style(card,CARD,18);
                    container.addView(card,-1,-2);
                    LinearLayout summary=box(true);
                    summary.setPadding(dp(15),dp(13),dp(15),dp(13));
                    card.addView(summary,new LinearLayout.LayoutParams(-1,-2));
                    LinearLayout col=box(false);summary.addView(col);expand(col);
                    TextView phone=label(col,"",18,INK,true);phone.setTextDirection(View.TEXT_DIRECTION_LTR);
                    label(col,"",14,SUB,false);label(col,"",15,GREEN,true);
                    label(summary,"",14,SUB,false);
                    ImageButton button=new ImageButton(Player.this);
                    button.setScaleType(ImageView.ScaleType.CENTER);
                    LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(dp(48),dp(48));
                    slot.setMarginStart(dp(10));summary.addView(button,slot);
                }
                // FIX: compute headings after each filter and reset recycled views.
                TextView day=(TextView)container.getChildAt(0);
                boolean first=App.CATALOG&&(i==0||!r.track.sameDay(rows.get(i-1).track));
                day.setVisibility(first?View.VISIBLE:View.GONE);
                if(first)day.setText(r.track.dayTitle(java.time.LocalDate.now()));
                LinearLayout card=(LinearLayout)container.getChildAt(1);
                LinearLayout summary=(LinearLayout)card.getChildAt(0);
                LinearLayout col=(LinearLayout)summary.getChildAt(0);
                TextView phone=(TextView)col.getChildAt(0);
                String person=contact(r);
                phone.setTypeface(isHome()?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.DEFAULT);phone.setText(who(r));phone.setTextColor(selected?GREEN:INK);
                android.graphics.drawable.Drawable group=r.group?icon("group"):null;
                if(group!=null)group.setTint(selected?GREEN:INK);
                phone.setCompoundDrawablePadding(dp(7));
                phone.setCompoundDrawablesRelativeWithIntrinsicBounds(group,null,null,null);
                phone.setTextDirection(person.isEmpty()?View.TEXT_DIRECTION_LTR:View.TEXT_DIRECTION_FIRST_STRONG);
                TextView stamp=(TextView)col.getChildAt(1);
                String caption=App.CATALOG?r.track.clock()+(r.line.isEmpty()?"":"   ·   "+r.line):r.track.caption;
                stamp.setText(caption);
                android.graphics.drawable.Drawable badge=null;
                String description=caption;
                if(r.direction==1||r.direction==2){
                    boolean incoming=r.direction==1;
                    badge=icon(incoming?"incoming":"outgoing");
                    badge.setTint(SUB);
                    description=(incoming?UiText.t("Входящий"):UiText.t("Исходящий"))+", "+caption;
                }
                stamp.setContentDescription(description);
                stamp.setCompoundDrawablePadding(dp(6));
                stamp.setCompoundDrawablesRelativeWithIntrinsicBounds(badge,null,null,null);
                TextView alias=(TextView)col.getChildAt(2);
                String name=titles.getString(r.key,"");alias.setText(name);
                alias.setVisibility(name.isEmpty()?View.GONE:View.VISIBLE);
                ((TextView)summary.getChildAt(1)).setText(selected&&!isHome()?"":r.length);
                ImageButton control=(ImageButton)summary.getChildAt(2);
                control.setTag(r.uri);
                paintControl(control,selected&&(playing||playWhenReady));
                control.setOnClickListener(v->{
                    if(!r.uri.equals(current)||media==null)select(r,0,true);
                    else if(ready)toggle();
                    else{playWhenReady=!playWhenReady;paintControl(control,playWhenReady);}
                });
                if(!marked.isEmpty()){
                    boolean checked=marked.contains(r);
                    control.clearColorFilter();control.setImageDrawable(icon(checked?"marked":"empty"));
                    control.setBackground(null);
                    control.setContentDescription(checked?UiText.t("Снять выделение"):UiText.t("Выбрать"));
                    control.setOnClickListener(v->mark(r));
                }
                summary.setOnLongClickListener(v->{mark(r);return true;});
                summary.setFocusable(true);
                summary.setStateDescription(selected?UiText.t("Развёрнуто"):UiText.t("Свёрнуто"));
                summary.setOnClickListener(v->{
                    if(!marked.isEmpty()){mark(r);return;}
                    if(App.CATALOG){openDetail(r);return;}
                    if(r.uri.equals(current))closeTrack();
                    else select(r,0);
                });
                if(selected&&panel.getParent()!=card){
                    if(panel.getParent()!=null)((ViewGroup)panel.getParent()).removeView(panel);
                    card.addView(panel,new LinearLayout.LayoutParams(-1,-2));
                }
                return container;
            }
        };
        list.setAdapter(adapter);
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        tools=box(true);tools.setBackground(null);
        LinearLayout.LayoutParams dock=new LinearLayout.LayoutParams(-1,-2);
        root.addView(tools,dock);
        tool(UiText.t("Отправить"),"share",v->confirmShare());
        rename=tool(UiText.t("Переименовать"),"rename",v->rename());
        tool(UiText.t("Удалить"),"delete",v->askDelete());
        allButton=tool(UiText.t("Выбрать все"),"all",v->{
            boolean complete=marked.size()==rows.size();marked.clear();if(!complete)marked.addAll(rows);selection();
        });
        tool(UiText.t("Сведения"),"details",v->details());
        tools.setVisibility(View.GONE);
        bottom=box(true);root.addView(bottom,new LinearLayout.LayoutParams(-1,-2));
        pick=action(bottom,UiText.t("Выбрать CallRecord"),true,v->choose());
        // FIX: the current app has one permission entry under Settings. Keep the legacy player usable.
        if(!App.CATALOG)forget=action(bottom,UiText.t("Доступ"),false,v->access());
        // FIX: settings opens the same permission chooser without changing grants or playing sound.
        if(b==null&&App.CATALOG&&getIntent().getBooleanExtra("manageAccess",false))
            root.post(()->{if(!isFinishing()&&!isDestroyed()){if(folder==null)choose();else access();}});
        if(App.CATALOG&&b==null)takeJournal();
        if(getIntent().hasExtra("journalId")&&Build.VERSION.SDK_INT>=34){
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN,0,0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE,0,0);
        }
        latest=b==null?getIntent().getBooleanExtra("latest",false):b.getBoolean("latest");
        if(b!=null){current=b.getParcelable("track",Uri.class);position=b.getInt("offset");}
    }
    // FIX: no separate destination or write grant.
    private void access(){
        pause();
        if(App.CATALOG){
            boolean write=writable();
            String[] options={write?UiText.t("Оставить только чтение"):UiText.t("Разрешить удаление"),UiText.t("Отключить доступ"),UiText.t("Сбросить каталог"),
                namesAllowed()?UiText.t("Скрыть имена из контактов"):UiText.t("Показать имена из контактов"),
                directionsAllowed()?UiText.t("Скрыть направление звонков"):UiText.t("Показать направление звонков")};
            new AlertDialog.Builder(this).setTitle(write?UiText.t("CallRecord · чтение и удаление"):UiText.t("CallRecord · только чтение"))
                .setItems(options,(dialog,i)->{
                    if(i==0){
                        if(write){
                            try{getContentResolver().releasePersistableUriPermission(folder,WRITE);}
                            catch(RuntimeException e){App.self.notice(UiText.t("Не удалось изменить доступ"));}
                            load();
                        }else requestWrite(null);
                    }else if(i==1)disconnect();
                    else if(i==2)resetCatalog();
                    else if(i==3)changeNames(!namesAllowed());
                    else changeDirections(!directionsAllowed());
                }).setNegativeButton(UiText.t("Отмена"),null).show();
            return;
        }
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(UiText.t("Доступ к CallRecord"))
            .setMessage(UiText.t("Pura перестанет показывать записи до повторного выбора папки. Все файлы останутся на месте."))
            .setNegativeButton(UiText.t("Отмена"),null)
            .setPositiveButton(UiText.t("Отключить"),(d,w)->disconnect());
        dialog.show();
    }
    private void resetCatalog(){
        new AlertDialog.Builder(this).setTitle(UiText.t("Сбросить каталог Pura?"))
            .setMessage(UiText.t("Локальные названия и связи будут удалены. Аудиофайлы останутся. Для повторного поиска потребуется выбрать папку. Файлы с изменёнными именами могут не распознаться."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Сбросить"),(d,w)->{
                generation++;
                disconnect();
                io.execute(()->CatalogStore.clear(getApplicationContext()));
            }).show();
    }
    // FIX: CallRecord retains its original read-only grant.
    static boolean valid(Uri u){
        try{return u!=null&&"content".equals(u.getScheme())&&DocumentsContract.isTreeUri(u)
            &&Tracks.validFolder(u.getAuthority(),DocumentsContract.getTreeDocumentId(u))
            &&u.equals(DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,Tracks.DIR));}
        catch(RuntimeException e){return false;}
    }
    private Uri saved(){
        for(UriPermission p:getContentResolver().getPersistedUriPermissions())
            if(p.isReadPermission()&&valid(p.getUri()))return p.getUri();
        return null;
    }
    private boolean writable(){return canDelete(this);}
    static boolean canDelete(Context context){
        for(UriPermission p:context.getContentResolver().getPersistedUriPermissions())
            if(valid(p.getUri()) && DeleteRequest.folderGrant(p.getUri().getAuthority(),
                DocumentsContract.getTreeDocumentId(p.getUri()),p.isReadPermission(),p.isWritePermission()))return true;
        return false;
    }
    // FIX: Home can resume the setup step without changing the legacy player's access dialog.
    boolean resumeSetupFolder(){return false;}
    void showFolderStep(boolean waiting){
        if(folder!=null||pick==null)return;
        pick.setVisibility(waiting?View.GONE:View.VISIBLE);
        if(waiting)message.setText(UiText.t("Служба создаст папку при запуске. Затем нажми «Выбрать CallRecord»."));
        else showFolderHint();
    }
    private void choose(){
        if(folder==null&&resumeSetupFolder())return;
        if(App.CATALOG)requestWrite(null);
        else pickFolder(false);
    }
    private void requestWrite(Map<String,Row> selection){
        pause();
        AlertDialog.Builder prompt=new AlertDialog.Builder(this).setTitle(UiText.t("Доступ к папке CallRecord"))
            .setMessage(UiText.t("Выбери папку Sounds → CallRecord один раз. Android предоставит доступ к изменению файлов в этой папке. Pura удаляет только выбранные записи после твоего подтверждения."))
            .setNegativeButton(UiText.t("Отмена"),null)
            .setPositiveButton(UiText.t("Выбрать папку"),(d,w)->{pendingDelete=selection;pickFolder(true);});
        if(folder==null)prompt.setNeutralButton(UiText.t("Только чтение"),(d,w)->pickFolder(false));
        prompt.show();
    }
    void pickFolder(boolean write){
        pause();
        try{startActivityForResult(folderIntent(write),write?WRITE_TREE:PICK);}catch(RuntimeException e){pendingDelete=null;message.setText(UiText.t("Не удалось открыть выбор папки."));}
    }
    // FIX: same narrow folder and grant validation for the player and first-run wizard.
    static Intent folderIntent(boolean write){
        return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(Tracks.AUTH,Tracks.DIR))
            .addFlags(READ|(write?WRITE:0)|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    }
    static boolean retainFolder(Context context,Intent i,boolean write){
        Uri u=i.getData();
        if(!valid(u)){App.self.notice(UiText.t("Нужна именно внутренняя память → Sounds → CallRecord"));return false;}
        try{
            int flags=i.getFlags() & (write ? READ|WRITE : READ);
            if((flags&READ)==0)throw new SecurityException();
            context.getContentResolver().takePersistableUriPermission(u,flags);
            return true;
        }catch(RuntimeException e){App.self.notice(UiText.t("Не удалось запомнить доступ. Файлы не удалены."));return false;}
    }
    @Override protected void onActivityResult(int request,int result,Intent i){
        super.onActivityResult(request,result,i);
        if(request==TRANSCRIPT){
            if(result==RESULT_OK && i!=null && current!=null && current.equals(i.getData())){
                quoteHash=i.getStringExtra("audioHash");quotePosition=i.getIntExtra("offset",-1);
                quoteUntil=SystemClock.elapsedRealtime()+8000;
                ui.post(this::playQuote);
            }
            if(detail!=null && detail.reading()){detail.showText(false);detail.showText(true);}
            return;
        }
        if(request==REMOVE){confirmDelete(result,i);return;}
        boolean wantWrite=App.CATALOG && request==WRITE_TREE;
        if(!wantWrite && request!=PICK)return;
        Map<String,Row> selected=pendingDelete;pendingDelete=null;
        if(result!=RESULT_OK||i==null)return;
        if(!retainFolder(this,i,wantWrite))return;
        if(wantWrite && !writable()){App.self.notice(UiText.t("Доступ только для чтения. Файлы не удалены."));return;}
        if(wantWrite && selected!=null)confirmCatalogDelete(selected);
    }
    private void disconnect(){
        pause();
        try{if(folder!=null)getContentResolver().releasePersistableUriPermission(folder,writable()?READ|WRITE:READ);}
        catch(RuntimeException e){App.self.notice(UiText.t("Проверь доступ к папке в настройках"));}
        closeTrack();load();
    }
    // FIX: check only the requested, indexed original before scanning other recordings.
    private Row firstJournalRow(Uri tree,JournalEntry first){
        if(first==null||!CatalogStore.indexedOriginal(this,first.file,first.hash))return null;
        Uri uri=CatalogStore.uri(tree,first.file);
        try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r")){
            if(fd==null||fd.getStatSize()<=0)return null;
            String hash=CatalogStore.fingerprint(this,uri,fd.getStatSize());
            if(!JournalPolicy.match(first.file,first.file,first.file,first.hash,hash))return null;
            Row row=new Row(tree,first.file,first.file,hash);
            row.line=CatalogStore.line(this,row.original,hash);
            row.group=CatalogStore.conference(this,row.original,hash);
            return row;
        }catch(IOException|RuntimeException unavailable){return null;}
    }
    private void showFolderHint(){
        message.setText(UiText.t("Выбери папку Sounds → CallRecord во внутренней памяти. Pura запомнит выбранный доступ. Файлы останутся на месте.")+(App.CATALOG?UiText.t(" Номер, время, слот SIM и контрольная сумма хранятся в каталоге Pura. Папка создаётся при запуске службы."):""));
    }
    private void load(){
        clearNames();clearDirections();
        final int g=++generation;
        catalogHint="";message.setVisibility(View.VISIBLE);
        release();
        folder=saved();
        pick.setVisibility(folder==null?View.VISIBLE:View.GONE);
        if(forget!=null)forget.setVisibility(folder!=null?View.VISIBLE:View.GONE);
        panel.setVisibility(View.GONE);
        all.clear();rows.clear();marked.clear();selection();
        search.setVisibility(folder==null?View.GONE:View.VISIBLE);
        if(folder==null){
            current=null;position=0;journal=null;
            showFolderHint();return;
        }
        message.setText(UiText.t("Читаю список…"));
        final Uri tree=folder;
        final JournalEntry first=journal;
        io.execute(()->{
            Row early=firstJournalRow(tree,first);
            if(early!=null)ui.post(()->{
                if(g!=generation||journal!=first||!foreground||!marked.isEmpty())return;
                journal=null;
                all.add(early);filter();
                if(!rows.contains(early))return;
                message.setText(UiText.t("Загружаю остальные записи…"));
                select(early,first.offset,false,first);
            });
            ArrayList<Row> found=new ArrayList<>();
            Map<String,String> files=new HashMap<>();
            int unreadable=0;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,Tracks.DIR);
            String[] cols={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_SIZE};
            try(Cursor c=getContentResolver().query(children,cols,null,null,null)){
                if(c==null)throw new IOException();
                while(g==generation&&c.moveToNext()){
                    String name=c.getString(1);Tracks t=Tracks.parse(name);
                    if(!Catalog.safe(name)||!(Tracks.DIR+"/"+name).equals(c.getString(0))||(!c.isNull(2)&&c.getLong(2)<=0))continue;
                    if(!App.CATALOG){
                        if(t!=null)found.add(new Row(tree,name,name,null));
                        continue;
                    }
                    try{
                        Uri uri=CatalogStore.uri(tree,name);
                        files.put(name,CatalogStore.fingerprint(this,uri,c.getLong(2)));
                    }catch(IOException|RuntimeException e){unreadable++;}
                    int n=files.size()+unreadable;
                    if(early==null&&n%20==0)ui.post(()->{if(g==generation)message.setText(UiText.t("Проверяю файлы · ")+n);});
                }
            }catch(Exception e){ui.post(()->{if(g==generation){if(early!=null){closeTrack();all.clear();rows.clear();marked.clear();selection();}message.setText(UiText.t("Папка недоступна. Выбери её ещё раз."));pick.setVisibility(View.VISIBLE);bottom.setVisibility(View.VISIBLE);}});return;}
            if(g!=generation)return;
            String hint="";
            if(App.CATALOG){
                Catalog.Match match=CatalogStore.reconcile(this,files);
                for(Map.Entry<String,String> entry:match.byFile.entrySet()){
                    String file=entry.getKey(),original=entry.getValue(),hash=files.get(file);
                    if(early!=null&&JournalPolicy.match(early.file,original,file,early.hash,hash)){
                        found.add(early);
                    }else{
                        Row row=new Row(tree,original,file,hash);
                        row.line=CatalogStore.line(this,original,hash);
                        row.group=CatalogStore.conference(this,original,hash);
                        found.add(row);
                    }
                }
                if(match.restored>0)hint+=UiText.t("   ·   Связано по содержимому ")+match.restored;
                if(match.missing>0)hint+=UiText.t("   ·   Не найдено ")+match.missing;
                if(match.conflicts>0)hint+=UiText.t("   ·   Неоднозначных ")+match.conflicts;
                if(unreadable>0)hint+=UiText.t("   ·   Не прочитано ")+unreadable;
            }
            final String summary=hint;
            Collections.sort(found,(a,b)->a.track.compareTo(b.track));
            ui.post(()->{
                if(g!=generation)return;
                // FIX: keep the playing row and its controls when the full list arrives.
                if(early!=null&&!found.contains(early)){
                    if(early.uri.equals(current))closeTrack();
                    if(marked.remove(early))selection();
                }
                catalogHint=summary;all.clear();all.addAll(found);filter();refreshNames();refreshDirections();
                if(!marked.isEmpty())selection();
                if(journal!=null){
                    JournalEntry target=journal;
                    journal=null;
                    for(Row r:rows)if(JournalPolicy.match(target.file,r.original,r.file,target.hash,r.hash)){
                        if(foreground&&marked.isEmpty()){
                            select(r,target.offset,false,target);
                        }
                        return;
                    }
                    App.self.notice(UiText.t("Запись изменилась или недоступна"));
                    return;
                }
                if(latest&&!rows.isEmpty()){latest=false;select(rows.get(0),0);return;}
                if(current!=null){
                    for(Row r:rows)if(r.uri.equals(current)){
                        if(media==null)select(r,position);
                        if(restoreDetail){restoreDetail=false;openDetail(r);}
                        else if(r==early)list.setSelectionFromTop(rows.indexOf(r),0);
                        return;
                    }
                    closeTrack();
                }
            });
            long[] intervals=null;
            for(Row r:found){
                if(g!=generation)return;
                String length="—";
                long measured=0;
                try(MediaMetadataRetriever mr=new MediaMetadataRetriever()){
                    mr.setDataSource(this,r.uri);
                    String ms=mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if(ms!=null){measured=Long.parseLong(ms);length=Logic.clock(measured/1000);}
                }catch(Exception ignored){}
                String text=length;
                long durationMs=measured;
                boolean group=r.group;
                if(App.CATALOG&&!group&&r.original.startsWith("unknown_")&&durationMs>0){
                    if(intervals==null)intervals=Conference.recent();
                    if(g==generation)group=CatalogStore.markConference(this,r.original,r.hash,durationMs,intervals);
                }
                boolean isGroup=group;
                ui.post(()->{if(g==generation){
                    r.length=text;r.durationMs=durationMs;lookupDirection(r);
                    if(r.group!=isGroup){r.group=isGroup;filter();}else adapter.notifyDataSetChanged();
                }});
            }
        });
    }
    private boolean inCall(){
        App a=App.self;
        return a.busy||a.attached||a.call()||audio.getMode()!=AudioManager.MODE_NORMAL;
    }
    // FIX: bind play and pause to the row URI, even when the list recycles views.
    private void paintControl(ImageButton control,boolean active){
        control.clearColorFilter();control.setImageDrawable(icon(active?"pause":"play"));
        control.setBackground(null);
        control.setContentDescription(active?UiText.t("Пауза"):UiText.t("Слушать"));
    }
    private void playing(boolean on){
        playing=on;
        if(detail!=null)detail.playing(on);
        if(current==null)return;
        ImageButton button=list.findViewWithTag(current);
        if(button!=null)paintControl(button,on);
    }
    private void enabled(boolean on){
        bar.setEnabled(on);
    }
    private void select(Row r,int offset){select(r,offset,false);}
    private void select(Row r,int offset,boolean fromControl){select(r,offset,fromControl,null);}
    private void select(Row r,int offset,boolean fromControl,JournalEntry target){
        release();current=r.uri;position=offset;playWhenReady=fromControl;speed=1f;
        info.setVisibility(View.VISIBLE);
        info.setText(UiText.t("Открываю…"));panel.setVisibility(View.VISIBLE);
        int index=rows.indexOf(r);
        View anchor=list.getChildAt(index-list.getFirstVisiblePosition());
        int top=anchor==null?0:Math.max(0,anchor.getTop()-list.getPaddingTop());
        adapter.notifyDataSetChanged();
        list.setSelectionFromTop(index,Math.min(top,Math.max(0,list.getHeight()-dp(300))));
        enabled(false);bar.setProgress(0);time.setText("00:00");total.setText("—");
        try{
            MediaPlayer mp=new MediaPlayer();media=mp;started=false;
            mp.setAudioAttributes(attributes);
            mp.setOnErrorListener((p,what,extra)->{if(p==media)failure();return true;});
            mp.setOnPreparedListener(p->{
                if(p!=media||!foreground)return;
                try{
                    duration=p.getDuration();
                    if(duration<=0){failure();return;}
                    ready=true;enabled(true);bar.setMax(duration);
                    if(detail!=null)detail.ready(duration);
                    info.setVisibility(View.GONE);
                    total.setText(Logic.clock(duration/1000));
                    if(offset>0&&offset<duration)jump(offset);else display(0);
                    if(quoteHash!=null)playQuote();
                    else if(target!=null){
                        // FIX: never automatically overlap Huawei, replay a completed track or resume in background.
                        playing(false);
                        if(offset<duration){
                            waitingForFocus=target;continueOnce();
                        }
                    }else if(playWhenReady){playWhenReady=false;playing(false);toggle();}
                }catch(RuntimeException e){failure();}
            });
            mp.setOnCompletionListener(p->{
                if(p!=media)return;
                ui.removeCallbacks(tick);dropFocus();ended=true;
                playing(false);display(duration);
            });
            mp.setDataSource(this,r.uri);mp.prepareAsync();
        }catch(Exception e){failure();}
    }
    private void display(int pos){
        if(detail!=null)detail.sync(pos);
        position=pos;if(!drag){time.setText(Logic.clock(pos/1000));bar.setProgress(pos);}
    }
    private void failure(){
        hideDetail();release();enabled(false);info.setVisibility(View.VISIBLE);info.setText(UiText.t("Файл недоступен. Обнови список."));
    }
    void jump(int pos){
        if(!ready)return;
        try{
            ended=false;
            int dest=Tracks.seek(pos,0,duration);
            // FIX: EMUI can keep the first pre-start seek while the UI shows the last.
            if(Tracks.sendSeek(started,false,dest))media.seekTo(dest,MediaPlayer.SEEK_CLOSEST);
            display(dest);
            if(!media.isPlaying())playing(false);
        }catch(RuntimeException e){failure();}
    }
    private void dropFocus(){
        if(focus!=null){AudioFocusRequest old=focus;focus=null;audio.abandonAudioFocusRequest(old);}
    }
    // FIX: pass the selected content URI only to our private screen, never a path or a raw number.
    boolean hasTranscript(){
        return getPackageManager().resolveActivity(transcriptIntent(),0)!=null;
    }
    private Intent transcriptIntent(){
        return new Intent().setClassName(this,"local.pura.TranscriptActivity");
    }
    // FIX: the inline reader and the private activity use the same selected recording.
    String speakerName(){
        Row r=detailed;
        return r!=null && !r.group && namesAllowed()?contact(r):"";
    }
    boolean conference(){return detailed!=null && detailed.group;}
    String detailDate(){return detailed==null?"":detailed.track.caption;}
    long callTime(){return detailed==null?-1:detailed.track.startMillis();}
    void transcript(boolean summary){
        Row r=detailed;
        if(r==null || !hasTranscript())return;
        pause();
        startActivityForResult(transcriptIntent().setData(r.uri).putExtra("audioHash",r.hash)
            .putExtra("group",r.group).putExtra("date",detailDate()).putExtra("callTime",callTime())
            .putExtra("contact",speakerName()).putExtra("summary",summary),TRANSCRIPT);
    }
    void pauseDetail(){pause();}
    private void pause(){
        waitingForFocus=null;playWhenReady=false;
        ui.removeCallbacks(tick);
        try{
            if(ready&&media.isPlaying()){media.pause();display(media.getCurrentPosition());}
            playing(false);
        }catch(RuntimeException e){failure();}
        dropFocus();
    }
    private void release(){
        waitingForFocus=null;ui.removeCallbacks(tick);dropFocus();
        ready=false;drag=false;ended=false;
        if(media!=null){MediaPlayer old=media;media=null;old.release();}
        playWhenReady=false;playing(false);
    }
    private void closeTrack(){
        quoteHash=null;restoreText=false;restoreDetail=false;hideDetail();release();current=null;position=0;panel.setVisibility(View.GONE);adapter.notifyDataSetChanged();
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!ready)return;
            try{
                if(!foreground||inCall()){pause();return;}
                if(media.isPlaying()){
                    int at=media.getCurrentPosition();
                    if(detail!=null&&detail.editing&&at>=detail.right){pause();jump(detail.left);return;}
                    int next=detail==null?at:detail.next(at);
                    if(next!=at)jump(next);else display(at);
                    ui.postDelayed(this,detail!=null?60:200);
                }
            }catch(RuntimeException e){failure();}
        }
    };
    void toggle(){
        if(!ready||!foreground)return;
        try{
            if(media.isPlaying()){pause();return;}
            if(inCall()){App.self.notice(UiText.t("Сначала заверши звонок"));return;}
            if(ended||position>=duration)jump(0);
            if(!ready)return;
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(change->{if(change<0)pause();},ui).build();
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                dropFocus();App.self.notice(UiText.t("Звук сейчас занят"));return;
            }
            if(Tracks.sendSeek(started,true,position))media.seekTo(position,MediaPlayer.SEEK_CLOSEST);
            media.start();started=true;
            if(speed!=1f)try{media.setPlaybackParams(media.getPlaybackParams().setSpeed(speed));}
            catch(RuntimeException unsupported){speed=1f;if(detail!=null)detail.setRate(speed);}
            playing(true);ui.postDelayed(tick,60);
        }catch(RuntimeException e){failure();}
    }
    // FIX: keep a filtered view in newest-first order. Selection is restricted to that view.
    private final ArrayList<Row> all=new ArrayList<>(),marked=new ArrayList<>();
    private LinearLayout tools,bottom;
    private Button exit,refresh,rename,allButton;
    private String catalogHint="";
    private TextView heading;
    private EditText search;
    private SharedPreferences titles;
    private Map<String,Row> pendingDelete;
    private static final int REMOVE=100;
    private void filter(){
        if(detail!=null&&!detail.editing){detail.title.setText(detailTitle());detail.refreshSpeaker();}
        rows.clear();
        String q=search.getText().toString();
        for(Row r:all){
            if(!callerFilter.isEmpty()&&(r.group||!r.track.isCaller(callerFilter)))continue;
            if((r.group&&UiText.t("конференция").contains(q.trim().toLowerCase(java.util.Locale.ROOT)))||r.track.matches(q,titles.getString(r.key,""),contact(r))||r.track.isCaller(q)||(!r.line.isEmpty()&&r.line.equalsIgnoreCase(q.trim()))
                ||r.file.toLowerCase(java.util.Locale.ROOT).contains(q.toLowerCase(java.util.Locale.ROOT)))rows.add(r);
        }
        message.setVisibility(isHome()&&!rows.isEmpty()&&catalogHint.isEmpty()&&q.isEmpty()?View.GONE:View.VISIBLE);
        message.setText((rows.isEmpty()?(all.isEmpty()?UiText.t("Нет доступных записей"):UiText.t("Ничего не найдено")):
            UiText.t("Записей — ")+rows.size()+UiText.t("   ·   Сначала новые"))+(q.isEmpty()?catalogHint:""));
        adapter.notifyDataSetChanged();
    }
    android.graphics.drawable.Drawable icon(String name){
        android.graphics.drawable.Drawable image=getDrawable(getResources().getIdentifier("pura_"+name,"drawable",getPackageName())).mutate();
        if(colors!=null&&!"marked".equals(name)&&!"empty".equals(name)){
            image.setTint("pause".equals(name)?GREEN:"search".equals(name)?SUB:INK);
        }
        return image;
    }
    // FIX: one flat action bar, no background tint or elevation around individual icons.
    private Button tool(String text,String name,View.OnClickListener click){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTypeface(Typeface.DEFAULT);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setBackground(null);b.setStateListAnimator(null);
        b.setElevation(0);b.setTextColor(INK);b.setPadding(0,dp(9),0,dp(5));
        b.setMaxLines(1);b.setGravity(Gravity.CENTER);b.setIncludeFontPadding(false);
        b.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setCompoundDrawablesWithIntrinsicBounds(null,icon(name),null,null);b.setCompoundDrawablePadding(dp(4));
        b.setOnClickListener(click);
        // FIX: weight by Russian label width and keep the first and last button inside the viewport.
        float weight=name.equals("rename")?1.46f:name.equals("all")?1.25f:name.equals("delete")?.88f:1f;
        tools.addView(b,new LinearLayout.LayoutParams(0,dp(60),weight));
        return b;
    }
    private void selection(){
        int n=marked.size();boolean active=n>0;
        heading.setText(active?UiText.t("Выбрано — ")+n:isHome()?UiText.t("Pura Запись"):App.CATALOG?UiText.t("Записи разговоров"):UiText.t("Мои записи"));
        if(resetCaller!=null)resetCaller.setEnabled(!active);
        search.setEnabled(!active);refresh.setVisibility(active||isHome()?View.GONE:View.VISIBLE);
        if(isHome()){
            exit.setVisibility(active?View.VISIBLE:View.GONE);
            heading.setTextSize(active?20:getResources().getConfiguration().screenWidthDp<350?23:27);
            heading.setPadding(dp(6),dp(6),0,dp(6));
            homeSelection(active);
        }
        if(App.CATALOG&&!active)roundAction(exit,"previous");
        else{exit.setCompoundDrawables(null,null,null,null);exit.setText(active?"×":"‹");}
        exit.setContentDescription(active?UiText.t("Отмена"):UiText.t("Назад"));
        tools.setVisibility(active?View.VISIBLE:View.GONE);
        bottom.setVisibility(active||(App.CATALOG&&pick.getVisibility()!=View.VISIBLE)?View.GONE:View.VISIBLE);
        rename.setEnabled(n==1);rename.setAlpha(n==1?1f:.38f);
        allButton.setText(n>0&&n==rows.size()?UiText.t("Снять все"):UiText.t("Выбрать все"));
        adapter.notifyDataSetChanged();
    }
    private void mark(Row r){
        if(!rows.contains(r))return;
        if(current!=null)closeTrack();
        search.clearFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        if(!marked.remove(r))marked.add(r);
        selection();
    }
    @Override public void onBackPressed(){
        if(detail!=null){
            if(detail.editing)detail.editor(false);else hideDetail();
            return;
        }
        if(!marked.isEmpty()){marked.clear();selection();}
        else if(getIntent().hasExtra("journalId")&&isTaskRoot())finishAndRemoveTask();
        else super.onBackPressed();
    }
    private void rename(){
        if(marked.size()!=1)return;
        rename(marked.get(0));
    }
    private void rename(Row row){
        String key=row.key;
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint(UiText.t("Название"));
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(70)});
        name.setText(titles.getString(key,""));name.selectAll();
        new AlertDialog.Builder(this).setTitle(UiText.t("Переименовать в Pura"))
            .setMessage(UiText.t("Имя файла и связь с журналом сохранятся. Оставь поле пустым, чтобы убрать название."))
            .setView(name).setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Сохранить"),(d,w)->{
                String text=name.getText().toString().trim();
                if(text.isEmpty())titles.edit().remove(key).apply();else titles.edit().putString(key,text).apply();
                marked.clear();selection();filter();
            }).show();
    }
    private void details(){details(marked);}
    private void details(java.util.List<Row> marked){
            if(marked.isEmpty())return;
            String value=UiText.t("Выбрано — ")+marked.size();
            if(marked.size()==1){
                Row r=marked.get(0);value=(r.group?UiText.t("Конференция"):r.track.number)+"\n"+r.track.caption+UiText.t("\nДлительность  ")+r.length;
                if(r.direction==1||r.direction==2)value+=r.direction==1?UiText.t("\nВходящий"):UiText.t("\nИсходящий");
                if(!r.line.isEmpty())value+="\n"+r.line;
                if(App.CATALOG)value+=UiText.t("\nФайл  ")+r.file+(r.original.equals(r.file)?"":UiText.t("\nСвязь восстановлена в Pura по содержимому файла."));
            }
            AlertDialog.Builder info=new AlertDialog.Builder(this).setTitle(UiText.t("Сведения"))
                .setMessage(value+UiText.t("\n\nM4A · AAC\nВнутренняя память → Sounds → CallRecord")).setPositiveButton(UiText.t("Готово"),null);
            // FIX: show only this caller across both prefixes, never start audio or alter Huawei history.
            if(App.CATALOG&&marked.size()==1&&!marked.get(0).group){
                String number=Tracks.caller(marked.get(0).track.number);
                if(!number.isEmpty())info.setNeutralButton(UiText.t("Все записи номера"),(d,w)->{
                    this.marked.clear();selection();
                    startActivity(new Intent(this,Player.class).putExtra("caller",number));
                });
            }
            info.show();

    }
    private void confirmShare(){confirmShare(marked);}
    private void confirmShare(java.util.List<Row> marked){
        if(marked.isEmpty())return;
        ArrayList<Uri> files=new ArrayList<>();for(Row r:marked)files.add(r.uri);
        new AlertDialog.Builder(this).setTitle(UiText.t("Отправить записи?"))
            .setMessage(UiText.t("Выбрано — ")+files.size()+UiText.t(". В именах файлов могут быть полные номера. Передавай запись только с согласия собеседника."))
            .setNegativeButton(UiText.t("Отмена"),null)
            .setPositiveButton(UiText.t("Выбрать приложение"),(d,which)->{
                if(!foreground)return;
                Intent i=new Intent(files.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE).setType("audio/mp4");
                if(files.size()==1)i.putExtra(Intent.EXTRA_STREAM,files.get(0));else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,files);
                ClipData clip=ClipData.newRawUri("M4A",files.get(0));
                for(int k=1;k<files.size();k++)clip.addItem(new ClipData.Item(files.get(k)));
                i.setClipData(clip);i.addFlags(READ);
                try{startActivity(Intent.createChooser(i,UiText.t("Отправить записи")));}
                catch(RuntimeException e){App.self.notice(UiText.t("Не удалось открыть список приложений"));}
            }).show();
    }
    // FIX: reuse the scoped folder grant. Keep the explicit snapshot while the picker is open.
    private void confirmCatalogDelete(Map<String,Row> selected){
        if(!App.CATALOG || !writable() || selected.isEmpty())return;
        ArrayList<Uri> files=new ArrayList<>();
        ArrayList<String> ids=new ArrayList<>();
        for(Row r:selected.values()){
            String id=DocumentsContract.getDocumentId(r.uri);
            if(!validTreeItem(r.uri,id) || selected.get(id)!=r || r.hash==null)return;
            ids.add(id);files.add(r.uri);
        }
        if(DeleteRequest.matches(new ArrayList<>(selected.keySet()),ids,true,selected.keySet()))
            confirmFiles(selected,files);
    }
    private boolean validTreeItem(Uri file,String id){
        Uri tree=DocumentsContract.buildTreeDocumentUri(Tracks.AUTH,Tracks.DIR);
        return file.equals(DocumentsContract.buildDocumentUriUsingTree(tree,id));
    }
    private void askDelete(){askDelete(marked);}
    private void askDelete(java.util.List<Row> marked){
        if(marked.isEmpty()||inCall())return;
        Map<String,Row> ids=new HashMap<>();
        for(Row r:marked)ids.put(DocumentsContract.getDocumentId(r.uri),r);
        if(App.CATALOG && writable()){confirmCatalogDelete(ids);return;}
        if(App.CATALOG){requestWrite(ids);return;}
        new AlertDialog.Builder(this).setTitle(UiText.t("Доступ для удаления"))
            .setMessage(UiText.t("Отметь те же файлы в системном окне. Затем Pura попросит подтвердить удаление. Выбрано — ")+ids.size()+".")
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Выбрать файлы"),(d,w)->{
                pendingDelete=ids;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,ids.size()>1)
                    .putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(Tracks.AUTH,Tracks.DIR))
                    .addFlags(READ|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                try{startActivityForResult(i,REMOVE);}catch(RuntimeException e){pendingDelete=null;App.self.notice(UiText.t("Не удалось открыть файлы"));}
            }).show();
    }
    private void confirmDelete(int result,Intent i){
        Map<String,Row> expected=pendingDelete;pendingDelete=null;
        if(expected==null||result!=RESULT_OK||i==null)return;
        ArrayList<Uri> files=new ArrayList<>();ArrayList<String> ids=new ArrayList<>();
        boolean write=(i.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0;
        try{
            ClipData clip=i.getClipData();
            if(clip==null)files.add(i.getData());else for(int k=0;k<clip.getItemCount();k++)files.add(clip.getItemAt(k).getUri());
            for(Uri uri:files){
                String id=DocumentsContract.getDocumentId(uri);
                if(!DocumentsContract.buildDocumentUri(Tracks.AUTH,id).equals(uri))throw new SecurityException();
                ids.add(id);
            }
            if(!DeleteRequest.matches(new ArrayList<>(expected.keySet()),ids,write,expected.keySet()))throw new SecurityException();
        }catch(RuntimeException e){App.self.notice(UiText.t("Файлы не совпали или нет доступа. Ничего не удалено."));return;}
        confirmFiles(expected,files);
    }
    private void confirmFiles(Map<String,Row> expected,ArrayList<Uri> files){
        new AlertDialog.Builder(this).setTitle(UiText.t("Удалить оригиналы?"))
            .setMessage(UiText.t("Файлов — ")+files.size()+UiText.t(". Записи, их расшифровки и конспекты удалятся с телефона. Отменить удаление нельзя."))
            .setNegativeButton(UiText.t("Отмена"),null).setPositiveButton(UiText.t("Удалить"),(d,w)->{
                if(!foreground||inCall()||(App.CATALOG&&!writable())){App.self.notice(UiText.t("Сейчас удаление недоступно"));return;}
                closeTrack();
                io.execute(()->{
                    int removed=0;
                    boolean cleanupFailed=false;
                    for(Uri uri:files)try{
                        Row row=expected.get(DocumentsContract.getDocumentId(uri));
                        if(row==null)continue;
                        // FIX: never delete a different file that took the selected file's name.
                        if(App.CATALOG){
                            long size=Long.parseLong(row.hash.substring(0,row.hash.indexOf(':')));
                            if(!row.hash.equals(CatalogStore.fingerprint(this,uri,size)))continue;
                        }
                        if(DocumentsContract.deleteDocument(getContentResolver(),uri)){
                            removed++;
                            if(App.CATALOG){
                                CatalogStore.forget(this,row.original);
                                if(!CatalogStore.forgetTranscript(this,row.hash))cleanupFailed=true;
                            }
                            titles.edit().remove(row.key).remove("tags/"+row.hash).apply();
                        }
                    }catch(Exception ignored){}
                    final int count=removed;
                    final boolean warn=cleanupFailed;
                    ui.post(()->{if(!isDestroyed()){App.self.notice(warn?UiText.t("Не удалось удалить сохранённый текст."):UiText.t("Удалено ")+count+UiText.t(" из ")+files.size());if(foreground)load();}});
                });
            }).show();
    }
    @Override protected void onStart(){
        super.onStart();foreground=true;
        registerReceiver(unplug,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),Context.RECEIVER_NOT_EXPORTED);
        load();
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;playQuote();
        if(!java.util.Objects.equals(saved(),folder))load();
        else{refreshNames();refreshDirections();}
    }
    @Override protected void onPause(){quoteHash=null;journal=null;foreground=false;pause();super.onPause();}
    @Override protected void onStop(){
        restoreText=detail!=null&&detail.reading();restoreDetail=detail!=null;hideDetail();clearNames();clearDirections();generation++;release();unregisterReceiver(unplug);super.onStop();
    }
    @Override protected void onDestroy(){
        clearNames();clearDirections();people.shutdownNow();generation++;io.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putBoolean("detail",detail!=null||restoreDetail);
        b.putBoolean("reading",detail!=null?detail.reading():restoreText);
        b.putString("query",search.getText().toString());
        b.putBoolean("latest",latest);b.putString("caller",callerFilter);
        super.onSaveInstanceState(b);b.putParcelable("track",current);b.putInt("offset",position);
    }
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        if(App.CATALOG){
            int groups=0;for(Row r:rows)if(r.group)groups++;
            pw.println("PuraPlayer groups="+groups+" detail="+(detail!=null)+" wave="+(detail!=null&&detail.peaks!=null)+" rate="+speed);
            int incoming=0,outgoing=0;
            for(Row r:rows){if(r.direction==1)incoming++;if(r.direction==2)outgoing++;}
            pw.println("PuraDirections enabled="+directionsAllowed()+" incoming="+incoming+" outgoing="+outgoing);
        }
        pw.println("Pura100 library="+(folder!=null)+" items="+rows.size()+" ready="+ready+
          " playing="+(ready&&media.isPlaying())+" position="+position+" duration="+(ready?duration:0));
    }
}
