# // TEST: opt-in simulated owner on a temporary, read-only PuraSingle AVD only.
# Never print the temporary PIN, pass it via argv or persist it.
from pathlib import Path
import hashlib, re, subprocess, sys, time, xml.etree.ElementTree as ET
if not __debug__ or sys.argv[1:] not in (['--pair-lab'],['--pair-2103'],['--upgrade-2103']):
    raise SystemExit('Use --pair-lab, --pair-2103 or --upgrade-2103 only on a temporary PuraSingle emulator with PuraLab WPA2')
# Keep the entire lab, including the virtual phone, disposable.
guard=r"""$q=Get-CimInstance Win32_Process | Where-Object {
    $_.Name -like 'qemu-system*' -and $_.CommandLine -match 'PuraSingle' -and
    $_.CommandLine -match '\-read-only' -and $_.CommandLine -match '\-port 5582'
}; if(!$q){exit 1}"""
subprocess.run(['powershell.exe','-NoProfile','-NonInteractive','-Command',guard],check=True,timeout=12)
pkg='com.huawei.phone.recorder'
def adb(*args):
    return subprocess.check_output(['adb','-s','emulator-5582',*args],stderr=subprocess.PIPE,timeout=30).decode('utf8','replace').strip()
def shell(s):return adb('shell',s)
assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
assert shell('getprop ro.boot.qemu')=='1' and shell('getprop ro.hardware')=='ranchu'
assert 'connected to "PuraLab"' in shell('cmd wifi status') and shell('settings get global adb_wifi_enabled')=='0'
# // TEST: update the signed APK alone, without any launch command, pairing or activity.
if sys.argv[1:]==['--upgrade-2103']:
    assert 'versionCode=2103 ' in shell('dumpsys package '+pkg)
    assert 'auto=1 paired=1 grant=1' in shell('dumpsys activity '+pkg+'/local.pura.Home pura-support')
    source=shell('pm path '+pkg).removeprefix('package:')
    assert re.fullmatch(r'/data/app/[\w./=~+-]+/base.apk',source)
    assert shell('sha256sum '+source).split()[0]=='22286475a6ccb746af955b62c465f995b86e2bf6f5435bfa6cfe050791d65d21'
    old=shell('pidof pura_single')
    assert old.isdigit() and shell('test -e /sdcard/Sounds/CallRecord && echo found || echo absent')=='absent'
    assert 'Success' in adb('install','-r','work/Pura-2.1.1-2111.apk')
    assert 'versionCode=2111 ' in shell('dumpsys package '+pkg)
    for _ in range(90):
        pid=shell('pidof pura_single || true')
        if pid.isdigit() and pid!=old and shell('settings get global adb_wifi_enabled')=='0' and shell('test -d /sdcard/Sounds/CallRecord && echo yes || echo no')=='yes': break
        time.sleep(1)
    else: raise AssertionError('No autonomous updated service or wireless debugging still active')
    assert shell('ls -A /sdcard/Sounds/CallRecord')==''
    shell('am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n '+pkg+'/local.pura.Home')
    state=shell('dumpsys activity '+pkg+'/local.pura.Home pura-support')
    assert 'allow=1 live=1 recording=0' in state and 'auto=1 paired=1 grant=1 wireless=0 cleanup=0' in state
    assert 'Wi-Fi' in shell('dumpsys activity '+pkg+'/local.pura.Home | grep PuraLaunch')
    assert 'local.pura.Home' in shell('dumpsys window | grep mCurrentFocus')
    print('PASS: 2103 to 2111, APK alone, new worker before UI, same Wi-Fi opt-in, empty folder, no new prompt')
    sys.exit(0)
# // TEST: use the actual published previous APK when preparing an upgrade.
legacy=sys.argv[1:]==['--pair-2103']
assert ('versionCode=2103 ' if legacy else 'versionCode=2111 ') in shell('dumpsys package '+pkg)
path=shell('pm path '+pkg).removeprefix('package:')
assert re.fullmatch(r'/data/app/[\w./=~+-]+/base.apk',path)
expected='22286475a6ccb746af955b62c465f995b86e2bf6f5435bfa6cfe050791d65d21' if legacy else hashlib.sha256(Path('work/Pura-2.1.1-2111.apk').read_bytes()).hexdigest()
assert shell('sha256sum '+path).split()[0]==expected
def support():
    return shell('dumpsys activity '+pkg+'/local.pura.Home pura-support | grep PuraCheck')
def helper(action):
    out=shell('CLASSPATH='+path+' app_process /system/bin local.pura.WifiAssistant '+action)
    return next((x[11:].strip() for x in out.splitlines() if x.startswith('PURA_SETUP ')),'')
def tap(text):
    for _ in range(3):
        data=adb('exec-out','uiautomator','dump','/dev/tty')
        if '</hierarchy>' not in data:continue
        for n in ET.fromstring(data.split('</hierarchy>')[0]+'</hierarchy>').iter('node'):
            if n.get('text','').casefold()==text.casefold() or n.get('content-desc','').casefold()==text.casefold():
                x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
                shell('input tap %s %s'%((x+r)//2,(y+b)//2))
                return
    raise AssertionError('Expected control: '+text)
def until(condition):
    for _ in range(30):
        if condition():return
        time.sleep(1)
    raise AssertionError('Expected state missing. '+support())
shell('am start -W --activity-clear-top -n '+pkg+'/local.pura.Home')
assert 'allow=1' in support() and 'recording=0' in support()
assert shell('settings get global adb_enabled')=='1'
shell('settings put global development_settings_enabled 1')
point=helper('point')
assert re.fullmatch(r'(?:[0-9a-f]{2}:){5}[0-9a-f]{2}',point), 'Lab access point unavailable'
assert 'connected to "PuraLab"' in shell('cmd wifi status')
try:
    assert re.fullmatch('[0-9]{10}',helper('pair '+point)), 'No pairing ticket'
    shell('pm grant --user 0 '+pkg+' android.permission.WRITE_SECURE_SETTINGS')
    time.sleep(2)
    assert 'auto=0' in support()
    tap('Связать')
    until(lambda:'auto=1 paired=1' in support() and 'live=1' in support())
    print('PASS: protected USB handoff, phone confirmation, local ADB verified and service live',flush=True)
finally:
    try:helper('finish')
    finally:shell('settings put global adb_wifi_enabled 0')
assert shell('settings get global adb_wifi_enabled')=='0'
tap('Готово')
tap('Меню');tap('Настройки');tap('Автозапуск по Wi-Fi');tap('Выключить автозапуск')
assert 'auto=0 paired=1' in support()
tap('Включить с сохранённым ключом');tap('Продолжить')
until(lambda:'auto=1 paired=1' in support() and 'wireless=0 cleanup=0' in support())
print('PASS: verified existing key, restored opt-in and closed wireless debugging')
