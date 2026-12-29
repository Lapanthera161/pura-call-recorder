# // TEST: installation is confined to the disposable AVD. Uses synthetic silence only.
from pathlib import Path
import tempfile,subprocess,sys,zipfile,time,re
if not __debug__:raise RuntimeError('Assertions required')
sdk=Path(sys.argv[1])
bt=sdk/'build-tools'/'35.0.0'
jar=sdk/'platforms'/'android-35'/'android.jar'
def run(*a):return subprocess.check_output(list(map(str,a)),timeout=60).decode('utf-8','replace')
def adb(*a):return run('adb','-s','emulator-5582',*a)
def shell(c):return adb('shell',c)
assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
assert shell('getprop ro.boot.qemu').strip()=='1' and shell('getprop ro.hardware').strip()=='ranchu'
contacts='com.huawei.contacts'
recorder='com.huawei.soundrecorder'
app='com.huawei.phone.recorder'
assert 'versionCode=1903 ' in shell('dumpsys package '+app)
def install(folder,pkg,cls,code):
 assert not shell('pm path '+pkg+' || true').strip()
 d=folder/pkg;d.mkdir()
 src=d/(cls.split('.')[-1]+'.java')
 src.write_text(code,encoding='utf8')
 m=d/'AndroidManifest.xml'
 m.write_text(f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}">
 <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35"/>
 <uses-permission android:name="android.permission.READ_MEDIA_AUDIO"/>
 <application android:allowBackup="false" android:theme="@android:style/Theme.Material.Light.NoActionBar">
 <activity android:name="{cls}" android:exported="true"/></application></manifest>""")
 apk=d/'test.apk'
 assets=[]
 if pkg==recorder:
    res=d/'res'/'values';res.mkdir(parents=True)
    (res/'ids.xml').write_text('<resources><item name="toolbar" type="id"/><item name="call_record_list_fragment_id" type="id"/></resources>')
    run(bt/'aapt2.exe','compile','--dir',d/'res','-o',d/'res.zip')
    assets=[d/'res.zip']
 run('javac','--release','11','-encoding','UTF-8','-d',d,'-cp',jar,src)
 run(bt/'d8.bat','--min-api','33','--lib',jar,'--output',d,*d.rglob('*.class'))
 run(bt/'aapt2.exe','link','-I',jar,'--manifest',m,'-o',apk,*assets)
 with zipfile.ZipFile(apk,'a') as z:z.write(d/'classes.dex','classes.dex')
 run(bt/'apksigner.bat','sign','--ks',folder/'test.p12','--ks-pass','pass:test-only',apk)
 assert 'Success' in adb('install','--no-incremental','-g',apk)
dial="""package com.android.contacts.activities;
import android.app.*;
import android.content.*;
import android.widget.*;
public class DialtactsActivity extends Activity {
 // TEST: reproduce a different app reporting PLAYING without an audio track.
 android.media.session.MediaSession stale;
 public void onDestroy(){if(stale!=null)stale.release();super.onDestroy();}
 public void onCreate(android.os.Bundle b){
  super.onCreate(b);
  stale=new android.media.session.MediaSession(this,"NoAudio");
  stale.setActive(true);
  stale.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3,0,1f,android.os.SystemClock.elapsedRealtime()).build());
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);setContentView(box);
  for(int n=0;n<5;n++){
   final int id=n;
   Button btn=new Button(this);btn.setText("Fixture "+n);
   btn.setOnClickListener(v->{
    Intent target=new Intent().setClassName("com.huawei.soundrecorder","com.android.soundrecorder.RecordListActivity").putExtra("which",id);
    // TEST: requestCode=103 marks a Play from Contacts even while its recording is still loading.
    if(id==4)startActivityForResult(target,103);else startActivity(target);
   });
   box.addView(btn,-1,240);
  }
 }
}"""
player="""package com.android.soundrecorder;
import android.app.*;
import android.media.*;
import android.media.session.*;
import android.widget.*;
import android.os.*;
public class RecordListActivity extends Activity {
 MediaPlayer player,other;
 MediaSession media;
 int id(String s){return getResources().getIdentifier(s,"id",getPackageName());}
 public void onCreate(Bundle b){
  super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);setContentView(root);
  LinearLayout bar=new LinearLayout(this);bar.setId(id("toolbar"));root.addView(bar,-1,180);
  ImageButton back=new ImageButton(this);back.setOnClickListener(v->finish());bar.addView(back,140,150);
  LinearLayout box=new LinearLayout(this);box.setId(id("call_record_list_fragment_id"));root.addView(box,-1,-1);
  ListView rows=new ListView(this);rows.setId(android.R.id.list);box.addView(rows,-1,-1);
  int which=getIntent().getIntExtra("which",0);
  if(which==4){
   new Handler(Looper.getMainLooper()).postDelayed(()->{if(!isFinishing()&&!isDestroyed())begin(2);},1050);
  }else if(which>=1&&which<=3)begin(which);
 }
 void begin(int which){
  try {
   if(which==3){
    which=1;
    other=new MediaPlayer();
    other.setDataSource("/storage/emulated/0/Sounds/CallRecord/12345_20261221123100.m4a");
    other.prepare();other.start();
   }
   player=new MediaPlayer();
   player.setDataSource("/storage/emulated/0/Sounds/CallRecord/12345_20261221123"+which+"00.m4a");
   player.prepare();
   media=new MediaSession(this,"SilentFixture");media.setActive(true);player.start();
   media.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING,0,1f,SystemClock.elapsedRealtime()).build());
  }catch(Exception e){throw new IllegalStateException(e);}
 }
 public void onDestroy(){
  // TEST: a slow native teardown must not lose the selection or start overlapping audio.
  if(player!=null){
   if(getIntent().getIntExtra("which",0)==1)
    new Handler(Looper.getMainLooper()).postDelayed(()->player.release(),490);
   else player.release();
  }
  if(other!=null)other.release();
  if(media!=null)media.release();
  super.onDestroy();
 }
}"""
def fixtures():
 with tempfile.TemporaryDirectory() as d:
  folder=Path(d)
  run('keytool','-genkeypair','-alias','test','-dname','CN=Test','-keyalg','RSA','-validity','1','-keystore',folder/'test.p12','-storepass','test-only')
  install(folder,contacts,'com.android.contacts.activities.DialtactsActivity',dial)
  install(folder,recorder,'com.android.soundrecorder.RecordListActivity',player)
def launch():
 shell('am start -W -n com.huawei.contacts/com.android.contacts.activities.DialtactsActivity')
 time.sleep(.6)
def press(n):
 shell('input tap 440 '+str(200+240*n))

def check():
 print(shell('dumpsys activity service com.huawei.phone.recorder/local.pura.RecorderButton |grep PuraButton; dumpsys activity com.huawei.phone.recorder/local.pura.Player |grep Pura100 || true'))
def top():return shell('dumpsys activity activities |grep topResumedActivity |head -1')
def verify(n,delayed=False):
    assert contacts+'/' in top(),top()
    press(4 if delayed else n)
    for i in range(12):
        time.sleep(.28)
        if app+'/local.pura.Player' not in top():continue
        row=shell('dumpsys activity '+app+'/local.pura.Player |grep Pura100 || true')
        if 'items=2' in row and 'playing=true' in row and 'duration='+str(9+3*n) in row:break
    else:
        check()
        raise AssertionError('no active player for fixture '+str(n))
    assert 'items=2' in row and 'ready=true' in row
    assert recorder+'/' not in shell('dumpsys activity activities |grep "Hist " || true')
    print("PASS",n,row.strip())
    shell('input keyevent BACK')
    time.sleep(.55)
    assert contacts+'/' in top(),top()

# // TEST: use only a clean single-use PuraSingle AVD, without contacts, recordings or accessibility services.
assert not shell("ls -A /sdcard/Sounds/CallRecord 2>/dev/null || true").strip()
assert shell('settings get secure enabled_accessibility_services').strip()=='null'
assert 'live=true' in shell('dumpsys activity '+app+'/local.pura.Home'), 'run emulator.py first'
fixtures()
from pathlib import Path
src=Path("single/tests/catalog_emulator.py").resolve()
exec(src.read_text('utf8').split('with tempfile.TemporaryDirectory()')[0].replace('def launch():','def launchPura():'))
assert shell('getprop ro.hardware').strip()=='ranchu'
assert 'versionCode=1903 ' in shell('dumpsys package '+pkg)
assert not shell('ls -A '+folder+' 2>/dev/null || true').strip()
shell('mkdir -p '+folder)
with tempfile.TemporaryDirectory() as d:
 for i in [1,2]:
    tone=Path(d)/'tone.m4a'
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-y','-f','lavfi','-i','anullsrc=r=16000:cl=mono','-t',str(9+3*i),'-c:a','aac',str(tone)],check=True)
    name='12345_20261221123'+str(i)+'00.m4a'
    adb('push',str(tone),folder+'/'+name)
# // TEST: previous settings tests may have left a nested screen above Home.
shell("am start -W --activity-clear-top -n "+app+"/local.pura.Home")
time.sleep(.8)
for label in ['Мои записи','Выбрать CallRecord','Только чтение','Use this folder','Allow']:
 tap(label)
time.sleep(.6)
assert 'items=2' in shell('dumpsys activity '+pkg+'/local.pura.Player')
shell('input keyevent BACK')
time.sleep(.5)
tap("Настройки")
# // TEST: both transitions work from a common settings page with the same service.
tap('Переходы из вызовов')
tap('Плеер из журнала вызовов')
tap('Список из меню «Вызовы»')
assert [x.get("checked") for x in ui() if x.get("class")=="android.widget.Switch"]==["true","true"]
shell("input keyevent BACK")
time.sleep(.6)
print("PASS: synthetic originals and opt-in")
shell('input keyevent BACK')
try:
 shell('settings put secure enabled_accessibility_services com.huawei.phone.recorder/local.pura.RecorderButton')
 time.sleep(2)
 assert 'PuraButton' in shell('dumpsys activity service com.huawei.phone.recorder/local.pura.RecorderButton')
 launch()
 for n in [1,2,1]:verify(n)
 press(0)
 time.sleep(2.6)
 assert app+'/local.pura.Player' in top(),top()
 row=shell('dumpsys activity '+app+'/local.pura.Player |grep Pura100')
 assert 'items=2 ready=false playing=false' in row,row
 print("PASS: menu opens list without sound or expanded row")
 shell("input keyevent BACK")
 time.sleep(.6)
 verify(2)
 verify(2,delayed=True)
 print('PASS: delayed playback resolves to the requested recording')
 assert 'NoAudio' in shell("dumpsys media_session")
 press(3)
 time.sleep(3.6)
 assert recorder+'/' in top(),top()
 assert 'playing=true' not in shell('dumpsys activity '+app+'/local.pura.Player |grep Pura100 || true')
 shell('input keyevent BACK')
 print('PASS: stale PLAYING tolerated, two active media tracks leave native player untouched')
finally:
 shell('settings delete secure enabled_accessibility_services')
 # This AVD is read-only and must be discarded after the test. No real phone or main user.
