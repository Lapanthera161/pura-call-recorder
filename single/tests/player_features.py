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
# // TEST: both destinations are under the waveform and share the playback clock.
assert 'tool(tools,"text"' in v and 'tool(tools,"notes"' in v and 'column.addView(speech' not in v
assert 'inline.sync(pos)' in v and 'inline.close()' in v
for name in ('text','notes','mic'):
    assert (root/'res/drawable'/('pura_'+name+'.xml')).is_file()
panel=(root/'single/asr/PlayerTranscript.java').read_text('utf8')
assert 'FLAG_SECURE' in panel and 'saved.read()' in panel and 'new MediaPlayer' not in panel
assert 'host.jump(' in panel and 'saved.delete(' not in panel
screen=(root/'single/asr/TranscriptActivity.java').read_text('utf8')
assert 'getBooleanExtra("summary",false)' in screen
# // TEST: a quote returns a time for the same recording, never an external player.
assert 'setResult(RESULT_OK' in screen and 'playQuote()' in p
assert 'quoteHash.equals(detailed.hash)' in p and 'quoteUntil' in p
assert 'voiceStatus.setText' in (root/'single/src/SettingsHub.java').read_text('utf8')
a=(src/'AudioTools.java').read_text('utf8')
assert 'IS_PENDING' in a and 'MediaMuxer' in a and 'MediaCodec' in a
assert 'setActualDefaultRingtoneUri' not in a and 'deleteDocument' not in a
c=(src/'Conference.java').read_text('utf8')
for s in ('CallLog','PhoneLookup','address:', 'READ_CONTACTS', 'getNumber','dumpsys','Log.'):
    assert s not in c,s
assert 'new conference call' in c and 'ADD_CHILD' in c and 'REMOVE_CHILD' in c
print('PASS: separate controls, no new contacts or log access, non-destructive clip export')
