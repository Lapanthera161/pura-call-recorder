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

// FIX: opt-in, Huawei recorder events only. No UI text or gestures. One scoped click only on request.
public final class RecorderButton extends AccessibilityService {
    private static final String PKG="com.huawei.soundrecorder";
    private static final String FOLDER=PKG+":id/call_record_list_fragment_id";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private Button button;
    private int window=-1,shown=-1,active=-1;
    private boolean leaving;
    private int attempts;
    private final Runnable open=this::openAfterClose;
    private String phase="waiting";
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        out.println("PuraButton stage="+phase+" shown="+(button!=null));
    }
    private long expires;
    private final Runnable check=this::update;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(leaving)return;
        if(e.getPackageName()==null||!PKG.contentEquals(e.getPackageName())){hide();return;}
        if(e.getWindowId()!=window&&e.getWindowId()>=0)hide();
        window=e.getWindowId();phase="event";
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
            if(playing())return false;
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
        if(leaving||button==null)return;
        java.util.ArrayList<AccessibilityNodeInfo> arrows=new java.util.ArrayList<>();
        try{
            boolean safe=eligible(arrows);
            if(!PhonePolicy.close(safe,leaving,playing(),shown,active,arrows.size())){
                if(safe)unavailable("navigation");
                return;
            }
            AccessibilityNodeInfo arrow=arrows.get(0);
            leaving=true;attempts=0;
            hide();
            if(!arrow.performAction(AccessibilityNodeInfo.ACTION_CLICK)){unavailable("declined");return;}
            phase="closing";
            ui.postDelayed(open,220);
        }catch(RuntimeException ignored){unavailable("blocked");}
    }
    private void openAfterClose(){
        if(!leaving)return;
        try{
            if(!unlocked()||playing()){cancel();return;}
            AccessibilityNodeInfo next=getRootInActiveWindow();
            if(next==null||next.getPackageName()==null||next.getWindowId()==active||PKG.equals(next.getPackageName())){
                if(++attempts<7){ui.postDelayed(open,100);return;}
                unavailable("still-open");return;
            }
            startActivity(new Intent(this,Player.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            phase="opened";leaving=false;
        }catch(RuntimeException ignored){unavailable("open-failed");}
    }
    private void unavailable(String why){
        phase=why;cancel();
        App.self.notice("Переход недоступен. Открой «Мои записи» в Pura");
    }
    private void update(){
        if(leaving)return;
        if(!eligible(null)){
            if(button==null&&SystemClock.uptimeMillis()<expires)ui.postDelayed(check,350);
            else hide();
            return;
        }
        if(button==null){
            try{
                shown=active;
                button=new Button(this);
                button.setAllCaps(false);button.setText("Закрыть и открыть в Pura");button.setTextSize(16);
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
        button=null;window=-1;shown=-1;
    }
    private void cancel(){leaving=false;ui.removeCallbacks(open);hide();}
    @Override public void onInterrupt(){cancel();}
    @Override public boolean onUnbind(Intent intent){cancel();return super.onUnbind(intent);}
    @Override public void onDestroy(){cancel();super.onDestroy();}
}
