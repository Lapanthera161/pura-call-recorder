# // TEST: synthetic calls and audio only on the dedicated disposable PuraSingle AVD.
from pathlib import Path
from datetime import datetime, timezone, timedelta
if not __debug__:
    raise RuntimeError('Assertions required')
script=Path(__file__).with_name('catalog_emulator.py')
exec(script.read_text(encoding='utf-8').split('with tempfile.TemporaryDirectory()')[0])
assert shell('getprop ro.hardware').strip()=='ranchu'
zone=shell('getprop persist.sys.timezone').strip()
assert zone in ('GMT','UTC','Etc/UTC','Europe/Moscow')
tz=timezone(timedelta(hours=3)) if zone=='Europe/Moscow' else timezone.utc
assert 'versionCode=2110 ' in shell('dumpsys package '+pkg)
assert 'READ_CALL_LOG: granted=false' in shell('dumpsys package '+pkg)
shell('mkdir -p '+folder)
assert not shell('ls -A '+folder).strip()
def fields():
    return [n.get('content-desc','') for n in ui()]
def state():
    return shell('dumpsys activity '+pkg+'/local.pura.Home | grep PuraDirections')
def fake(number,when,kind):
    date=int(datetime.strptime(when,'%Y%m%d%H%M%S').replace(tzinfo=tz).timestamp()*1000)-5000
    result=shell(f'content insert --uri content://call_log/calls --bind number:s:{number} --bind type:i:{kind} --bind date:l:{date} --bind duration:i:2')
    assert not result.strip(),result
with tempfile.TemporaryDirectory() as d:
    for kind,number,when in [(1,'89995550101','20261221143010'),(2,'89995550202','20261221143510')]:
        fake('+7'+number[1:] if kind==1 else number,when,kind)
        tone=Path(d)/'tone.m4a'
        subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-loglevel','error','-y','-f','lavfi','-i',
            f'sine=frequency={500+kind*120}:duration=2','-ar','16000','-c:a','aac',str(tone)],check=True)
        adb('push',str(tone),folder+'/'+number+'_'+when+'.m4a')
launch()
time.sleep(.8)
for label in ['Выбрать CallRecord','Только чтение','Use this folder','Allow']:
    tap(label)
time.sleep(.7)
assert 'enabled=false incoming=0 outgoing=0' in state()
manage_access()
for label in ['Показать направление звонков','Продолжить','Allow']:
    tap(label)
launch()
time.sleep(.9)
assert 'enabled=true incoming=1 outgoing=1' in state(),state()
for night in ['yes','no']:
    shell('cmd uimode night '+night)
    time.sleep(1.6)
    a=fields()
    assert 'Входящий, 14:30:10' in a and 'Исходящий, 14:35:10' in a,a
print('PASS: opt-in, system permission, synthetic incoming and outgoing, both themes')
fake('89995550101','20261221143010',2)
tap('Обновить список')
time.sleep(.7)
assert 'enabled=true incoming=0 outgoing=1' in state(),state()
manage_access()
tap('Скрыть направление звонков')
launch()
time.sleep(.9)
assert 'enabled=false incoming=0 outgoing=0' in state()
assert not any('ходящий,' in text for text in fields())
print('PASS: ambiguous match suppressed, optional lookup off, recycled rows reset')
