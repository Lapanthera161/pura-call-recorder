# // TEST: after emulator.py, disconnect only our temporary worker on the disposable AVD.
from pathlib import Path
import re, subprocess, time, xml.etree.ElementTree as ET
if not __debug__:
    raise RuntimeError("Run with safety checks on")
def adb(*args):
    return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=25).decode('utf-8','replace')
def shell(cmd):return adb('shell',cmd)
def guard():
    assert adb('emu','avd','name').splitlines()[0]=='PuraSingle'
    assert shell('getprop ro.boot.qemu').strip()=='1' and shell('getprop ro.hardware').strip()=='ranchu'
    assert 'versionName=2.1.0' in shell('dumpsys package com.huawei.phone.recorder')
def view():
    for _ in range(4):
        xml=adb('exec-out','uiautomator','dump','/dev/tty')
        if '</hierarchy>' in xml:return list(ET.fromstring(xml.split('</hierarchy>')[0]+'</hierarchy>').iter('node'))
    raise AssertionError("UI unavailable")
def click(label):
    nodes=view()
    node=next((x for x in nodes if label.casefold() in (x.get('text','').casefold(),x.get('content-desc','').casefold())),None)
    assert node is not None,label
    x,y,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
    shell("input tap %s %s"%((x+r)//2,(y+b)//2))
def expect(*parts):
    for _ in range(4):
        text='\n'.join(x.get('text','') for x in view())
        if all(p in text for p in parts):return text
    raise AssertionError((parts,text[:650]))
guard()
pkg='com.huawei.phone.recorder'
src=(Path(__file__).resolve().parents[1]/'src/Home.java').read_text(encoding="utf-8")
import json
launcher=json.loads(re.search(r'\bLAUNCH=(".*");$',(Path(__file__).resolve().parents[1]/'src/Session.java').read_text(encoding="utf-8"),re.M).group(1))
cmd=src.split('CMD="adb -d shell \'')[1].split('\'";')[0].replace('\\"','"').replace('"+Session.LAUNCH+"',launcher)
shell('am start -W --activity-clear-top -n '+pkg+'/local.pura.Home')
expect('Готово к записи')
click('Меню')
click('Диагностика')
first=expect('Служба на связи','Скопировать отчёт','Запуск по USB · setsid')
assert 'Запуск по USB · setsid' in first.split('Скопировать отчёт')[0]
click("Очистить")
click("Отмена")
expect('Служба на связи')
guard()
pid=shell('pidof pura_single').strip()
assert pid.isdigit() and shell('cat /proc/'+pid+'/cmdline').split('\x00')[0]=='pura_single'
# // TEST: the kernel should see the new worker as its session leader.
def session(p):
    assert p.isdigit()
    return shell('cat /proc/'+p+'/stat').rsplit(')',1)[1].split()[3]
assert session(pid)==pid
shell('kill -TERM '+pid)
lost=expect('Нет связи со службой','Процесс службы завершился')
assert lost.count('Процесс службы завершился')==1
# // TEST: one context snapshot on loss, removed along with the event history.
def sampled():
    return 'loss_sample=1' in shell('dumpsys activity '+pkg+'/local.pura.Home pura-support | grep PuraCheck')
assert sampled()
# // TEST: after loss, keep only the historical row. Force a failed probe on this AVD, once.
assert 'Запуск по' not in lost.split('Скопировать отчёт')[0] and 'Запуск по USB · setsid' in lost
cmd=cmd.replace('/system/bin/setsid /system/bin/true','/system/bin/setsid /system/bin/false')
assert 'setsid /system/bin/false' in cmd
print("PASS: live worker termination detected once",flush=True)
shell(cmd)
fallback=expect('Служба на связи','Связь со службой восстановлена','Запуск по USB · nohup (резерв)')
assert 'Запуск по USB · nohup (резерв)' in fallback.split('Скопировать отчёт')[0]
new=shell('pidof pura_single').strip()
assert new!=pid and session(new)!=new
print('PASS: setsid and fallback nohup verified against Linux session IDs',flush=True)
shell('cmd uimode night yes')
expect('Служба на связи','Связь со службой восстановлена','Запуск по USB · nohup (резерв)')
shell('cmd uimode night no')
expect('Служба на связи','Связь со службой восстановлена','Запуск по USB · nohup (резерв)')
click('Скопировать отчёт')
print("PASS: restoration, both themes, copy action",flush=True)
shell('am force-stop '+pkg)
time.sleep(2)
shell('am start -W --activity-clear-top -n '+pkg+'/local.pura.Home')
expect('Готово к записи')
click('Меню')
click('Диагностика')
expect('Процесс Pura запущен заново','Запуск по USB · nohup (резерв)')
print('PASS: history after cold client start',flush=True)
click('Очистить')
expect('Очистить журнал событий?')
buttons=[x for x in view() if x.get('resource-id')=='android:id/button1' and x.get('text','').casefold()=='очистить']
assert len(buttons)==1
x,y,r,b=map(int,re.findall(r'\d+',buttons[0].get('bounds')))
shell('input tap %s %s'%((x+r)//2,(y+b)//2))
expect('Служба на связи','Событий пока нет','Запуск по USB · nohup (резерв)')
shell('input keyevent BACK')
assert 'loss_sample=0' in shell('dumpsys activity '+pkg+'/local.pura.Home pura-support | grep PuraCheck')
print('PASS: journal cleared, service still ready',flush=True)
