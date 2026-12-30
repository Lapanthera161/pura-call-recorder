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
# // TEST: read-only stays read-only even when the provider offers both grants.
player=src('Player')
assert 'boolean wantWrite=App.CATALOG && request==WRITE_TREE;' in player
# // TEST: check both the request flag and its use by the shared folder picker.
assert 'if(!retainFolder(this,i,wantWrite))return;' in player
grant=player.split('static boolean retainFolder(Context context,Intent i,boolean write){',1)[1].split('takePersistableUriPermission(u,flags)',1)[0]
assert 'i.getFlags() & (write ? READ|WRITE : READ)' in grant
assert 'if((flags&READ)==0)' in player
assert 'takePersistableUriPermission(u,flags)' in player
assert 'releasePersistableUriPermission(folder,WRITE)' in player
assert 'CATALOG=false' in src('App').replace(' ','')
assert 'Tracks.validFolder(' in player and 'primary:Sounds/CallRecord' in src('Tracks')
assert 'Sounds/CallRecord' in src('AudioWorker') and 'MediaScannerConnection.scanFile' in src('RecorderServer')
assert 'local.pura.OPEN_LATEST' in src('Home') and 'select(rows.get(0),0)' in src('Player')
print('PASS: one original, no copies, old grant release, optional scoped write, tap to seek')
