# // TEST: check the shipped DEX and manifest, not just Java source.
from pathlib import Path
import sys, subprocess, zipfile, xml.etree.ElementTree as ET
p=Path(__file__).resolve().parents[1]
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse(p/'AndroidManifest.xml').getroot()
app=m.find('application')
assert not m.findall('uses-permission') and not m.findall('queries')
assert m.get('package')=='com.huawei.phone.recorder' and m.get(a+'versionCode')=='1300' and m.get(a+'versionName')=='1.3.0'
assert app.get(a+'allowBackup')=='false'
assert len(app.findall('provider'))==1
assert app.find('provider').get(a+'permission')=='android.permission.INTERACT_ACROSS_USERS_FULL'
assert app.find('service').get(a+'permission')=='android.permission.MODIFY_PHONE_STATE'
assert not any(x.get(a+'exported')=='true' and x.get(a+'name')!='local.pura.Home' and not x.get(a+'permission') for x in app)
assert app.find("activity[@"+a+"name='local.pura.Player']").get(a+'exported')=='false'
src='\n'.join(f.read_text(encoding="utf-8") for f in (p/'src').glob('*.java'))
for bad in ('Runtime.getRuntime','ProcessBuilder','adb_wifi_enabled','Settings.Global.put','AutoStart.send','MANAGE_DEBUGGING','setGlobalSetting','AudioRecord','startForegroundService'):
    assert bad not in src,bad
assert 'Binder.getCallingUid()' in src and 'linkToDeath' in src and 'pingBinder()' in src
if len(sys.argv)>1:
    path=sys.argv[1]
    with zipfile.ZipFile(path) as z:
        assert not z.testzip()
        assert not any(t.lower().endswith(('.apk','.jks','.p12','.m4a','.wav')) for t in z.namelist())
        dex=z.read("classes.dex")
        for t in (b'local/pura/SingleServer;',b'local/pura/AudioWorker;',b'local/pura/Player;',b'com/android/phone/recorder/RecorderServer;',b'moe/shizuku/server/IShizukuServiceConnection;'):
            assert t in dex,t
        assert b'moe.shizuku.privileged.api' not in dex
    xml=subprocess.check_output([sys.argv[2],'dump','xmltree',path,'AndroidManifest.xml']).decode('utf-8','replace')
    assert all(t not in xml for t in ('uses-permission','sharedUserId','android:debuggable','ShizukuProvider'))
    # // TEST: the new binder answer must be compiled into this exact APK.
    assert b'autoRecord' in dex and b'auto_all' in dex
    assert '0x514' in xml and '1.3.0' in xml
    assert xml.count('E: provider')==1 and xml.count('E: service')==1
print('PASS: standalone manifest, narrow bridge, no network/manager, private player')
