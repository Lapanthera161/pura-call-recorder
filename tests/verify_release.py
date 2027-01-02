# // TEST: the boot check is diagnostic, local, bounded and never starts audio capture.
from pathlib import Path
import xml.etree.ElementTree as ET
p=Path(__file__).resolve().parents[1]
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse(p/'AndroidManifest.xml').getroot()
app=m.find('application')
assert m.get(a+'versionCode')=='1000' and m.get(a+'versionName')=='1.0.0','release absent'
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
for t in ('Startup.retry','BOOT_COUNT','isBinderAlive','Setup.step','BOOT_COMPLETED','jobFinished'):
    assert t in b,t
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

# // TEST: both guides and the project index must lead to the same terms.
terms = p / 'LICENSE'
assert terms.is_file(), 'Missing license for Pura and Pura Start'
for page in ('README.md', 'README.en.md', 'VERSIONS.md'):
    assert '](LICENSE)' in (p / page).read_text(encoding='utf-8'), page
ru, en = terms.read_text(encoding='utf-8').split('ENGLISH\n')
for section, free, consent in ((ru, 'бесплатно', 'предварительное письменное согласие'),
                               (en, 'free of charge', 'prior written consent')):
    for item in ('Pura Call Recorder', 'Pura Start', 'La_panthera', free, consent,
                 'https://github.com/Lapanthera161/pura-call-recorder/issues',
                 'GitHub', 'LGPL-3.0', 'SPAKE2', 'v2.1.1'):
        assert item in section, item
print('PASS: RU/EN license, consent, component notices and documentation links')
