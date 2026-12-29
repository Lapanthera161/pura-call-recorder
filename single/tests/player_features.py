# // TEST: public launch, access to contacts and permissions stay unchanged.
from pathlib import Path
root=Path(__file__).resolve().parents[2]
src=root/'src'
p=(src/'Player.java').read_text('utf8')
assert 'openDetail(r)' in p and 'select(r,0,true)' in p
assert 'if(!marked.isEmpty()){mark(r);return;}' in p
assert 'Конференция' in p and 'icon("group")' in p
v=(src/'RecordingView.java').read_text('utf8')
for s in ('Пропустить паузы','Скорость','Тег','Изменить','Обрезать','Настроить как сигнал','Отправить','Переименовать','Удалить','Сведения'):
    assert s in v,s
a=(src/'AudioTools.java').read_text('utf8')
assert 'IS_PENDING' in a and 'MediaMuxer' in a and 'MediaCodec' in a
assert 'setActualDefaultRingtoneUri' not in a and 'deleteDocument' not in a
c=(src/'Conference.java').read_text('utf8')
for s in ('CallLog','PhoneLookup','address:', 'READ_CONTACTS', 'getNumber','dumpsys','Log.'):
    assert s not in c,s
assert 'new conference call' in c and 'ADD_CHILD' in c and 'REMOVE_CHILD' in c
print('PASS: separate controls, no new contacts or log access, non-destructive clip export')
