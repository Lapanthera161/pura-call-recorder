# // TEST: disposable PuraSingle only. No physical device, contacts, call history or audio fixtures.
from pathlib import Path
import re, subprocess, sys, time, xml.etree.ElementTree as ET

if not __debug__ or sys.argv[1:] not in (['fresh'],['upgrade'],['skip'],['allow']):
    raise SystemExit('Use fresh, upgrade, allow or skip on a disposable PuraSingle AVD')
case=sys.argv[1]
pkg='com.huawei.phone.recorder'
def adb(*args):
    return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=30).decode('utf8','replace')
def shell(cmd):return adb('shell',cmd).strip()
assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
assert shell('getprop ro.boot.qemu')=='1' and shell('getprop ro.hardware')=='ranchu'
assert 'versionCode=2103 ' in shell('dumpsys package '+pkg)
shell('cmd locale set-app-locales '+pkg+' --locales ru')
def view():
    for _ in range(4):
        x=adb('exec-out','uiautomator','dump','/dev/tty')
        if '</hierarchy>' in x:return list(ET.fromstring(x[:x.index('</hierarchy>')+12]).iter('node'))
    raise AssertionError('no UI')
def find(*terms):
    for _ in range(3):
        ui=view()
        for n in ui:
            if any(s.casefold() in (n.get('text','').casefold(),n.get('content-desc','').casefold()) for s in terms):return n
    raise AssertionError((terms,[n.get('text') for n in ui if n.get('text')][:18]))
def tap(*terms):
    n=find(*terms)
    x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
    shell('input tap %s %s'%((x+r)//2,(y+b)//2))
def scroll():shell('input swipe 530 1810 530 430 360')
def open_app():
    shell('am start -W --activity-clear-top -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n '+pkg+'/local.pura.Home')
    time.sleep(.8)
def home():
    find('Pura Запись')
    assert 'local.pura.Home' in shell('dumpsys window | grep mCurrentFocus')
def restart():
    shell('am force-stop '+pkg)
    open_app()
    home()
def snap(name):
    file=Path('work/2103')/('setup-'+name+'.png')
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_bytes(subprocess.check_output(['adb','-s','emulator-5582','exec-out','screencap','-p']))
before=shell('settings get secure enabled_accessibility_services')
open_app()
if case=='upgrade':
    home()
    tap('Меню');tap('Настройки');scroll();tap('Мастер настройки')
    find('Мастер настройки')
    print('PASS: existing install not interrupted, manual wizard available')
else:
    find('Мастер настройки')
    snap('start')
    assert find('Имена из контактов').get('checked')=='true'
    assert find('Начать настройку').get('enabled')=='true'
    scroll()
    assert find('Удаление записей').get('checked')=='false'
    if case=='skip':
        tap('Папка CallRecord')
        assert find('Плеер из журнала вызовов').get('checked')=='false'
        assert find('Список из меню «Вызовы»').get('checked')=='false'
        tap('Пропустить');home();restart()
        assert 'enabled=false' in shell('dumpsys activity '+pkg+'/local.pura.Home |grep PuraSingle')
        print('PASS: skip persisted, service still disabled')
    else:
        shell('mkdir -p /sdcard/Sounds/CallRecord')
        if case=='allow':tap('Удаление записей')
        tap('Начать настройку')
        # // TEST: Android chooses the order for a batch. Respond by scope, not position.
        seen=set()
        for _ in range(2):
            dialog=next(n.get('text','').casefold() for n in view()
                        if n.get('resource-id','').endswith(':id/permission_message'))
            scope='contacts' if 'contact' in dialog or 'контакт' in dialog else 'log'
            seen.add(scope)
            if case=='allow' or scope=='contacts':tap('Allow','Разрешить')
            else:tap("Don't allow","Don’t allow",'Deny','Не разрешать')
        assert seen=={'log','contacts'}
        tap('Use this folder');tap('Allow')
        # // TEST: no extra navigation button after authorizing the call folder.
        for _ in range(12):
            if 'com.android.settings' in shell('dumpsys window | grep mCurrentFocus'):break
            time.sleep(.5)
        else:raise AssertionError('Did not reach the accessibility screen')
        assert 'Accessibility' in shell('dumpsys window | grep mCurrentFocus')
        snap('access')
        shell('input keyevent BACK')
        find('Результат настройки')
        text='\n'.join(n.get('text','') for n in view())
        assert 'Имена из контактов · включены' in text and 'нужны специальные возможности' in text,text
        if case=='allow':
            assert 'Направление звонков · включено' in text and 'чтение и удаление' in text,text
        else:
            assert 'Направление звонков · выключено' in text and 'только чтение' in text,text
        assert 'Для записи запусти Pura Start' in text
        # // TEST: only the safe summary provided for the matching Windows helper.
        check=shell('dumpsys activity '+pkg+'/local.pura.Home pura-support | grep PuraCheck')
        for field in ('contacts=1 names=1','folder=1','accessibility=0 bound=0','emui_launch=?','saver=','restricted=','paired=0','grant=0'):
            assert field in check,check
        assert ('log=1 directions=1' if case=='allow' else 'log=0 directions=0') in check
        snap('result' if case=='fresh' else 'allowed')
        shell('cmd uimode night yes');time.sleep(1.7)
        find('Результат настройки');snap('dark')
        tap('Готово');home();restart()
        assert 'enabled=true live=false recording=false auto=false mode=MANUAL' in shell('dumpsys activity '+pkg+'/local.pura.Home |grep PuraSingle')
        tap('Меню');tap('Настройки');tap('Переходы из вызовов')
        assert [x.get('checked') for x in view() if x.get('class')=='android.widget.Switch']==['true','true']
        print('PASS:',case,'real requests, contacts, history, folder, two transitions, return, both themes, restart')
assert before==shell('settings get secure enabled_accessibility_services')
