# // TEST: run exclusively on the disposable PuraSingle emulator after installing this APK.
import pathlib,subprocess,re,time,xml.etree.ElementTree as ET
def adb(*args):
    return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=18).decode('utf-8','replace')
def shell(cmd):return adb('shell',cmd)
# // TEST: the emulator may return an empty tree during a window transition.
def layout():
    for _ in range(4):
        xml=adb('exec-out','uiautomator','dump','/dev/tty')
        if '</hierarchy>' in xml:return xml
        time.sleep(.5)
    raise AssertionError('No complete UI tree')
def click(label):
    xml=layout()
    if label=="Настройки записи" and 'content-desc="Меню"' in xml:
        click("Меню")
        click("Настройки")
        xml=layout()
    ui=ET.fromstring(xml[:xml.index('</hierarchy>')+12])
    node=next((x for x in ui.iter('node') if label.casefold() in (x.get('text','').casefold(),x.get('content-desc','').casefold())
               and (label!='Все звонки' or x.get('checkable')=='true')),None)
    assert node is not None,label
    x,y,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
    shell('input tap %s %s'%((x+r)//2,(y+b)//2))
def verify(enabled,live):
    wanted='PuraSingle enabled=%s live=%s recording=false'%(str(enabled).lower(),str(live).lower())
    for i in range(24):
        if wanted in shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home'):
            print('PASS',wanted,flush=True)
            return
        time.sleep(.4)
    raise AssertionError(wanted)
def launch():shell('am start -W -n com.huawei.phone.recorder/local.pura.Home')
assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
assert not shell('pm list packages moe.shizuku.privileged.api').strip()
assert 'versionName=2.1.1' in shell('dumpsys package com.huawei.phone.recorder')
src=(pathlib.Path(__file__).resolve().parents[1]/'src/Home.java').read_text(encoding="utf-8")
import json
launcher=json.loads(re.search(r'\bLAUNCH=(".*");$',(pathlib.Path(__file__).resolve().parents[1]/'src/Session.java').read_text(encoding="utf-8"),re.M).group(1))
cmd=src.split('CMD="adb -d shell \'')[1].split('\'";')[0].replace('\\"','"').replace('"+Session.LAUNCH+"',launcher)
def server():return shell('pidof pura_single || true').strip()
def rejected():
    # // TEST: a cold app_process can still be exiting after the first second.
    time.sleep(1)
    for _ in range(12):
        if not server():break
        time.sleep(.25)
    assert not server()
    verify(False,False)
launch()
verify(False,False)
# // TEST: an unauthorized attempt must leave shared storage untouched.
existing=shell('ls -d /sdcard/Sounds/CallRecord 2>/dev/null || true')
shell(cmd)
rejected()
assert existing==shell('ls -d /sdcard/Sounds/CallRecord 2>/dev/null || true')
click('Разрешить подключение')
click('Разрешить')
verify(True,False)
shell(cmd)
verify(True,True)
pid=server()
assert pid.isdigit()
shell(cmd)
time.sleep(1)
assert server()==pid
print('PASS: one process only')
# // TEST: opt-in, cancellation, process death, return to manual and revocation.
def mode(value):
    expected='recording=false auto='+str(value).lower()
    for _ in range(10):
        if expected in shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home'): return
        time.sleep(.2)
    raise AssertionError(expected)
mode(False)
def choose(label):
    click('Настройки записи')
    click(label)
def enable():
    click('Сохранить')
    click('Включить')
    time.sleep(.65)
choose('Все звонки')
# // TEST: night mode must preserve the draft without committing a recording preference.
for value in ('yes','no'):
    shell('cmd uimode night '+value)
    time.sleep(1.2)
    xml=layout()
    nodes=ET.fromstring(xml[:xml.index('</hierarchy>')+12])
    assert any(n.get('text')=='Все звонки' and n.get('checked')=='true' for n in nodes.iter('node'))
print('PASS: saved mode unchanged and draft survives light/dark switches')
click('Сохранить')
click('Отмена')
# // TEST: wait for the modal to close before sending Back to its parent activity.
assert 'Настройки записи' in layout()
shell('input keyevent BACK')
time.sleep(.6)
mode(False)
choose('Все звонки')
enable()
mode(True)
shell('am force-stop com.huawei.phone.recorder')
time.sleep(3)
assert not shell('pidof com.huawei.phone.recorder || true').strip()
launch()
verify(True,True)
assert server()==pid
mode(True)
choose('Вручную')
click('Сохранить')
time.sleep(.6)
mode(False)
# // TEST: selecting a number requires no access to the user's contacts.
choose('Выбранные контакты и номера')
click('Добавить номер')
# // TEST: wait for input focus before injecting keystrokes on a slow AVD.
assert 'android.widget.EditText' in layout()
shell("input text 89990001234")
assert '89990001234' in layout()
click('Добавить')
enable()
mode(True)
assert 'mode=SELECTED' in shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home')
assert 'android.permission.READ_CONTACTS: granted=true' not in shell('dumpsys package com.huawei.phone.recorder')
click('Настройки записи')
if '+79990001234' not in layout():
    shell('input swipe 520 1630 520 480 380')
    time.sleep(.6)
assert '+79990001234' in layout()
shell('input keyevent BACK')
time.sleep(.5)
# // TEST: test-only permission on a disposable emulator, never on a physical phone.
shell('pm grant com.huawei.phone.recorder android.permission.READ_CONTACTS')
choose('Нет в контактах')
enable()
mode(True)
assert 'mode=OUTSIDE' in shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home')
print('PASS: selected number, saved list, contact permission and outside mode',flush=True)
# // TEST: entry via the same activity used by the privileged AutoRecordCall alias.
click('Настройки записи')
click('Записи разговоров')
time.sleep(.6)
assert 'local.pura.Player' in shell('dumpsys activity top')
shell('input keyevent BACK')
time.sleep(.6)
assert 'Настройки записи' in layout()
shell('input keyevent BACK')
time.sleep(.6)
# // TEST: main screen always contains the library. Stopping must require explicit confirmation.
if "Настройки записи" in layout():shell("input keyevent BACK")
assert "Выбрать CallRecord" in layout()
verify(True,True)
click('Меню')
click('Отключить службу')
click('Отмена')
verify(True,True)
click('Меню')
click('Отключить службу')
click('Отключить')
verify(False,False)
mode(False)
time.sleep(2)
assert not server()
shell(cmd)
rejected()
print('PASS: player, reconnection, stopped service and rejected relaunch')
click('Разрешить подключение')
click('Разрешить')
verify(True,False)
shell(cmd)
verify(True,True)
print('Ready for manual emulator reboot test')
