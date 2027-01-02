package local.pura;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.Locale;
import static local.pura.UiText.t;

// FIX: a single background job. A cancelled activity cannot publish stale results.
abstract class SpeechPage extends Activity {
    PuraStyle s;
    LinearLayout list,footer;
    SpeechStore store;
    final Handler handler=new Handler(Looper.getMainLooper());
    private Future<?> job;
    private volatile int generation;
    private MediaPlayer media;
    private AudioFocusRequest focus;
    private float from,to;
    private boolean prepared;
    private TextView control;
    private SeekBar seek;
    private Uri source;
    interface Work<T>{T run(Consumer<String> status) throws Exception;}
    void screen(String title){
        s=new PuraStyle(this);
        store=new SpeechStore(this);
        footer=s.box(false);
        list=SettingsHub.screen(this,s,title,footer);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    void reset(){
        list.removeAllViews();
        ((ScrollView)list.getParent()).scrollTo(0,0);
    }
    TextView title(LinearLayout card,String label){
        TextView v=s.text(card,label,18,s.c.ink);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        v.setPadding(0,s.dp(16),0,s.dp(6));return v;
    }
    TextView info(LinearLayout card,String text){
        TextView v=s.text(card,text,15,s.c.sub);
        v.setPadding(0,s.dp(6),0,s.dp(14));return v;
    }
    TextView button(LinearLayout card,String text,Runnable action){
        TextView v=s.text(card,text,16,s.c.onAction);
        v.setBackground(s.shape(s.c.action,23));v.setGravity(Gravity.CENTER);
        v.setPadding(s.dp(10),s.dp(12),s.dp(10),s.dp(12));v.setMinHeight(s.dp(48));
        v.setOnClickListener(t->action.run());
        ((LinearLayout.LayoutParams)v.getLayoutParams()).setMargins(0,s.dp(6),0,s.dp(14));
        return v;
    }
    void notice(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    static String clock(float seconds){
        int n=(int)Math.max(0,seconds);return String.format(Locale.ROOT,"%02d:%02d",n/60,n%60);
    }
    void cancel(){
        generation++;
        if(job!=null)job.cancel(true);
        job=null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    abstract void home();
    void failed(Exception e){
        home();
        notice(e instanceof SpeechEngine.TooLong?t("Выбери запись до 3 минут."):
            e instanceof SpeechEngine.Silent?t("Не удалось разобрать речь. Попробуй другую запись."):
            t("Не удалось обработать запись. Проверь доступ к файлу и свободное место."));
    }
    <T> void process(String name,Work<T> task,Consumer<T> onDone){
        cancel();stop();reset();
        int id=generation;
        LinearLayout c=s.card(list);
        title(c,name);
        TextView progress=info(c,t("Подготовка на телефоне…"));
        c.addView(new ProgressBar(this),-1,s.dp(46));
        s.action(c,t("Отмена"),null,v->{cancel();home();});
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        job=SpeechEngine.queue.submit(()->{
            try{
                T result=task.run(message->handler.post(()->{if(id==generation)progress.setText(message);}));
                handler.post(()->{if(id==generation){cancel();onDone.accept(result);}});
            }catch(Exception|LinkageError|OutOfMemoryError error){
                handler.post(()->{if(id==generation){
                    cancel();
                    failed(error instanceof Exception?(Exception)error:new Exception());
                }});
            }
        });
    }
    boolean processing(){return job!=null;}
    void stop(){
        handler.removeCallbacks(tick);
        if(media!=null){media.release();media=null;}
        if(focus!=null){getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);focus=null;}
        footer.removeAllViews();prepared=false;
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(!prepared || media==null)return;
            try{
                int pos=media.getCurrentPosition();
                if(to>0 && pos>=to*1000){stop();return;}
                seek.setProgress(pos);
                boolean playing=media.isPlaying();
                control.setText((playing?"Ⅱ   ":"▶   ")+clock(pos/1000f)+"  /  "+clock(media.getDuration()/1000f));
                if(playing)handler.postDelayed(this,120);
            }catch(RuntimeException ex){stop();}
        }
    };
    void listen(Uri uri,float at,float end){
        stop();
        if(App.self.call() || App.self.busy){notice(t("Дождись завершения звонка."));return;}
        from=at;to=end;source=uri;
        try{
            AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{if(change<0)stop();}).build();
            if(getSystemService(AudioManager.class).requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                stop();return;
            }
            media=new MediaPlayer();media.setAudioAttributes(attrs);media.setDataSource(this,source);
            control=button(footer,t("Загрузка…"),()->{
                if(!prepared)return;
                if(media.isPlaying())media.pause();else media.start();
                handler.removeCallbacks(tick);tick.run();
            });
            seek=new SeekBar(this);
            if(end<=0)footer.addView(seek,-1,s.dp(36));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){}
                public void onStopTrackingTouch(SeekBar s){}
                public void onProgressChanged(SeekBar s,int pos,boolean user){
                    if(user && prepared)media.seekTo(pos,MediaPlayer.SEEK_CLOSEST);
                }
            });
            media.setOnErrorListener((p,a,b)->{if(p==media)stop();return true;});
            media.setOnCompletionListener(p->{if(p==media)stop();});
            media.setOnPreparedListener(p->{
                if(media!=p)return;
                seek.setMax(p.getDuration());
                p.setOnSeekCompleteListener(q->{
                    if(q!=media || prepared)return;
                    prepared=true;q.start();tick.run();
                });
                p.seekTo((long)(1000*from),MediaPlayer.SEEK_CLOSEST);
            });
            media.prepareAsync();
        }catch(Exception e){stop();notice(t("Не удалось открыть аудио."));}
    }
    @Override protected void onStop(){stop();super.onStop();}
    @Override protected void onDestroy(){cancel();stop();super.onDestroy();}
}
