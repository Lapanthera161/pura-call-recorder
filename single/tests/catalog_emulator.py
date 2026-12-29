# // TEST: synthetic recordings on a fresh, disposable PuraSingle AVD only.
from pathlib import Path
import subprocess, re, time, xml.etree.ElementTree as ET
import imageio_ffmpeg, tempfile
if not __debug__:
 raise RuntimeError("Run without -O. Safety guards required.")
def adb(*args):
 return subprocess.check_output(['adb','-s','emulator-5582',*args],timeout=18).decode('utf-8','replace')
def shell(cmd):return adb('shell',cmd)
def launch():shell('am start -W --activity-clear-top -n com.huawei.phone.recorder/local.pura.Home')
assert adb("emu","avd","name").splitlines()[0]=="PuraSingle" and shell("getprop ro.boot.qemu").strip()=="1"
def ui():
 for i in range(4):
  s=adb('exec-out','uiautomator','dump','/dev/tty')
  if '</hierarchy>' in s:break
  time.sleep(.5)
 return list(ET.fromstring(s[:s.index('</hierarchy>')+12]).iter('node'))
def tap(label,long=False):
 n=next(n for n in ui() if label.lower() in [n.get('content-desc','').lower(),n.get('text','').lower()])
 x,y,r,b=map(int,re.findall(r'\d+',n.get("bounds")))
 p=f"{(x+r)//2} {(y+b)//2}"
 shell(f"input swipe {p} {p} 750" if long else f"input tap {p}")
 time.sleep(.65)
# // TEST: reopen permissions through the single Settings entry instead of a duplicate button.
def manage_access():
 assert 'Доступ' not in [n.get('text') for n in ui()]
 launch()
 time.sleep(.65)
 tap("Меню")
 tap("Настройки")
 tap("Доступ к записям и контактам")
 labels=[n.get('text') for n in ui()]
 assert 'Отключить доступ' in labels and 'Сбросить каталог' in labels,labels
 assert 'Показать имена из контактов' in labels
folder='/sdcard/Sounds/CallRecord'
src=folder+'/89990001234_20261222133000.m4a'
dst=folder+'/PuraTestRenamed.m4a'
pkg="com.huawei.phone.recorder"

assert 'versionName=2.1.0' in shell('dumpsys package '+pkg)

with tempfile.TemporaryDirectory() as d:
 f=Path(d)/'tone.m4a'
 subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-f','lavfi','-i','sine=frequency=480:duration=2','-ar','16000','-c:a','aac',str(f)],check=True)
 shell("mkdir -p "+folder)
 assert shell("ls -A "+folder).strip()==""
 adb('push',str(f),src)

launch()
time.sleep(.7)
tap("Выбрать CallRecord")
tap("Только чтение")
tap("Use this folder")
tap("Allow")
time.sleep(.7)
tap("89990001234",True)
tap("Сведения")
tap("Все записи номера")
assert 'Показать все' in [n.get('text') for n in ui()]
assert 'playing=false' in shell('dumpsys activity top')
shell("input keyevent BACK")
time.sleep(.7)
tap("89990001234",True)
tap("Переименовать")
shell("input text TestAlias")
time.sleep(.6)
tap("Сохранить")
time.sleep(.7)

assert shell(f'test -f {src} && test ! -e {dst} && mv {src} {dst} && echo done').strip()=='done'
shell("am force-stop "+pkg)
launch()
time.sleep(.6)
a=[n.get('text') for n in ui()]

assert 'TestAlias' in a and '89990001234' in a and any('Связано по содержимому 1' in x for x in a)
tap("89990001234")
time.sleep(.9)
assert 'ready=true playing=false' in shell('dumpsys activity top')
assert 'detail=true' in shell('dumpsys activity top')
shell('input keyevent BACK')
time.sleep(.4)
# // TEST: a theme change may recreate the activity, but must never trigger playback.
for value in ('yes','no'):
 shell('cmd uimode night '+value)
 time.sleep(1.3)
 assert 'TestAlias' in [n.get('text') for n in ui()]
 assert 'ready=true playing=false' in shell('dumpsys activity top')
print("PASS: verified restored file opens on pause after process restart and theme changes")

copy=folder+'/PuraTestTwin.m4a'
assert shell(f'test ! -e {copy} && cp {dst} {copy} && echo done').strip()=='done'
tap('Обновить список')
a=[n.get('text') for n in ui()]

assert '89990001234' not in a and any('Неоднозначных 2' in x for x in a)
assert shell(f'test -f {copy} && rm {copy} && echo done').strip()=='done'
tap('Обновить список')
assert 'TestAlias' in [n.get('text') for n in ui()]
print('PASS: ambiguous duplicates withheld, title restored when unambiguous')

with tempfile.TemporaryDirectory() as d:
 for n,freq in [('222',710),('333',920)]:
  f=Path(d)/'tone.m4a'
  subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-y','-f','lavfi','-i',f'sine=frequency={freq}:duration=2','-ar','16000','-c:a','aac',str(f)],check=True)
  path=folder+'/'+n+'_20261222133000.m4a'
  assert shell('test ! -e '+path+' && echo ok').strip()=='ok'
  adb('push',str(f),path)

tap('Обновить список')
# // TEST: a shared number opens only that caller's files without playing audio.
shell('input keyevent BACK')
time.sleep(.6)
shell('am start -W -n '+pkg+'/local.pura.Home -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 79990001234')
time.sleep(.9)
a=[n.get('text') for n in ui()]
assert '89990001234' in a and '222' not in a and '333' not in a
assert 'playing=false' in shell('dumpsys activity top')
tap('Показать все')
assert '222' in [n.get('text') for n in ui()]
print('PASS: shared caller, exact match, no playback, reset')
tap("89990001234",True)
tap("222")
tap("Удалить")
tap("Выбрать папку")
tap("Use this folder")
tap("Allow")
time.sleep(.6)
assert "Удалить оригиналы?" in [n.get('text') for n in ui()]
print("PASS: folder grant, original selection retained")
tap('Отмена')
assert len(shell("ls -A "+folder).splitlines())==3
print("PASS: cancel retained all files")
shell('am force-stop '+pkg)
launch()
time.sleep(.6)
tap("89990001234",True)
tap("222")
tap("Удалить")
a=[n.get("text") for n in ui()]
assert "Удалить оригиналы?" in a and any("Файлов — 2" in x for x in a)
assert sorted(shell('ls -A '+folder).splitlines())==['222_20261222133000.m4a','333_20261222133000.m4a','PuraTestRenamed.m4a']
tap("Удалить")
time.sleep(.9)
assert shell('ls -A '+folder).strip()=='333_20261222133000.m4a'
print("PASS: persisted grant, only two selected originals removed")
manage_access()
tap('Оставить только чтение')
time.sleep(.8)
manage_access()
assert 'Разрешить удаление' in [n.get('text') for n in ui()]
print('PASS: write access revoked, read access retained')
# // TEST: both histories in one exact filter. Exclude a neighbour number, keep the originals.
shell('input keyevent BACK')
with tempfile.TemporaryDirectory() as d:
 for n,freq in [('89990001234',310),('+79990001234',550),('+79990001235',790)]:
  f=Path(d)/'tone.m4a'
  subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-y','-f','lavfi','-i',f'sine=frequency={freq}:duration=3','-ar','16000','-c:a','aac',str(f)],check=True)
  path=folder+'/'+n+'_20261222143200.m4a'
  assert shell('test ! -e '+path+' && echo ok').strip()=='ok'
  adb('push',str(f),path)
before=shell('ls -A '+folder)
launch()
time.sleep(1)
for n in ('89990001234','+79990001234'):
 tap(n,True)
 tap('Сведения')
 tap('Все записи номера')
 labels=[x.get('text') for x in ui()]
 assert all(t in labels for t in ['89990001234','+79990001234','Показать все']),labels
 assert '333' not in labels and '+79990001235' not in labels,labels
 assert 'items=2' in shell('dumpsys activity '+pkg+'/local.pura.Player | grep Pura100')
 shell('input keyevent BACK')
 time.sleep(.8)
assert before==shell('ls -A '+folder)
print('PASS: 8 and +7 combined both ways, neighbour excluded, original directory intact')
