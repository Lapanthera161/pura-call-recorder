# // TEST: disposable English PuraSingle only. No permissions, audio, contacts or USB setup.
from pathlib import Path
import re, subprocess, time, xml.etree.ElementTree as ET
if not __debug__: raise RuntimeError("Run without -O")
pkg='com.huawei.phone.recorder'
def adb(*args):return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=30)
def shell(cmd):return adb('shell',cmd).decode('utf8','replace').strip()
assert adb('emu','avd','name').splitlines()[0]==b'PuraSingle'
assert shell('getprop ro.boot.qemu')=='1' and shell('getprop ro.hardware')=='ranchu'
assert 'versionCode=2111 ' in shell('dumpsys package '+pkg)
def locale(tag):assert shell('cmd locale get-app-locales '+pkg).endswith('['+tag+']')
def find(label,tap=False):
    for _ in range(4):
        dump=adb('exec-out','uiautomator','dump','/dev/tty').decode('utf8','replace')
        if '</hierarchy>' not in dump:continue
        nodes=list(ET.fromstring(dump.split('</hierarchy>')[0]+'</hierarchy>').iter('node'))
        for node in nodes:
            if label in (node.get('text'),node.get('content-desc')):
                if tap:
                    x,y,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
                    shell('input tap %s %s'%((x+r)//2,(y+b)//2))
                    time.sleep(.45)
                return
    raise AssertionError((label,[n.get('text') for n in nodes if n.get('text')][:15]))
def snap(name):
    target=Path('work/2111')/(name+'.png')
    target.parent.mkdir(parents=True,exist_ok=True)
    target.write_bytes(adb('exec-out','screencap','-p'))
def tap(label):find(label,True)
def launch():
    shell('am force-stop '+pkg)
    shell('am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n '+pkg+'/local.pura.Home')
    time.sleep(.8)
locale('')
launch()
find('Setup wizard');snap('wizard-en');tap('Skip')
find('Pura Call Recorder')
find('Select Sounds → CallRecord in internal storage. Files stay in place. The Pura catalog stores number, time, SIM slot and checksum. The service creates the folder at startup.')
snap('home-en')
tap('Menu');tap('Settings');find('System default');snap('settings-en')
tap('Language');find('Русский');snap('languages-en');tap('Русский')
find('Язык');locale('ru');snap('settings-ru')
# // TEST: a system theme change must preserve the Russian override on an English device.
try:
    shell('cmd uimode night yes');time.sleep(1.7)
    locale('ru');find('Язык')
finally:
    shell('cmd uimode night no');time.sleep(1.7)
find('Язык')
launch();find('Pura Запись');tap('Меню');tap('Настройки');tap('Язык');tap('English')
find('Language');locale('en');launch()
find('Pura Call Recorder');tap('Menu');tap('Diagnostics');find('Copy report');snap('diagnostics-en')
shell('input keyevent BACK');tap('Menu');tap('Settings');tap('Language');tap('System default')
find('Language');locale('');launch();find('Pura Call Recorder')
print('PASS: English system, Russian and English overrides, cold restarts, diagnostics, system restored')
