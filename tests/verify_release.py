# // TEST: boot may request a trusted companion, never audio capture.
from pathlib import Path
import xml.etree.ElementTree as ET
p=Path(__file__).resolve().parents[1]
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse(p/'AndroidManifest.xml').getroot()
app=m.find('application')
assert m.get(a+'versionCode')=='1100' and m.get(a+'versionName')=='1.1.0','release absent'
assert app.get(a+'label')=='Pura Запись' and app.get(a+'icon')=='@mipmap/pura'
assert {e.get(a+'name') for e in m.findall('uses-permission')}=={'moe.shizuku.manager.permission.API_V23','android.permission.RECEIVE_BOOT_COMPLETED'}
assert len(app.findall('receiver'))==1
r=app.find('receiver')
assert r.get(a+'name')=='local.pura.BootCheck' and r.get(a+'exported')=='false'
assert [x.get(a+'name') for x in r.iter('action')]==['android.intent.action.BOOT_COMPLETED']
job=next(s for s in app.findall('service') if s.get(a+'name')=='local.pura.BootCheck$Probe')
assert job.get(a+'permission')=='android.permission.BIND_JOB_SERVICE'
b=(p/'src/BootCheck.java').read_text(encoding='utf-8')
for t in ('AudioRecord','startActivity','startForegroundService','AudioWorker','MediaRecorder','requestPermission','exec(','putInt(c.getContentResolver','setPeriodic','putGlobal'):
    assert t not in b,t
for t in ('Startup.more','Startup.request','BOOT_COUNT','isBinderAlive','Setup.step','BOOT_COMPLETED','jobFinished','AutoStart.send'):
    assert t in b,t
# // TEST: pin the recipient, keep the token out of logs, reject shell and network toggles.
auto=(p/'src/AutoStart.java').read_text(encoding='utf-8')
for t in ('AndroidKeyStore','AES/GCM/NoPadding','setComponent','ManualStartReceiver',
          'Setup.MANAGER+".START"','putExtra("auth"','trustedFork()','Startup.valid','sendBroadcast'):
    assert t in auto,t
for t in ('Log.', 'System.out','getPrimaryClip','Settings.Global.put','exec(','.STOP','startActivity','AudioRecord'):
    assert t not in auto,t
assert 'Setup.FORK.equals' in (p/'src/App.java').read_text(encoding='utf-8')
# // TEST: verify the source is gated on an active user-approved companion.
app_src=(p/'src/App.java').read_text(encoding="utf-8")
assert "trustedManager()" in app_src and "Shizuku.getUid()==2000" in app_src
assert "«Запуск при загрузке»" in (p/'src/Home.java').read_text(encoding='utf-8')
assert app.find('service').get(a+'permission')=='android.permission.MODIFY_PHONE_STATE'
assert app.find('provider').get(a+'permission')=='android.permission.INTERACT_ACROSS_USERS_FULL'
# // TEST: dark status bar glyphs on light surfaces, no test sample discovery.
for screen in ('Home','Player'):
    ui=(p/'src'/(screen+'.java')).read_text(encoding="utf-8")
    assert 'APPEARANCE_LIGHT_STATUS_BARS' in ui and 'setSystemBarsAppearance(darkIcons,darkIcons)' in ui,screen
home=(p/'src/Home.java').read_text(encoding="utf-8")
# // TEST: use the EMUI 16 settings path shown on the phone.
assert 'Настройки → Приложения → Диспетчер запуска' in home, 'EMUI path'
for obsolete in ('Прежние образцы','Samples.source','getFilesDir()','private MediaPlayer','samples(l)'):
    assert obsolete not in home,obsolete
assert not (p/'src/Samples.java').exists()
print("PASS: release identity, diagnostic boot check and companion policy")

# // TEST: keep the setup guide and the compatibility evidence in the public tree.
guide=(p/'README.md').read_text(encoding='utf-8')
checks=(p/'TEST.md').read_text(encoding='utf-8')
for item in ('Внутренняя память → Sounds → CallRecord', 'Диспетчер запуска',
             'Настроить доступ', 'CAPTURE_AUDIO_OUTPUT', 'android.uid.phone',
             'sharedUserId', 'Только зарядка', 'Последняя запись'):
    assert item in guide, 'missing setup or compatibility note: '+item
for build in ('16.0.0.141 (C185', '16.0.0.153 (C636', '16.0.0.139 (C636'):
    assert build in checks, 'missing firmware evidence: '+build
assert '[Результаты проверки прошивок](TEST.md#проверка-прошивок)' in guide
assert '## Проверка прошивок' in checks
print("PASS: installation, playback and firmware documentation")
