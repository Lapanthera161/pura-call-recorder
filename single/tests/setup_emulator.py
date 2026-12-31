# // TEST: disposable PuraSingle only. No physical device, contacts, call history or audio fixtures.
from pathlib import Path
import re, subprocess, sys, time, xml.etree.ElementTree as ET

if not __debug__ or sys.argv[1:] not in (['fresh'],['upgrade'],['skip'],['allow'],['late'],['cancel'],['blocked'],['full']):
    raise SystemExit('Use fresh, upgrade, allow, late, cancel, blocked, full or skip on a disposable PuraSingle AVD')
# Never run against a saved AVD, even if its port and name match.
guard=r"""$q=Get-CimInstance Win32_Process | Where-Object {
    $_.Name -like 'qemu-system*' -and $_.CommandLine -match 'PuraSingle' -and
    $_.CommandLine -match '\-read-only' -and $_.CommandLine -match '\-port 5582'
}; if(!$q){exit 1}"""
subprocess.run(['powershell.exe','-NoProfile','-NonInteractive','-Command',guard],check=True,timeout=12)
case=sys.argv[1]
pkg='com.huawei.phone.recorder'
def adb(*args):
    return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=30).decode('utf8','replace')
def shell(cmd):return adb('shell',cmd).strip()
assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
assert shell('getprop ro.boot.qemu')=='1' and shell('getprop ro.hardware')=='ranchu'
assert 'versionCode=2112 ' in shell('dumpsys package '+pkg)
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
    file=Path('work/2112')/('setup-'+name+'.png')
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_bytes(subprocess.check_output(['adb','-s','emulator-5582','exec-out','screencap','-p']))
# // TEST: a clean install must work with neither Sounds nor CallRecord pre-created.
def folder():
    return shell('test -d /sdcard/Sounds/CallRecord && echo yes || echo no')=='yes'
def service():
    import json
    home_source=Path('single/src/Home.java').read_text('utf8')
    launch=json.loads(re.search(r'\bLAUNCH=(".*");$',Path('single/src/Session.java').read_text('utf8'),re.M).group(1))
    cmd=home_source.split("CMD=\"adb -d shell '")[1].split("'\";")[0].replace(chr(92)+'"','"').replace('"+Session.LAUNCH+"',launch)
    shell(cmd)
    if case=='blocked':
        time.sleep(2)
        assert not folder() and 'live=0' in support()
        assert any('Не удалось подготовить Sounds/CallRecord' in n.get('text','') for n in view())
        print('PASS: path occupied, no false ready status or permission dialog')
        return
    for _ in range(25):
        if 'live=true' in shell('dumpsys activity '+pkg+'/local.pura.Home |grep PuraSingle'):break
        time.sleep(.25)
    else: raise AssertionError('No connected service')
    assert folder(), 'service must create CallRecord before any call'
def support():
    return shell('dumpsys activity '+pkg+'/local.pura.Home pura-support | grep PuraCheck')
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
        assert not folder(), 'requires fresh storage'
        if case=='allow':tap('Удаление записей')
        tap('Начать настройку')
        # // TEST: Android chooses the order for a batch. Respond by scope, not position.
        seen=set()
        for _ in range(2):
            dialog=next(n.get('text','').casefold() for n in view()
                        if n.get('resource-id','').endswith(':id/permission_message'))
            scope='contacts' if 'contact' in dialog or 'контакт' in dialog else 'log'
            seen.add(scope)
            if case in ('allow','full') or scope=='contacts':tap('Allow','Разрешить')
            else:tap("Don't allow","Don’t allow",'Deny','Не разрешать')
        assert seen=={'log','contacts'}
        # // TEST: no premature document picker. Accessibility can be set up first.
        for _ in range(12):
            if 'com.android.settings' in shell('dumpsys window | grep mCurrentFocus'):break
            time.sleep(.5)
        else:raise AssertionError('Premature folder picker before Pura Start: '+shell('dumpsys window | grep mCurrentFocus'))
        assert 'Accessibility' in shell('dumpsys window | grep mCurrentFocus')
        assert any(n.get('package')=='com.android.settings' for n in view())
        snap('access')
        shell('input keyevent BACK')
        find('Результат настройки')
        assert not folder()
        assert any('Открой «Запуск через USB» и запусти службу с ПК' in n.get('text','') for n in view())
        assert not any(n.get('text')=='Выбрать CallRecord' for n in view())
        snap('waiting')
        if case=='cancel':
            tap('Запуск через USB')
            assert any(r'.\adb.exe -d shell' in n.get('text','') and 'Pura Start 2.1.0' in n.get('text','') for n in view())
            tap('Закрыть')
        if case=='late':
            tap('Готово');restart()
        if case=='blocked':
            # // TEST: remove only our own marker on the isolated AVD, never replace real data.
            import secrets
            marker=secrets.token_hex(18)
            path='/sdcard/Sounds/CallRecord'
            shell('mkdir -p /sdcard/Sounds && test ! -e '+path+' && echo '+marker+' > '+path)
            try:service()
            finally:
                assert shell('cat '+path)==marker
                shell('rm '+path)
            case='fresh'
        service()
        assert 'folder=0' in support()
        assert shell('ls -A /sdcard/Sounds/CallRecord')==''
        snap('connected')
        tap('Выбрать CallRecord')
        find('CallRecord')
        if case=='cancel':
            # // TEST: stock DocumentsUI walks up CallRecord -> Sounds -> root before returning.
            for _ in range(4):
                if 'documentsui' not in shell('dumpsys window | grep mCurrentFocus'):break
                shell('input keyevent BACK')
                time.sleep(.65)
            find('Результат настройки')
            assert 'folder=0' in support()
            tap('Выбрать CallRecord')
        tap('Use this folder');tap('Allow')
        time.sleep(.7)
        check=support()
        for field in ('contacts=1 names=1','folder=1','accessibility=0 bound=0','emui_launch=?','saver=','restricted=','paired=0','grant=0','player=1 list=1'):
            assert field in check,check
        assert ('log=1 directions=1' if case in ('allow','full') else 'log=0 directions=0') in check,check
        assert ('delete=1' if case=='allow' else 'delete=0') in check,check
        if case!='late':
            text='\n'.join(n.get('text','') for n in view())
            assert 'Имена из контактов · включены' in text and 'нужны специальные возможности' in text,text
            assert ('чтение и удаление' if case=='allow' else 'только чтение') in text,text
            # // TEST: simulate an owner enabling the shortcut service on an empty, disposable AVD.
            # Do not automate Android settings on a real phone or a persistent emulator.
            if case=='full':
                assert before=='null' and shell('settings get secure accessibility_enabled')=='0'
                component=pkg+'/local.pura.RecorderButton'
                try:
                    shell('settings put secure enabled_accessibility_services '+component)
                    for _ in range(20):
                        if 'accessibility=1 bound=1' in support():break
                        time.sleep(.3)
                    else:raise AssertionError('shortcut service did not bind')
                    time.sleep(1.3)
                    # // TEST: a UIAutomator dump can suspend other accessibility services.
                    # Check Pura's own report and take a screenshot without a UI driver.
                    assert 'accessibility=1 bound=1' in support()
                    snap('shortcuts')
                    print('PASS: shortcut service connected, both shortcuts ready')
                finally:
                    if shell('settings get secure enabled_accessibility_services')==component:
                        shell('settings delete secure enabled_accessibility_services')
            snap('result' if case=='fresh' else case)
            shell('cmd uimode night yes');time.sleep(1.7)
            # // TEST: switching theme after binding accessibility must keep the app locale.
            assert shell('cmd locale get-app-locales '+pkg).endswith('[ru]')
            find('Результат настройки');snap('dark')
            tap('Готово')
        home()
        assert 'enabled=true live=true recording=false auto=false mode=MANUAL' in shell('dumpsys activity '+pkg+'/local.pura.Home |grep PuraSingle')
        tap('Меню');tap('Настройки');tap('Переходы из вызовов')
        assert [x.get('checked') for x in view() if x.get('class')=='android.widget.Switch']==['true','true']
        print('PASS:',case,'document picker after startup, correct scope, retained shortcuts, no recording')
assert before==shell('settings get secure enabled_accessibility_services')
