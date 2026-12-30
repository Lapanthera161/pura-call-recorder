# // TEST: packaging, consent, no arbitrary UI command, no public setup interface.
from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
src=root/'src'
a='{http://schemas.android.com/apk/res/android}'
app=ET.parse(root/'AndroidManifest.xml').getroot().find('application')
home=(src/'Home.java').read_text(encoding='utf-8')
assert '"Последняя запись"' not in home and '"Мои записи"' not in home and '"Настройки"' in home
for name in ['SettingsHub','WifiSetup','About']:
    x=app.find("activity[@"+a+"name='local.pura."+name+"']")
    assert x is not None and x.get(a+'exported')=='false'
r=app.find("receiver[@"+a+"name='local.pura.WifiRecovery$Boot']")
assert r.get(a+'exported')=='false'
assert {x.get(a+'name') for x in r.findall('intent-filter/action')}=={'android.intent.action.BOOT_COMPLETED','android.intent.action.MY_PACKAGE_REPLACED'}
job=app.find("service[@"+a+"name='local.pura.WifiRecovery$Job']")
assert job.get(a+'permission')=='android.permission.BIND_JOB_SERVICE'
hub=(src/'SettingsHub.java').read_text(encoding='utf-8')
assert all(x in hub for x in ['WifiSetup.class','RecordingSettings.class','Player.class','Диспетчер запуска','Переходы из вызовов','Диктофон'])
# // TEST: four dots on Home, no external player commands through exported Home.
assert 'extends Player' in home and 'PopupWindow' in home
assert home.index('setIntent(new Intent(this,Home.class))',home.index('void onCreate('))<home.index('super.onCreate(')
assert 'Отключить службу' not in hub and 'new Updates(' not in hub
for name in ['Настройки','Диагностика','Обновления','Отключить службу','О приложении']:
    assert name in home,name
about=(src/'About.java').read_text('utf8')
assert all(v in about for v in ['Honor и Huawei','Android 12 включительно','MatePad Mini','HarmonyOS 7','La_panthera','Session.NAME','Session.VERSION'])
recovery=(src/'WifiRecovery.java').read_text(encoding='utf-8')
assert 'getBoolean("opt",false)' in recovery and 'TRANSPORT_WIFI' in recovery and 'setRequiredNetwork' in recovery
# // TEST: a ready normal job was held by the EMUI scheduler until Pura was opened.
# // TEST: request expedited recovery for APK replacement and boot, keeping the network gate.
assert 'setExpedited(true)' in recovery, 'boot recovery uses an ordinary batched job'
assert 'WifiPolicy.enqueue(' in recovery
assert 'if(expedited)' in recovery and 'else builder.setMinimumLatency(' in recovery
receiver=recovery.split('class Boot extends BroadcastReceiver',1)[1].split('class Job extends JobService',1)[0]
assert 'Intent.ACTION_BOOT_COMPLETED.equals(' in receiver and 'Intent.ACTION_MY_PACKAGE_REPLACED.equals(' in receiver
assert 'schedule(a,0,true)' in receiver, 'an APK-only upgrade must also request expedited recovery'
assert 'schedule(a,attempt,false)' in recovery and 'if(!enabled(a)||!a.enabled()||a.permission()' in recovery
assert 'setOverrideDeadline(' not in recovery and 'setUserInitiated(' not in recovery
# // TEST: a long call must not spend any of the three connection attempts.
body=recovery.split('boolean onStartJob(',1)[1].split('boolean onStopJob(',1)[0]
assert body.index('WifiPolicy.defer(')<body.index('runAsync('), 'call guard must run before the first attempt'
assert 'jobFinished(p,true)' in body and 'stamp!=token' in body
assert 'awaitIdle(a,p.getExtras().getInt("attempt",0))' in body
assert 'mode!=AudioManager.MODE_NORMAL' in recovery and 'waiting!=this' in recovery
assert 'removeOnModeChangedListener(old)' in recovery and 'stopWaiting(a)' in recovery.split('void disable(App a){',1)[1].split('generation.incrementAndGet()',1)[0]
assert 'onStopJob' in recovery and 'finally' in recovery and 'cleanup' in recovery
client=(src/'LocalClient.java').read_text(encoding='utf-8')
# // TEST: both launchers use one identical command after checking the installed APK.
import json, re
session=(src/'Session.java').read_text('utf-8')
windows=(root.parent/'windows/PuraStart.cs').read_text('utf-8')
assert '127.0.0.1' in client and 'AndroidKeyStore' in client
assert 'via=wifi; "+Session.LAUNCH+" sleep 1"' in client
assert 'via=usb; "+Session.LAUNCH' in home
def literal(src):
    return json.loads(re.search(r'\bLAUNCH=(".*");$',src,re.M).group(1))
launch=literal(session)
assert launch==literal(windows) and launch.count('app_process')==1
assert launch.index('/system/bin/setsid /system/bin/true')<launch.index('then runner=setsid;')<launch.index('then runner=nohup;')
assert 'PURA_START=$via-$runner' in launch and '/system/bin/$runner app_process' in launch
assert 'local.pura.SingleServer </dev/null >/dev/null 2>&1 &' in launch
assert 'test $(am get-current-user) = 0' in client and 'sha256sum' in client
assert 'System.getenv("PURA_START")' in (src/'SingleServer.java').read_text('utf-8')
assert all(x not in recovery+client for x in ['getStringExtra','getDataString','getSSID(', 'allowWirelessDebugging','tcpip ', 'Log.'])
assert 'WifiRecovery.disable' in (src/'App.java').read_text(encoding='utf-8')
# // TEST: a standalone USB process cannot subscribe to Android's protected pairing broadcast.
setup=(src/'WifiAssistant.java').read_text('utf-8')
assert 'registerReceiver(' not in setup and 'enablePairingByQrCode' in setup
assert 'new java.security.SecureRandom' in setup and 'SERVICE_TYPE_TLS_PAIRING' in client
assert 'Порт сопряжения' not in (src/'WifiSetup.java').read_text('utf-8')
# // TEST: request a raw shell so the service does not depend on a terminal window.
assert 'conn.open("shell,raw:"+fixed)' in client and 'shell:"+fixed' not in client
# // TEST: a closed port from an earlier mDNS announcement is never retried.
assert 'stale.add(port)' in client and '!stale.contains(port)' in client
# // TEST: timeout removes the wireless session even if socket setup has blocked.
assert 'request.cancel(true)' in recovery and 'request.get(' in recovery
assert 'recoverPending' in recovery and 'WifiRecovery.recoverPending(this)' in (src/'App.java').read_text('utf-8')
assert 'WifiRecovery.detail(a)' in home
print('PASS: single settings screen, opt-in and private Wi-Fi recovery')
