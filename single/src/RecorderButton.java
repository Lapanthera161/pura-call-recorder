package local.pura;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.Button;

// FIX: only Huawei Recorder. Manual shortcut or separately enabled, verified journal playback.
public final class RecorderButton extends AccessibilityService {
    private static final String PKG="com.huawei.soundrecorder";
    private static final String FOLDER=PKG+":id/call_record_list_fragment_id";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Button button;
    private int window=-1,shown=-1,active=-1;
    private boolean leaving;
    private int attempts;
    static volatile boolean connected;
    @Override protected void onServiceConnected(){super.onServiceConnected();connected=true;}
    private final java.util.concurrent.ExecutorService io=java.util.concurrent.Executors.newSingleThreadExecutor();
    private int generation,observed=-1;
    private long opened,closing;
    private boolean reading,heard,menuRejected;
    private JournalPlayback.Choice chosen;
    private int seek;
    private final Runnable probe=this::probeJournal;
    private void disarm(){
        generation++;observed=-1;ui.removeCallbacks(probe);
    }
    private boolean validJournal(){
        App a=App.self;
        return !leaving&&JournalPolicy.fresh(opened,SystemClock.elapsedRealtime(),observed,window,
            JournalPlayback.available(a),unlocked(),a.busy||a.attached||a.call());
    }
    // FIX: sample quickly during the first frames only. Keep the three-second deadline.
    private void retryJournal(){
        if(validJournal())ui.postDelayed(probe,SystemClock.elapsedRealtime()-opened<500?55:160);
    }
    private void probeJournal(){
        if(!validJournal())return;
        boolean sound=playing();
        heard|=sound;
        boolean menu=!menuRejected&&JournalPolicy.quiet(SystemClock.elapsedRealtime()-opened,JournalPlayback.list(this),heard,sound);
        if(reading||(!menu&&(!sound||!JournalPlayback.opted(this)))){retryJournal();return;}
        int key=generation;
        reading=true;
        io.execute(()->{
            JournalPlayback.Choice result=null;
            try{result=JournalPlayback.read(App.self,menu);}
            catch(Exception|LinkageError ignored){JournalPlayback.status="unavailable";}
            final JournalPlayback.Choice choice=result;
            ui.post(()->{
                reading=false;
                if(key!=generation||!validJournal())return;
                if(choice==null){
                    // FIX: Play requests a result even before Huawei has a playing audio session.
                    // Never retry it as a menu. Wait for actual sound within the original deadline.
                    if(menu){
                        if(!JournalPlayback.opted(this)){disarm();return;}
                        menuRejected=true;
                    }
                    retryJournal();return;
                }
                chosen=choice;closeAndOpen();
                if(!leaving){JournalPlayback.status="navigation-"+phase;chosen=null;retryJournal();}
            });
        });
    }
    private final Runnable open=this::openAfterClose;
    private String phase="waiting";
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        out.println("PuraButton stage="+phase+" shown="+(button!=null)+" journal="+JournalPlayback.status);
    }
    private long expires;
    private final Runnable check=this::update;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(leaving)return;
        if(e.getPackageName()==null||!PKG.contentEquals(e.getPackageName())){disarm();hide();return;}
        if(e.getWindowId()<0)return;
        if(e.getWindowId()!=window){disarm();hide();}
        window=e.getWindowId();
        if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                &&"com.android.soundrecorder.RecordListActivity".equals(e.getClassName())
                &&(JournalPlayback.opted(this)||JournalPlayback.list(this))&&unlocked()){
            if(observed==window&&validJournal())return;
            disarm();heard=false;menuRejected=false;observed=window;opened=SystemClock.elapsedRealtime();
            JournalPlayback.status="window";ui.post(probe);
        }
        phase="event";
        if(button==null&&!ui.hasCallbacks(check)){
            expires=SystemClock.uptimeMillis()+2400;
            ui.postDelayed(check,420);
        }
    }
    private boolean unlocked(){
        return getSystemService(PowerManager.class).isInteractive()
            &&!getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private boolean playing(){return getSystemService(AudioManager.class).isMusicActive();}
    private boolean eligible(java.util.List<AccessibilityNodeInfo> arrows){
        active=-1;
        try{
            phase="locked";
            if(!unlocked())return false;
            phase="playback";
            if(chosen==null||chosen.file==null?playing():!playing())return false;
            phase="window";
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root==null||root.getPackageName()==null||!PKG.contentEquals(root.getPackageName()))return false;
            active=root.getWindowId();
            if(active<0||(shown>=0&&active!=shown))return false;
            // FIX: EMUI uses the same android:id/list on the list and the scrollbar.
            // Walk only structural IDs. Do not query row text or visit any list items.
            java.util.ArrayDeque<AccessibilityNodeInfo> q=new java.util.ArrayDeque<>();
            q.add(root);
            boolean folder=false,list=false,empty=true;
            int visited=0;
            while(!q.isEmpty()&&visited++<90){
                AccessibilityNodeInfo node=q.remove();
                String id=node.getViewIdResourceName();
                if(arrows!=null&&(PKG+":id/toolbar").equals(id)&&node.isVisibleToUser()){
                    // FIX: use only the leading navigation ImageButton, never a menu item or global Back.
                    AccessibilityNodeInfo first=node.getChildCount()>0?node.getChild(0):null;
                    if(first!=null&&first.getWindowId()==active&&first.isVisibleToUser()&&first.isClickable()
                        &&first.isEnabled()&&PKG.equals(first.getPackageName())
                        &&"android.widget.ImageButton".equals(first.getClassName())){
                        Rect bar=new Rect(),box=new Rect();
                        node.getBoundsInScreen(bar);first.getBoundsInScreen(box);
                        if(!box.isEmpty()&&bar.contains(box)&&box.right<=bar.left+bar.width()/3)arrows.add(first);
                    }
                }
                if(FOLDER.equals(id)&&node.isVisibleToUser())folder=true;
                if("android:id/list".equals(id)&&node.isVisibleToUser()){
                    if(node.getClassName()!=null&&node.getClassName().toString().endsWith("ListView")){
                        list=true;
                        AccessibilityNodeInfo.CollectionInfo info=node.getCollectionInfo();
                        int count=node.getChildCount(),visible=0;
                        if(count==1){
                            AccessibilityNodeInfo child=node.getChild(0);
                            if(child!=null&&child.isVisibleToUser()){
                                android.graphics.Rect bounds=new android.graphics.Rect();
                                child.getBoundsInScreen(bounds);
                                if(!bounds.isEmpty())visible=1;
                            }
                        }
                        if(!PhonePolicy.empty(node.isScrollable(),count,info==null?0:info.getRowCount(),visible))empty=false;
                    }
                    continue;
                }
                for(int i=0;i<node.getChildCount()&&q.size()<90;i++){
                    AccessibilityNodeInfo child=node.getChild(i);if(child!=null&&child.isVisibleToUser())q.add(child);
                }
            }
            if(!q.isEmpty()){phase="incomplete";return false;}
            phase=!folder?"folder":!list?"list":!empty?"populated":"ready";
            return PhonePolicy.offer(true,folder,list,empty,false);
        }catch(RuntimeException ignored){phase="unavailable";return false;}
    }
    // FIX: leaving RecordListActivity in recents makes the next journal Play immediately finish.
    private void closeAndOpen(){
        if(leaving||(chosen==null&&button==null))return;
        java.util.ArrayList<AccessibilityNodeInfo> arrows=new java.util.ArrayList<>();
        try{
            boolean safe=eligible(arrows);
            if(chosen!=null){
                if(!safe||!validJournal()||active!=observed||arrows.size()!=1)return;
                if(chosen.file==null){
                    if(!JournalPolicy.quiet(SystemClock.elapsedRealtime()-opened,JournalPlayback.list(this),heard,playing()))return;
                }else if(!JournalPlayback.opted(this)||!playing())return;
                long delta=SystemClock.elapsedRealtime()-chosen.sampled;
                if(delta<0||delta>1000)return;
                seek=chosen.offset+(int)delta;
            }else if(!PhonePolicy.close(safe,leaving,playing(),shown,active,arrows.size())){
                if(safe)unavailable("navigation");
                return;
            }
            AccessibilityNodeInfo arrow=arrows.get(0);
            disarm();leaving=true;attempts=0;
            hide();
            if(!arrow.performAction(AccessibilityNodeInfo.ACTION_CLICK)){unavailable("declined");return;}
            phase="closing";closing=SystemClock.elapsedRealtime();
            ui.postDelayed(open,chosen==null?160:16);
        }catch(RuntimeException ignored){unavailable("blocked");}
    }
    private void openAfterClose(){
        if(!leaving)return;
        try{
            if(!unlocked()||(chosen==null&&playing())||(chosen!=null&&!JournalPlayback.available(App.self))){cancel();return;}
            AccessibilityNodeInfo next=getRootInActiveWindow();
            if(next==null||next.getPackageName()==null||next.getWindowId()==active||PKG.equals(next.getPackageName())){
                if(++attempts<22){ui.postDelayed(open,attempts<6?16:45);return;}
                unavailable("still-open");return;
            }
            Intent intent;
            if(chosen!=null){
                if(!JournalPlayback.CONTACTS.contentEquals(next.getPackageName())){cancel();phase="wrong-return";return;}
                if(chosen.file==null&&playing()){cancel();return;}
                // FIX: let the native player release audio on a slow first launch. Recheck the window every time.
                if(playing()&&JournalPolicy.awaitStop(closing,SystemClock.elapsedRealtime())){ui.postDelayed(open,40);return;}
                if(playing()){unavailable("still-playing");return;}
                intent=chosen.file==null?Player.journalList(this):Player.fromJournal(this,chosen.file,chosen.hash,seek);
                chosen=null;
            }else intent=new Intent(this,Player.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // FIX: suppress only this transition. Never change device-wide animation settings.
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(intent,android.app.ActivityOptions.makeCustomAnimation(this,0,0).toBundle());
            phase="opened";leaving=false;
        }catch(RuntimeException ignored){unavailable("open-failed");}
    }
    private void unavailable(String why){
        phase=why;cancel();
        App.self.notice(UiText.t("Переход недоступен. Найди запись на главном экране Pura"));
    }
    private void update(){
        if(leaving)return;
        if(!eligible(null)){
            if(button==null&&SystemClock.uptimeMillis()<expires)ui.postDelayed(check,350);
            else hide();
            return;
        }
        // FIX: keep the manual shortcut out of view during a pending automatic transition.
        if(observed==window&&JournalPlayback.list(this)&&validJournal()){
            ui.postDelayed(check,120);return;
        }
        if(button==null){
            try{
                shown=active;
                button=new Button(this);
                button.setAllCaps(false);button.setText(UiText.t("Закрыть и открыть в Pura"));button.setTextSize(16);
                button.setMinHeight(dp(50));button.setPadding(dp(22),dp(10),dp(22),dp(10));
                GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(dp(28));
                shape.setColor(color("action"));button.setTextColor(color("on_action"));
                button.setBackground(shape);
                button.setOnClickListener(v->closeAndOpen());
                WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
                p.gravity=Gravity.CENTER;
                getSystemService(WindowManager.class).addView(button,p);
            }catch(RuntimeException denied){phase="overlay-"+denied.getClass().getSimpleName();hide();return;}
        }
        // Package filters exclude transitions to other apps. Verify visibility while shown.
        ui.postDelayed(check,350);
    }
    private int color(String name){return getColor(getResources().getIdentifier(name,"color",getPackageName()));}
    private void hide(){
        ui.removeCallbacks(check);
        if(button!=null)try{getSystemService(WindowManager.class).removeViewImmediate(button);}
            catch(RuntimeException ignored){}
        button=null;shown=-1;
    }
    private void cancel(){disarm();chosen=null;leaving=false;window=-1;ui.removeCallbacks(open);hide();}
    @Override public void onInterrupt(){cancel();}
    @Override public boolean onUnbind(Intent intent){connected=false;cancel();return super.onUnbind(intent);}
    @Override public void onDestroy(){connected=false;cancel();io.shutdownNow();super.onDestroy();}
}
