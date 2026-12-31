# // TEST: exercise the signed APK's fixed-key adapter in an isolated Android 16 AVD only.
# No Huawei firmware or physical device is simulated. Never touch an existing setting.
from pathlib import Path
import hashlib, os, subprocess as sp, tempfile, uuid

root=Path(__file__).resolve().parents[2]
sdk=Path(os.environ['ANDROID_SDK_ROOT'])
jar=sdk/'platforms/android-35/android.jar'
apk=root/'work/Pura-2.1.1-2112.apk'
serial='emulator-5586'
def run(*a):
    return sp.check_output(list(map(str,a)),timeout=45).decode('utf-8','replace').strip()
def adb(*a):return run('adb','-s',serial,*a)
def shell(cmd):return adb('shell',cmd)
def guard():
    if not __debug__:raise RuntimeError('Assertions required')
    run('powershell.exe','-NoProfile','-NonInteractive','-Command',r"""$q=Get-CimInstance Win32_Process | Where-Object {
        $_.Name -like 'qemu-system*' -and $_.CommandLine -match 'PuraBoot36' -and
        $_.CommandLine -match '\-read-only' -and $_.CommandLine -match '\-port 5586\b'
    };if(!$q){exit 1}""")
    assert adb('emu','avd','name').splitlines()[0]=='PuraBoot36'
    assert shell('getprop ro.boot.qemu;getprop ro.hardware;getprop ro.build.version.sdk;id -u').split()==['1','ranchu','36','2000']
    assert shell('settings --user 0 get secure enable_record_auto_key')=='null'
    assert shell('content query --user 0 --uri content://settings/secure/enable_record_auto_key --projection name')=='No result found.'
    assert shell('p=$(pm path com.huawei.phone.recorder | cut -d: -f2); sha256sum "$p"').split()[0]==hashlib.sha256(apk.read_bytes()).hexdigest()

guard()
with tempfile.TemporaryDirectory() as w:
    w=Path(w)
    test=w/'Probe.java'
    test.write_text("""package local.pura;
public class Probe {
    public static void main(String[] args) throws Exception {
        if(!"ranchu".equals(android.os.Build.HARDWARE)||android.os.Process.myUid()!=2000||
            android.os.Build.VERSION.SDK_INT!=36)throw new AssertionError();
        android.os.Looper.prepareMainLooper();
        java.lang.reflect.Field field=PhoneBridge.class.getDeclaredField("SETTING");
        field.setAccessible(true);
        HuaweiStatus.Access access=(HuaweiStatus.Access)field.get(null);
        check(access,-1,1,"MISSING");
        check(access,HuaweiStatus.ABSENT,1,"CREATED");
        check(access,1,1,"UNCHANGED");
        check(access,1,0,"UPDATED");
        check(access,1,HuaweiStatus.ABSENT,"EXTERNAL");
        check(access,0,HuaweiStatus.ABSENT,"REMOVED");
        check(access,-1,1,"MISSING");
        System.out.println("PASS: verified Android 16 provider round trip");
    }
    static void check(HuaweiStatus.Access a,int old,int next,String wanted){
        HuaweiStatus s=HuaweiStatus.update(a,old,next);
        System.out.println(s.result.name());
        if(!s.result.name().equals(wanted))throw new AssertionError(wanted);
    }
}""",encoding='utf-8')
    classes=max((root/'work').glob('single-*/out'),key=lambda f:f.stat().st_mtime)
    run('javac','--release','11','-cp',str(classes)+os.pathsep+str(jar),'-d',w,test)
    run(sdk/'build-tools/35.0.0/d8.bat','--min-api','33','--lib',jar,'--classpath',classes,
        '--output',w,w/'local/pura/Probe.class')
    temp='/data/local/tmp/pura-test-'+uuid.uuid4().hex+'.dex'
    guard()
    adb('push',w/'classes.dex',temp)
    try:
        result=shell('p=$(pm path com.huawei.phone.recorder | cut -d: -f2); chmod 400 '+temp+
                     '; CLASSPATH='+temp+':"$p" app_process /system/bin local.pura.Probe')
        print(result)
        assert 'PASS:' in result
        guard()
    finally:
        adb('shell','rm',temp)
