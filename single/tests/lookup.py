# // TEST: assemble a separate test-only APK, with a temporary key, on the read-only PuraSingle AVD.
import os,subprocess as sp,sys,tempfile,time,zipfile
from pathlib import Path
src=Path(__file__).resolve().parents[1]
sdk=Path(sys.argv[1])
bt=sdk/'build-tools'/'35.0.0'
jar=sdk/'platforms'/'android-35'/'android.jar'
pkg='local.pura.lookup.test'
def run(*a):
    return sp.check_output(list(map(str,a)),timeout=60).decode('utf-8','replace')
port=sys.argv[2] if len(sys.argv)>2 else '5582'
if port not in ('5582','5584'):raise RuntimeError('Test AVD required')
def adb(*a):return run('adb','-s','emulator-'+port,*a)
def check():
    if (adb('emu','avd','name').splitlines()[0]!='PuraSingle'
        or adb('shell','getprop ro.boot.qemu').strip()!='1'
        or adb('shell','getprop ro.hardware').strip()!='ranchu'):
        raise RuntimeError('Test AVD required')
check()
with tempfile.TemporaryDirectory() as d:
    w=Path(d)
    m=w/'AndroidManifest.xml'
    m.write_text(f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}">
    <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="35"/>
    <uses-permission android:name="android.permission.READ_CONTACTS"/>
    <uses-permission android:name="android.permission.WRITE_CONTACTS"/>
    <application android:name="local.pura.App" android:allowBackup="false">
    <activity android:name="local.pura.LookupTest" android:exported="true"/>
    </application></manifest>""")
    # // TEST: simulate the SIM audio mode and check delay measurements in a temporary test copy.
    code=(src/'src'/'App.java').read_text(encoding='utf-8')
    start=code.index('    public boolean call(){')
    end=code.index('\n    }',start)+6
    probe="""    public volatile boolean testCall;
    public boolean call(){return testCall;}
    public boolean timerDelay(){
        // TEST: current launch details and existing timer diagnostics must survive in the same report.
        String method=Diagnostics.launch("wifi-nohup").text();
        String report=journal.report("ready",method);
        return report.contains(method)&&report.contains(UiText.t(" мс"))&&!journal.report("offline","").contains(method)&&journal.events().stream()
            .anyMatch(x->x.event==Diagnostics.Event.TIMER_DELAY&&x.duration>=3150);
    }
    public boolean controlGap(){
        return journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.CONTROL_GAP&&x.duration>=1100);
    }
    public boolean timerTimeout(){
        return journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.TIMER_TIMEOUT&&x.duration>=8000);
    }
    public boolean heartbeatStop(){
        return journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.HEARTBEAT_STOP);
    }
    public boolean guardReport(){
        return journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.GUARD_KEPT&&x.duration==9100)
            &&journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.WORKER_WAIT&&x.duration>=1100)
            &&journal.events().stream().anyMatch(x->x.event==Diagnostics.Event.RECORDED_MS&&x.duration==13500);
    }"""
    (w/'App.java').write_text(code[:start]+probe+code[end:],encoding='utf-8')
    # // TEST: synthetic Huawei only in this test APK. The fake Binder has no access to the settings provider.
    sync=(src/'src'/'HuaweiSync.java').read_text(encoding='utf-8')
    (w/'HuaweiSync.java').write_text(sync.replace('Build.MANUFACTURER','"HUAWEI"'),encoding='utf-8')
    java=[src/'src'/f'{c}.java' for c in ('RecordingRules','Session','Diagnostics','ServiceJournal')]
    java+=[w/'HuaweiSync.java']
    java+=[src.parent/'src'/f'{c}.java' for c in ('UiText','Tracks','Logic','PhonePolicy','HuaweiStatus','ContactNames','CatalogStore','Catalog','RecorderServer','Conference')]
    # // TEST: synthetic call/lookup harness has no network or system settings access.
    (w/'WifiRecovery.java').write_text('package local.pura; final class WifiRecovery {static void recoverPending(App a){} static void disable(App a){} static void schedule(App a,int n){}}')
    (w/'JournalPlayback.java').write_text('package local.pura; final class JournalPlayback {static long[] conferenceWindows(){return new long[0];}}')
    java+=[w/'JournalPlayback.java',w/'WifiRecovery.java',w/'App.java',src/'tests'/'DialerTest.java']
    run('javac','--release','11','-encoding','UTF-8','-d',w,'-cp',jar,*java,src/'tests'/'LookupTest.java')
    run(bt/'d8.bat','--min-api','33','--lib',jar,'--output',w,*w.rglob('*.class'))
    apk=w/'test.apk'
    run(bt/'aapt2.exe','link','-I',jar,'--manifest',m,'-o',apk)
    with zipfile.ZipFile(apk,'a') as z:z.write(w/'classes.dex','classes.dex')
    run('keytool','-genkeypair','-alias','test','-dname','CN=Test','-keyalg','RSA','-validity','1','-keystore',w/'test.p12','-storepass','test-only')
    run(bt/'apksigner.bat','sign','--ks',w/'test.p12','--ks-pass','pass:test-only',apk)
    check()
    adb('install','--no-incremental','-g',apk)
    try:
        adb('shell','am','start','-W','-n',pkg+'/local.pura.LookupTest')
        for _ in range(150):
            time.sleep(.5)
            state=next((x for x in adb('shell','dumpsys activity top').splitlines() if 'PuraLookupTest' in x),'')
            if 'PASS' in state:
                print('PASS: offline, busy, failure, restored Huawei summary, external edit, locale and read-only report')
                print('PASS: independent worker, 9.1s late timer first, binder latency, manual stop, duration report')
                print('PASS: original 8, +7 and hidden caller retained, contact lookup, rename, hidden, selection, late start, cancel, timer recovery at 7s, indicator, stop, 3150ms timer stall, continued recording, delay report, manual stop and hangup while blocked, 8 s deadline, separate control delay')
                break
            if 'FAIL' in state:raise AssertionError(state)
        else:raise AssertionError('No lookup result')
    finally:
        check()
        adb('uninstall',pkg)
