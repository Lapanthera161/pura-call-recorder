package local.pura;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import static local.pura.SpeechRules.*;
import static local.pura.UiText.t;

// FIX: enrollment requires an explicit sample, a speaker selection for each call and a final confirmation.
public final class VoiceSetup extends SpeechPage {
    private static final int MIC=71, CHOOSE=72;
    private static final String PHRASE="Сегодня у меня хороший день. Я говорю спокойно и своим обычным голосом. После обеда я позвоню друзьям и расскажу о планах на выходные.";
    private final List<Uri> calls=new ArrayList<>();
    private int index,accepted;
    private float[] pending;
    private boolean capturing;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);screen(t("Мой голос"));home();
    }
    @Override void home(){
        stop();reset();calls.clear();index=accepted=0;pending=null;capturing=false;
        LinearLayout c=s.card(list);
        title(c,store.exists()?t("Образец сохранён"):t("Как узнать твой голос?"));
        info(c,t("Для двух голосов Pura сравнит реплики с образцом. При сомнениях оставит номера голосов. Имя из контактов появится, если показ имён разрешён."));
        button(c,t("Произнести фразу"),this::phrase);
        s.action(c,t("Выбрать записи звонков"),"history",v->pick());
        info(c,t("Выбери от 1 до 3 записей. Для образца Pura проверит начало каждой записи. Отметь свой голос в звонках с разными людьми."));
        LinearLayout privacy=s.card(list);
        title(privacy,t("Только на этом телефоне"));
        info(privacy,t("Сохраняется зашифрованный профиль. Звук с микрофона не сохраняется. Новый образец заменит старый после подтверждения."));
        if(store.exists()){
            TextView remove=s.action(privacy,t("Удалить профиль"),null,v->new AlertDialog.Builder(this)
                .setTitle(t("Удалить профиль голоса?")).setMessage(t("Записи останутся на месте."))
                .setNegativeButton(t("Отмена"),null).setPositiveButton(t("Удалить"),(d,i)->{
                    try{store.clear();home();}catch(Exception e){notice(t("Проверь, удалён ли профиль."));home();}
                }).show());
            remove.setTextColor(s.c.danger);
        }
    }
    private void phrase(){
        reset();
        LinearLayout c=s.card(list);
        title(c,t("Прочитай вслух после нажатия"));
        info(c,t(PHRASE)).setTextSize(20);
        info(c,t("12 секунд в тихом месте. Говори как во время звонка."));
        button(c,t("Записать 12 секунд"),()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)capture();
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
        });
        s.action(c,t("Отмена"),null,v->home());
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code!=MIC)return;
        if(grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED)phrase();
        else {home();notice(t("Без микрофона можно выбрать записи звонков."));}
    }
    private void capture(){
        if(App.self.call() || App.self.busy){notice(t("Дождись завершения звонка."));return;}
        capturing=true;
        process(t("Говори сейчас"),status->{
            float[] x=record(status);
            status.accept(t("Проверяю образец…"));
            return SpeechEngine.load(this).example(x);
        },sample->{
            capturing=false;
            if(sample==null){home();notice(t("Слишком мало речи. Попробуй ещё раз."));return;}
            pending=sample;confirm();
        });
        LinearLayout c=(LinearLayout)list.getChildAt(0);
        info(c,t(PHRASE)).setTextSize(19);
    }
    private float[] record(Consumer<String> status) throws Exception {
        int rate=SpeechEngine.RATE, mono=AudioFormat.CHANNEL_IN_MONO, pcm=AudioFormat.ENCODING_PCM_16BIT;
        int n=AudioRecord.getMinBufferSize(rate,mono,pcm);
        if(n<=0)throw new java.io.IOException();
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,mono,pcm,Math.max(n*2,rate));
        short[] frame=new short[1600];float[] out=new float[12*rate];
        try{
            SpeechEngine.active();
            mic.startRecording();
            if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new java.io.IOException();
            int last=-1,voiced=0;
            for(int pos=0;pos<out.length;){
                SpeechEngine.active();
                if(App.self.busy || App.self.call())throw new java.io.IOException();
                int left=12-pos/rate;
                if(left!=last){status.accept(clock(left));last=left;}
                int read=mic.read(frame,0,Math.min(frame.length,out.length-pos));
                if(read<=0)throw new java.io.IOException();
                double energy=0;
                for(int i=0;i<read;i++){
                    float value=frame[i]/32768f;energy+=value*value;out[pos++]=value;
                }
                if(energy/read>.00004)voiced+=read;
            }
            if(voiced<rate*3)throw new SpeechEngine.Silent();
            return out;
        }finally{mic.release();}
    }
    @Override protected void onPause(){
        if(capturing){cancel();home();}
        super.onPause();
    }
    private void pick(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                android.provider.DocumentsContract.buildDocumentUri(Tracks.AUTH,Tracks.DIR));
        try{startActivityForResult(i,CHOOSE);}catch(ActivityNotFoundException ex){notice(t("Не удалось открыть аудио."));}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=CHOOSE || result!=RESULT_OK || data==null)return;
        LinkedHashSet<Uri> selection=new LinkedHashSet<>();
        if(data.getClipData()!=null){
            ClipData items=data.getClipData();
            for(int i=0;i<items.getItemCount();i++)selection.add(items.getItemAt(i).getUri());
        }else selection.add(data.getData());
        if(selection.contains(null) || selection.size()>3 || selection.isEmpty()){
            notice(t("Выбери от одной до трёх записей."));return;
        }
        calls.addAll(selection);next();
    }
    private void next(){
        stop();
        if(index==calls.size()){
            if(pending!=null)confirm();
            else {home();notice(t("Подходящие реплики не выбраны."));}
            return;
        }
        Uri uri=calls.get(index);
        String progress=t("Запись")+" "+(index+1)+" / "+calls.size();
        process(progress,status->SpeechEngine.load(this).run(SpeechEngine.read(this,uri),false,status),r->{
            reset();
            LinearLayout top=s.card(list);
            title(top,progress);
            info(top,t("Прослушай фрагменты и выбери только свой голос."));
            int count=0;
            if(r.speakers.length==2){
                for(int i=0;i<2;i++){
                    float[] voice=r.speakers[i];
                    List<Turn> clean=reference(r.turns,i);
                    if(voice==null || clean.isEmpty() || clean.get(0).end-clean.get(0).start<.9f)continue;
                    count++;
                    LinearLayout c=s.card(list);
                    title(c,t("Голос")+" "+(i+1));
                    for(int j=0;j<Math.min(2,clean.size());j++){
                        Turn part=clean.get(j);
                        s.action(c,"▶   "+clock(part.start)+"  –  "+clock(Math.min(part.start+8,part.end)),null,
                            v->listen(uri,part.start,Math.min(part.start+8,part.end)));
                    }
                    button(c,t("Это мой голос"),()->{
                        stop();
                        float[] joined=merge(pending,voice);
                        if(joined==null){notice(t("Голос отличается от предыдущего. Проверь выбор или пропусти эту запись."));return;}
                        pending=joined;accepted++;index++;next();
                    });
                }
            }
            if(count==0)info(top,t("Не удалось выделить два голоса с чёткими репликами."));
            LinearLayout actions=s.card(list);
            s.action(actions,t("Пропустить запись"),null,v->{index++;next();});
            s.action(actions,t("Отмена"),null,v->home());
        });
    }
    private void confirm(){
        reset();
        LinearLayout c=s.card(list);
        title(c,t("Сохранить мой голос?"));
        info(c,accepted>0?t("Подтверждено записей")+"  "+accepted:t("Образец с микрофона готов."));
        info(c,t("При сохранении предыдущий профиль будет заменён. Тексты и исходные записи не изменятся."));
        button(c,t("Сохранить профиль"),()->{
            try{store.write(pending);home();notice(t("Образец сохранён"));}
            catch(Exception e){notice(t("Не удалось сохранить профиль."));}
        });
        s.action(c,t("Отмена"),null,v->home());
    }
}
