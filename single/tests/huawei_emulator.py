# // TEST: check optional features on disposable AVD only. No calls, no changes to accessibility settings.
from pathlib import Path
src=Path('single/tests/diagnostics_emulator.py').resolve()
__file__=str(src)
exec(src.read_text(encoding="utf-8").split("expect('Готово к записи')")[0])
shell("input swipe 530 1700 530 230 420")
time.sleep(.65)
click('Автозапуск и энергосбережение')
expect('Косвенный запуск','Диспетчер запуска','Работа в фоновом режиме','Pura Start')
click("Закрыть")
click('Кнопка в «Диктофоне»')
assert "спец. возможности" in expect('Необязательно').casefold()
click('Закрыть')
click('Обновления')
n=next(n for n in view() if n.get('text','').startswith('Раз в сутки'))
assert n.get('checked')=='false'
print('PASS: launch guidance, optional recorder button explanation, update check default off',flush=True)
click('Проверить сейчас')
for _ in range(20):
    dump=shell('dumpsys activity com.huawei.phone.recorder/local.pura.Home')
    if 'updates=checked' in dump or 'updates=unavailable' in dump:break
    time.sleep(1)
else:raise AssertionError('update request did not finish')
expect('Обновления')
print('GitHub check:', 'checked' if 'updates=checked' in dump else 'network unavailable',flush=True)
