# // TEST: synthetic recordings on the disposable PuraSingle AVD only. No real calls.
from pathlib import Path
src=Path(__file__).with_name('catalog_emulator.py')
exec(src.read_text('utf8').split('with tempfile.TemporaryDirectory()')[0])
assert shell('getprop ro.hardware').strip()=='ranchu'
assert 'versionCode=2000 ' in shell('dumpsys package '+pkg)
def snap(name):
    out=Path('work')/('player-'+name+'.png')
    out.write_bytes(subprocess.check_output(['adb','-s','emulator-5582','exec-out','screencap','-p']))
def state():
    return shell('dumpsys activity '+pkg+'/local.pura.Home | grep -E "PuraPlayer |Pura100 "')
def at():
    return int(re.search('position=(\\d+)',state())[1])
def labels():
    return [n.get('text') or n.get('content-desc','') for n in ui()]
def back():
    shell('input keyevent BACK');time.sleep(.65)
def locate(hint):
    node=next(x for x in ui() if x.get("content-desc")==hint)
    x,y,r,b=map(int,re.findall(r'\d+',node.get("bounds")))
    return ((x+r)//2,(y+b)//2)
def press(x,y):shell('input tap %s %s'%(x,y));time.sleep(.45)
test='unknown_20261229145249.m4a'
assert shell('getprop ro.boot.qemu').strip()=='1' and shell('wm size').strip().endswith('1080x2340')
assert not shell('ls -A '+folder+' 2>/dev/null || true').strip()
shell('mkdir -p '+folder)
with tempfile.TemporaryDirectory() as d:
    f=Path(d)/'silence.m4a'
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-f','lavfi','-i',
        'sine=frequency=250:duration=21:sample_rate=16000','-af',
        "volume='if(between(t,6,9),0,0.2+0.6*abs(sin(t*4)))':eval=frame",'-c:a','aac',str(f)],check=True)
    adb('push',str(f),folder+'/'+test)
def digest():return shell('sha256sum '+folder+'/'+test)
original=digest()
launch()
time.sleep(.85)
assert 'Pura Запись' in labels()
if 'Выбрать CallRecord' in labels():
    for s in ['Выбрать CallRecord','Только чтение','Use this folder','Allow']:tap(s)
assert 'Без номера' in labels() and 'groups=0' in state()
play=inline=locate('Слушать')
press(*play)
assert 'playing=true' in state() and 'detail=false' in state()
press(*play)
assert 'playing=false' in state()
offset=at();assert offset>0
snap('inline')
tap('Без номера')
assert 'detail=true' in state() and 'wave=true' in state() and 'playing=false' in state() and at()==offset
snap('full')
print('PASS: inline playback, pause at',offset,'ms preserved, decoded waveform, hidden number')
tap('Тег')
assert any('Тег 1' in x for x in labels())
tap('Скорость');tap('1,5×')
assert 'rate=1.5' in state() and 'playing=false' in state()
tap('Пропустить паузы')
time.sleep(2)
play=locate('Воспроизвести')
press(*play)
assert 'playing=true' in state() and at()>offset
positions=[at()]
while positions[-1]<9000 and len(positions)<42:
    time.sleep(.12)
    positions.append(at())
press(*play)
assert 'playing=false' in state() and at()>9000,positions
assert any(a<6700 and b>8300 for a,b in zip(positions,positions[1:])),positions
print('PASS: tag, speed on pause, playback, silence skipped')
tap('Ещё')
menu=labels()
assert all(label in menu for label in ['Отправить','Настроить как сигнал','Переименовать','Удалить','Сведения'])
snap('menu')
tap('Сведения');back()
tap('Изменить')
snap('edit')
tap('Обрезать')
bars=[x for x in ui() if x.get('class')=='android.widget.SeekBar']
assert len(bars)==2
x,y,r,b=map(int,re.findall(r'\d+',bars[1].get("bounds")))
press((x+r)//2,(y+b)//2)
tap('Сохранить копию')
assert 'Сохранить фрагмент?' in labels()
tap('Сохранить')
time.sleep(1.7)
assert 'Скорость' in labels() or '1,5×' in labels()
files=shell("ls /sdcard/Music/Pura/").splitlines()
assert any(x.startswith('Pura_') and x.endswith('.m4a') for x in files),files
assert digest()==original
print('PASS: menu, trim, saved a separate file and did not modify original')
back()
assert 'detail=false' in state() and 'playing=false' in state()
tap('Без номера')
assert any('Тег 1' in x for x in labels())
shell('cmd uimode night yes')
time.sleep(2)
assert 'detail=true' in state() and 'playing=false' in state()
snap('dark')
shell('cmd uimode night no')
print('PASS: return, tags, night mode without auto-play')
time.sleep(2)
# // TEST: going back during playback keeps one session, controllable from the row.
assert 'detail=true' in state() and 'playing=false' in state()
press(*locate('Воспроизвести'))
time.sleep(1)
point=at()
assert point>0 and 'playing=true' in state()
back()
assert 'detail=false' in state() and 'playing=true' in state() and at()>point
before=at()
press(*inline)
assert 'playing=false' in state() and at()>=before
print('PASS: Back keeps playback running, inline pause',at())
