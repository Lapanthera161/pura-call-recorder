package local.pura;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

// FIX: a second view of the same player, never a second MediaPlayer.
final class RecordingView extends LinearLayout {
    // FIX: the optional speech module borrows this view's position and seek controls.
    interface Transcripts {Inline panel(RecordingView view);}
    interface Inline {
        View view();
        void sync(int ms);
        void refreshSpeaker();
        void close();
    }
    private final ScrollView body;
    private final int waveHeight;
    private Button textButton;
    private Inline inline;
    final Player host;
    final PuraColors c;
    final Uri file;
    final String hash;
    final SharedPreferences preferences;
    final Wave wave;
    final ImageButton play,back,more;
    final TextView title,clock,remaining;
    final LinearLayout tools,tags,range;
    final Button speed,skip;
    final TreeMap<Integer,String> marks=new TreeMap<>();
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    boolean editing,dragging,skipping,disposed,analyzing,exporting;
    int pos,length,left,right;
    int[] peaks,skips=new int[0];
    int scale=1;
    float rate=1f;
    final int accent=0xfff34730;
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private LayoutParams lp(int w,int h){return new LayoutParams(w,h);}
    private LinearLayout line(boolean horizontal){
        LinearLayout l=new LinearLayout(host);l.setOrientation(horizontal?HORIZONTAL:VERTICAL);
        l.setGravity(Gravity.CENTER);return l;
    }
    private TextView text(int size,int color){
        TextView t=new TextView(host);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);return t;
    }
    private ImageButton icon(String name,String hint,Runnable action){
        ImageButton b=new ImageButton(host);b.setContentDescription(hint);b.setImageDrawable(host.icon(name));
        b.setBackground(null);b.setOnClickListener(v->action.run());return b;
    }
    private Button tool(LinearLayout parent,String name,String hint,float weight,Runnable action){
        Button b=new Button(host);b.setAllCaps(false);b.setText(hint);b.setTextColor(c.ink);
        b.setSingleLine(true);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setPadding(dp(1),dp(7),dp(1),dp(1));b.setStateListAnimator(null);b.setBackground(null);
        b.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setCompoundDrawablesWithIntrinsicBounds(null,host.icon(name),null,null);b.setCompoundDrawablePadding(dp(4));
        b.setOnClickListener(v->action.run());parent.addView(b,new LayoutParams(0,dp(60),weight));return b;
    }
    RecordingView(Player p,PuraColors colors,Uri uri,String digest,SharedPreferences prefs){
        super(p);host=p;c=colors;file=uri;hash=digest;preferences=prefs;
        setOrientation(VERTICAL);setBackgroundColor(c.paper);
        setOnApplyWindowInsetsListener((v,in)->{
            Insets s=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            setPadding(s.left,s.top,s.right,s.bottom);return in;
        });
        LinearLayout top=line(true);top.setPadding(dp(8),0,dp(8),0);addView(top,lp(-1,dp(56)));
        back=icon("previous",UiText.t("Назад"),host::onBackPressed);top.addView(back,lp(dp(48),dp(48)));
        title=text(20,c.ink);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);title.setPadding(dp(5),0,0,0);
        LinearLayout caption=line(false);caption.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(caption,new LayoutParams(0,-1,1));caption.addView(title,lp(-1,-2));
        if(host.hasTranscript()){
            TextView date=text(13,c.sub);date.setGravity(Gravity.START);date.setPadding(dp(5),dp(2),0,0);
            date.setText(host.detailDate());date.setSingleLine(true);caption.addView(date,lp(-1,-2));
        }
        more=icon("dots",UiText.t("Ещё"),()->{if(editing)save(false);else menu();});
        top.addView(more,lp(dp(48),dp(48)));
        body=new ScrollView(host);body.setFillViewport(true);
        addView(body,new LayoutParams(-1,0,1));
        LinearLayout column=line(false);column.setGravity(Gravity.TOP);body.addView(column);
        int h=Math.max(150,Math.min(370,(int)(getResources().getConfiguration().screenHeightDp*.33)));
        waveHeight=dp(h);wave=new Wave();column.addView(wave,lp(-1,waveHeight));
        clock=text(49,c.ink);clock.setSingleLine(true);clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        clock.setAutoSizeTextTypeUniformWithConfiguration(26,49,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        column.addView(clock,lp(-1,dp(62)));
        remaining=text(16,c.sub);column.addView(remaining,lp(-1,dp(26)));
        tags=line(false);tags.setPadding(dp(18),dp(12),dp(18),dp(4));column.addView(tags,lp(-1,-2));
        boolean speech=host.hasTranscript() && host.getApplication() instanceof Transcripts;
        tools=line(true);addView(tools,lp(-1,dp(speech?72:62)));
        tool(tools,"trim",UiText.t("Изменить"),speech?1.13f:1f,()->editor(true));
        skip=tool(tools,"silence",UiText.t("Пропустить паузы"),speech?1.28f:1.58f,()->{
            if(peaks==null){notice(analyzing?UiText.t("Строится волна"):UiText.t("Для этой записи паузы недоступны"));return;}
            skipping=!skipping;paintSkip();
            notice(skipping?(skips.length==0?UiText.t("Длинных пауз нет"):UiText.t("Пропуск пауз включён")):UiText.t("Пропуск пауз выключен"));
        });
        speed=tool(tools,"speed",UiText.t("Скорость"),speech?1.08f:.95f,this::speedDialog);
        tool(tools,"tag",UiText.t("Тег"),.82f,this::mark);
        if(speech){
            textButton=tool(tools,"text",UiText.t("Текст"),.86f,()->showText(!reading()));
            tool(tools,"notes",UiText.t("Конспект"),1.14f,()->host.transcript(true));
            for(int i=0;i<tools.getChildCount();i++){
                Button b=(Button)tools.getChildAt(i);
                b.setTypeface(Typeface.DEFAULT);b.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
                b.getLayoutParams().height=dp(72);b.setIncludeFontPadding(false);
            }
            skip.setSingleLine(false);skip.setMaxLines(2);skip.setHorizontallyScrolling(false);
            skip.setText(UiText.t("Пропустить паузы").replace(' ','\n'));
        }
        range=line(true);addView(range,lp(-1,dp(62)));range.setVisibility(GONE);
        tool(range,"trim",UiText.t("Обрезать"),1,this::trimDialog);
        boolean landscape=getResources().getConfiguration().screenHeightDp<480;
        LinearLayout footer=line(true);addView(footer,lp(-1,dp(landscape?53:93)));
        play=icon("listen",UiText.t("Воспроизвести"),()->{
            if(editing&&(pos<left||pos>=right))host.jump(left);
            host.toggle();
        });
        GradientDrawable bg=new GradientDrawable();bg.setShape(GradientDrawable.OVAL);bg.setColor(c.card);
        play.setBackground(bg);play.setElevation(dp(2));footer.addView(play,lp(dp(landscape?48:68),dp(landscape?48:68)));
        clock.setText("00:00,00");remaining.setText(UiText.t("Открываю…"));play.setEnabled(false);
        title.setText(host.detailTitle());readTags();
    }
    void notice(String t){App.self.notice(t);}
    void ready(int ms){
        if(ms<=0||disposed||length==ms)return;
        length=ms;right=ms;play.setEnabled(true);sync(pos);showTags();
        analyzing=true;
        worker.execute(()->{
            int[] data=null;
            try{data=AudioTools.peaks(host.getApplicationContext(),file,ms);}catch(Exception ignored){}
            int[] values=data,jumps=data==null?new int[0]:ClipPolicy.skips(data);
            host.runOnUiThread(()->{
                if(disposed)return;
                analyzing=false;peaks=values;skips=jumps;
                int max=1;if(values!=null)for(int v:values)max=Math.max(max,v);
                scale=max;wave.invalidate();
            });
        });
    }
    void sync(int ms){
        if(!dragging)pos=ms;
        clock.setText(ClipPolicy.clock(pos));
        if(inline!=null)inline.sync(pos);
        if(length>0)remaining.setText(editing?ClipPolicy.clock(left)+"  –  "+ClipPolicy.clock(right):ClipPolicy.clock(length));
        wave.invalidate();
    }
    void playing(boolean on){
        play.setImageDrawable(host.icon(on?"hold":"listen"));
        play.setContentDescription(on?UiText.t("Пауза"):UiText.t("Воспроизвести"));
    }
    int next(int ms){return skipping&&!editing?ClipPolicy.next(skips,ms):ms;}
    void dispose(){disposed=true;showText(false);worker.shutdownNow();}
    boolean reading(){return inline!=null;}
    void refreshSpeaker(){if(inline!=null)inline.refreshSpeaker();}
    void showText(boolean show){
        if(textButton==null || show==reading() || (show&&(disposed||editing)))return;
        if(show){
            inline=((Transcripts)host.getApplication()).panel(this);
            LayoutParams box=new LayoutParams(-1,0,1);box.setMargins(dp(12),dp(7),dp(12),dp(6));
            addView(inline.view(),indexOfChild(tools),box);
        }else{
            inline.close();removeView(inline.view());inline=null;
        }
        tags.setVisibility(show?GONE:VISIBLE);
        body.setLayoutParams(show?lp(-1,-2):new LayoutParams(-1,0,1));
        int height=getResources().getConfiguration().screenHeightDp;
        boolean shortScreen=show&&height<560;
        wave.setVisibility(show&&height<430?GONE:VISIBLE);
        wave.setLayoutParams(lp(-1,show?dp(shortScreen?64:Math.min(152,Math.max(86,height/6))):waveHeight));
        clock.setLayoutParams(lp(-1,dp(shortScreen?31:show?51:62)));
        remaining.setVisibility(shortScreen?GONE:VISIBLE);
        textButton.setSelected(show);textButton.setTextColor(show?c.accent:c.ink);
        textButton.getCompoundDrawables()[1].setTint(show?c.accent:c.ink);
        GradientDrawable active=new GradientDrawable();active.setCornerRadius(dp(19));active.setColor(c.soft);
        textButton.setBackground(show?active:null);
        sync(pos);body.scrollTo(0,0);
    }
    void paintSkip(){
        skip.setSelected(skipping);skip.setTextColor(skipping?c.accent:c.ink);
        skip.getCompoundDrawables()[1].setTint(skipping?c.accent:c.ink);
    }
    void setRate(float value){
        rate=value;
        speed.setText(rate==1f?UiText.t("Скорость"):Float.toString(rate).replace('.',',')+"×");
        speed.getCompoundDrawables()[1].setTint(rate==1f?c.ink:c.accent);
    }
    void speedDialog(){
        float[] speeds={.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] names={"0,5×","0,75×","1,0×","1,25×","1,5×","1,75×","2,0×"};
        int choice=2;for(int i=0;i<speeds.length;i++)if(rate==speeds[i])choice=i;
        new AlertDialog.Builder(host).setTitle(UiText.t("Скорость воспроизведения")).setSingleChoiceItems(names,choice,(d,i)->{
            d.dismiss();
            if(disposed||!host.setSpeed(speeds[i]))return;
            setRate(speeds[i]);
        }).setNegativeButton(UiText.t("Отмена"),null).show();
    }
    String key(){return "tags/"+hash;}
    void readTags(){
        if(hash==null)return;
        try{
            org.json.JSONObject o=new org.json.JSONObject(preferences.getString(key(),"{}"));
            for(Iterator<String> it=o.keys();it.hasNext()&&marks.size()<500;){
                String k=it.next();int i=Integer.parseInt(k);if(i>=0)marks.put(i,o.getString(k));
            }
        }catch(Exception ignored){}
    }
    void saveTags(){
        org.json.JSONObject o=new org.json.JSONObject();
        try{for(Map.Entry<Integer,String> e:marks.entrySet())o.put(e.getKey().toString(),e.getValue());}
        catch(org.json.JSONException e){return;}
        preferences.edit().putString(key(),o.toString()).apply();showTags();wave.invalidate();
    }
    void mark(){
        if(length==0||hash==null)return;
        if(reading())showText(false);
        if(marks.size()>=500){notice(UiText.t("Достигнут предел тегов"));return;}
        int at=Math.min(length-1,pos);
        if(marks.containsKey(at)){editTag(at);return;}
        marks.put(at,UiText.t("Тег ")+(marks.size()+1));saveTags();
    }
    void editTag(int at){
        EditText t=new EditText(host);t.setText(marks.get(at));t.setSingleLine(true);t.selectAll();
        t.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        new AlertDialog.Builder(host).setTitle(UiText.t("Изменить тег")).setView(t)
            .setNeutralButton(UiText.t("Удалить"),(d,i)->{marks.remove(at);saveTags();})
            .setPositiveButton(UiText.t("Сохранить"),(d,i)->{String s=t.getText().toString().trim();if(!s.isEmpty()){marks.put(at,s);saveTags();}})
            .setNegativeButton(UiText.t("Отмена"),null).show();
    }
    void showTags(){
        tags.removeAllViews();
        for(Map.Entry<Integer,String> e:marks.entrySet()){
            int at=e.getKey();if(at>length)continue;
            LinearLayout row=line(true);tags.addView(row,lp(-1,dp(50)));
            TextView t=text(15,c.ink);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setText(ClipPolicy.clock(at)+"     "+e.getValue());t.setGravity(Gravity.CENTER_VERTICAL);
            t.setOnClickListener(v->{if(editing&&(at<left||at>right))return;host.jump(at);});
            row.addView(t,new LayoutParams(0,-1,1));
            row.addView(icon("rename",UiText.t("Изменить тег"),()->editTag(at)),lp(dp(48),dp(48)));
        }
    }
    void menu(){
        PopupMenu m=new PopupMenu(host,more);
        if(textButton!=null)m.getMenu().add(UiText.t("Настройки"));
        for(String s:new String[]{UiText.t("Отправить"),UiText.t("Настроить как сигнал"),UiText.t("Переименовать"),UiText.t("Удалить"),UiText.t("Сведения")})m.getMenu().add(s);
        m.setOnMenuItemClickListener(item->{
            if(disposed)return true;
            String name=item.getTitle().toString();
            if(name.equals(UiText.t("Настройки"))){
                host.startActivity(new Intent().setClassName(host,"local.pura.SettingsHub"));return true;
            }
            if(name.equals(UiText.t("Настроить как сигнал")))save(true);else host.detailAction(name);
            return true;
        });m.show();
    }
    void editor(boolean on){
        if(length<500&&on){notice(UiText.t("Запись слишком короткая"));return;}
        if(on)showText(false);
        host.pauseDetail();editing=on;left=0;right=length;
        title.setText(on?UiText.t("Изменить"):host.detailTitle());
        back.setImageDrawable(host.icon(on?"cancel":"previous"));back.setContentDescription(on?UiText.t("Отмена"):UiText.t("Назад"));
        more.setImageDrawable(host.icon(on?"done":"dots"));more.setContentDescription(on?UiText.t("Сохранить копию"):UiText.t("Ещё"));
        range.setVisibility(on?VISIBLE:GONE);tools.setVisibility(on?GONE:VISIBLE);sync(pos);
    }
    void trimDialog(){
        if(exporting)return;
        host.pauseDetail();
        LinearLayout l=line(false);l.setPadding(dp(22),dp(10),dp(22),dp(2));
        TextView limits=text(16,c.ink);l.addView(limits,lp(-1,dp(36)));
        for(int i=0;i<2;i++){
            boolean first=i==0;SeekBar s=new SeekBar(host);s.setMax(length);s.setProgress(first?left:right);
            s.setContentDescription(first?UiText.t("Начало фрагмента"):UiText.t("Конец фрагмента"));l.addView(s,lp(-1,dp(46)));
            s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){host.jump(left);}
                public void onProgressChanged(SeekBar b,int v,boolean user){
                    if(!user)return;
                    if(first)left=Math.min(v,right-500);else right=Math.max(v,left+500);
                    b.setProgress(first?left:right);
                    limits.setText(ClipPolicy.clock(left)+"  –  "+ClipPolicy.clock(right));sync(pos);
                }
            });
        }
        limits.setText(ClipPolicy.clock(left)+"  –  "+ClipPolicy.clock(right));
        new AlertDialog.Builder(host).setTitle(UiText.t("Обрезать")).setView(l).setNegativeButton(UiText.t("К плееру"),null)
            .setPositiveButton(UiText.t("Сохранить копию"),(d,i)->save(false)).show();
    }
    void save(boolean tone){
        if(exporting||length==0)return;
        if(!tone&&!ClipPolicy.trim(left,right,length)){trimDialog();return;}
        host.pauseDetail();
        String question=tone?UiText.t("Создать копию для сигнала?"):UiText.t("Сохранить фрагмент?");
        String hint=tone?UiText.t("Разговор станет доступен другим приложениям как мелодия в Ringtones. Затем выбери файл в настройках звука."):UiText.t("Копия появится в «Файлы → Музыка → Pura». Оригинал и связь с журналом сохранятся.");
        new AlertDialog.Builder(host).setTitle(question).setMessage(hint).setNegativeButton(UiText.t("Отмена"),null)
            .setPositiveButton(UiText.t("Сохранить"),(d,i)->{
                if(disposed||exporting)return;
                exporting=true;int a=left,b=right;
                worker.execute(()->{
                    Uri out=null;
                    try{out=AudioTools.copy(host.getApplicationContext(),file,hash,a,b,length,tone);}
                    catch(Exception ignored){}
                    Uri copy=out;
                    host.runOnUiThread(()->{
                        if(disposed)return;
                        exporting=false;
                        if(copy==null){notice(UiText.t("Не удалось создать копию. Проверь доступ и свободное место"));return;}
                        if(!tone){editor(false);notice(UiText.t("Копия сохранена в Music/Pura"));return;}
                        new AlertDialog.Builder(host).setTitle(UiText.t("Копия в Ringtones")).setMessage(UiText.t("В настройках звука выбери новую мелодию Pura."))
                            .setNegativeButton(UiText.t("Закрыть"),null).setPositiveButton(UiText.t("Настройки звука"),(dialog,j)->{
                                try{host.startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS));}
                                catch(RuntimeException e){notice(UiText.t("Открой настройки звука на телефоне"));}
                            }).show();
                    });
                });
            }).show();
    }
    final class Wave extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        float startX,center;
        int original,handle;
        Wave(){
            super(host);setContentDescription(UiText.t("Звуковая волна. Проведи для перемотки"));setFocusable(true);
        }
        float unit(){return getResources().getDisplayMetrics().density*.03f;}
        float x(int ms){return center+(ms-pos)*unit();}
        @Override public void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight(),r=dp(35);
            center=w*.5f;
            float mid=(h+r)*.5f;
            paint.setStyle(Paint.Style.FILL);paint.setColor(c.press);canvas.drawRect(0,r,w,h,paint);
            if(editing){paint.setColor((c.accent&0xffffff)|0x18000000);canvas.drawRect(x(left),r,x(right),h,paint);}
            paint.setTextSize(dp(10));paint.setTextAlign(Paint.Align.CENTER);paint.setStrokeWidth(Math.max(1,dp(1)*.5f));
            int from=(int)(pos-center/unit()),to=(int)(pos+center/unit());
            for(int t=from/500*500;t<=to;t+=500){
                float at=x(t);paint.setColor(t%2000==0?c.sub:c.outline);
                canvas.drawLine(at,r-dp(t%2000==0?14:9),at,r,paint);
                if(t>=0&&t%2000==0){paint.setColor(c.sub);canvas.drawText(Logic.clock(t/1000),at,r-dp(18),paint);}
            }
            if(peaks!=null){
                paint.setStrokeWidth(dp(2));paint.setStrokeCap(Paint.Cap.ROUND);
                for(int i=Math.max(0,from/ClipPolicy.STEP/4*4);i<peaks.length&&i*ClipPolicy.STEP<=to;i+=4){
                    int value=peaks[i];
                    for(int j=1;j<4&&i+j<peaks.length;j++)value=Math.max(value,peaks[i+j]);
                    float dx=x(i*ClipPolicy.STEP);
                    float dy=(float)Math.sqrt(value/(float)scale)*(h-r)*.32f+dp(1);
                    paint.setColor(c.sub);paint.setAlpha(160);canvas.drawLine(dx,mid-dy,dx,mid+dy,paint);
                }
            }else if(length>0){
                paint.setColor(c.sub);paint.setTextSize(dp(13));
                canvas.drawText(analyzing?UiText.t("Строится волна…"):UiText.t("Волна недоступна"),center,mid,paint);
            }
            paint.setColor(c.accent);
            for(Integer i:marks.keySet())canvas.drawCircle(x(i),h-dp(12),dp(4),paint);
            if(editing){
                paint.setColor(c.ink);paint.setStrokeWidth(dp(2));
                for(int point:new int[]{left,right}){
                    float at=x(point);canvas.drawLine(at,r,at,h,paint);
                    canvas.drawRoundRect(at-dp(3),mid-dp(23),at+dp(3),mid+dp(23),dp(3),dp(3),paint);
                }
            }
            paint.setColor(accent);paint.setStrokeWidth(dp(2));canvas.drawLine(center,r-dp(12),center,h-dp(5),paint);
            canvas.drawCircle(center,h-dp(6),dp(4),paint);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(length<1)return false;
            float dx=e.getX();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    host.pauseDetail();dragging=true;startX=dx;original=pos;handle=0;
                    if(editing){
                        float a=Math.abs(dx-x(left)),b=Math.abs(dx-x(right));
                        if(Math.min(a,b)<dp(20))handle=a<b?1:2;
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(handle==1)left=Math.max(0,Math.min(right-500,pos+Math.round((dx-center)/unit())));
                    else if(handle==2)right=Math.min(length,Math.max(left+500,pos+Math.round((dx-center)/unit())));
                    else pos=Math.max(0,Math.min(length,original+Math.round((startX-dx)/unit())));
                    sync(pos);break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging=false;getParent().requestDisallowInterceptTouchEvent(false);
                    if(handle!=0)host.jump(left);
                    else if(Math.abs(startX-dx)<dp(4)&&e.getActionMasked()==MotionEvent.ACTION_UP)host.jump(pos+Math.round((dx-center)/unit()));
                    else host.jump(pos);
                    break;
            }
            return true;
        }
    }
}
