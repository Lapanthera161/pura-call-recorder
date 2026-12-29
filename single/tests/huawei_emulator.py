# // TEST: check optional features on disposable AVD only. No calls, no changes to accessibility settings.
from pathlib import Path
src=Path('single/tests/diagnostics_emulator.py').resolve()
__file__=str(src)
exec(src.read_text(encoding="utf-8").split("expect('Готово к записи')")[0])
click("Настройки")
expect("Настройки записи","Автозапуск по Wi-Fi")
click("Автозапуск по Wi-Fi")
expect("Выключен","Pura Start")
shell('input keyevent BACK')
expect("Настройки записи")
time.sleep(.65)
click('Диспетчер запуска Huawei')
expect('Косвенный запуск','Диспетчер запуска','Работа в фоновом режиме','Pura Start')
click("Закрыть")
# // TEST: one entry and two independent, reversible choices. Never grant accessibility in this test.
assert 'Кнопка в «Диктофоне»' not in expect('Переходы из вызовов')
click('Переходы из вызовов')
def switches():
    return [n.get("checked") for n in view() if n.get("class")=="android.widget.Switch"]
expect('Плеер из журнала вызовов','Список из меню «Вызовы»','Специальные возможности','не читает текст')
# // TEST: users can find the fallback before granting access to the Recorder.
expect('Значок ▶','через 8','+7','Мои записи')
assert switches()==['false','false']
click('Плеер из журнала вызовов')
assert switches()==['true','false']
click('Список из меню «Вызовы»')
assert switches()==['true','true']
shell('input keyevent BACK')
expect('Плеер и список')
click('Переходы из вызовов')
assert switches()==['true','true']
click('Плеер из журнала вызовов')
assert switches()==['false','true']
click('Список из меню «Вызовы»')
assert switches()==['false','false']
shell('input keyevent BACK')
expect('Переходы из вызовов')
print('PASS: one entry, explanations, independent opt-in, return and opt-out',flush=True)
shell('input swipe 530 1700 530 230 420')
time.sleep(.6)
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
