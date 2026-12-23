# // TEST: one original, no duplicate, export or broad folder grant.
from pathlib import Path
p=Path(__file__).resolve().parents[1]
src=lambda f:(p/'src'/(f+'.java')).read_text(encoding="utf-8")
for obsolete in ('Copies','CopyRules','Samples'):
    assert not (p/'src'/(obsolete+'.java')).exists(), obsolete
for screen in ('Player','Home','RecorderServer'):
    for obsolete in ('Copies.', 'Автокопии','В Диктофон','confirmCopy','copyOne(', '−10 с','+10 с','shift('):
        assert obsolete not in src(screen),obsolete
assert 'onStopTrackingTouch' in src('Player') and 'jump(s.getProgress())' in src('Player')
assert 'getPersistedUriPermissions()' in src('App') and 'releasePersistableUriPermission(old,' in src('App')
assert 'old.equals(grant.getUri())' in src('App') and 'primary:Sounds"' in src('App')
assert 'takePersistableUriPermission' not in src('App')
assert 'takePersistableUriPermission(u,READ)' in src('Player')
assert 'Sounds/CallRecord' in src('AudioWorker') and 'MediaScannerConnection.scanFile' in src('RecorderServer')
assert 'local.pura.OPEN_LATEST' in src('Home') and 'select(rows.get(0),0)' in src('Player')
print('PASS: one original, no copies, old grant release, read-only library, tap to seek')
