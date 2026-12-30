# // TEST: playback must be private, user-triggered, and isolated from recording.
import xml.etree.ElementTree as ET
from pathlib import Path
p=Path(__file__).resolve().parents[1]
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse(p/'AndroidManifest.xml').getroot()
x=m.find("application").findall("activity")
assert len(x)==2 and any(e.get(a+'name')=='local.pura.Player' and e.get(a+'exported')=='false' and not list(e) for e in x),'private player absent'
assert len(m.findall("uses-permission"))==2
# // TEST: check exported release without requiring old private build directories.
t=(p/'src/Player.java').read_text(encoding='utf-8')
for required in ['ACTION_OPEN_DOCUMENT_TREE','takePersistableUriPermission','releasePersistableUriPermission','ACTION_SEND','FLAG_GRANT_READ_URI_PERMISSION','createChooser','Tracks.validFolder','Tracks.parse','prepareAsync','seekTo','onStop','abandonAudioFocusRequest','ACTION_AUDIO_BECOMING_NOISY','App.self','setOnCompletionListener']:
    assert required in t, required
for forbidden in ['renameDocument','Shizuku','getExternalStorageDirectory','openOutputStream','android.permission.']:
    assert forbidden not in t, forbidden
# // TEST: controls expand inline and never force playback on selection.
for token in ('r.track.number','container.addView(card','card.addView(summary','if(selected&&panel.getParent()!=card)','card.addView(panel','if(r.uri.equals(current))closeTrack()','Collections.sort(found','select(rows.get(0),0)'):
    assert token in t, token
for token in ('list.addHeaderView(panel','list.setSelection(0)','r.track.mask'):
    assert token not in t, token
assert 'media.start()' not in t.split('private void select(Row r,int offset)')[1].split('private void failure(')[0]
# // TEST: only the row's playback control requests sound. Ignore delayed callbacks.
assert 'TextView arrow' not in t and 'action(buttons,"Слушать"' not in t
assert 'active?"pause":"play"' in t and 'paintControl' in t
assert t.count('select(r,0,true)')==1 and 'select(r,offset,false)' in t
assert 'if(p!=media||!foreground)return;' in t
assert 'if(playWhenReady)' in t and 'playWhenReady=false;' in t.split('private void pause()')[1].split('private void release()')[0]
# // TEST: only standalone requests a scoped write grant. The old manager keeps the file picker.
assert 'if(App.CATALOG)' in t and 'confirmCatalogDelete(' in t
assert 'request==WRITE_TREE' in t and 'valid(u)' in t and 'writable()' in t
assert 'CatalogStore.fingerprint(this,uri,size)' in t
assert 'if(App.CATALOG && writable())' in t
assert 'if(!valid(u))' in t and 'releasePersistableUriPermission(folder,' in t
assert 'setOnLongClickListener' in t and 'ACTION_SEND_MULTIPLE' in t
assert 'ACTION_OPEN_DOCUMENT)' in t and 'DeleteRequest.matches(' in t
assert t.count('DocumentsContract.deleteDocument(')==1
assert t.count('takePersistableUriPermission(')==1 and 'takePersistableUriPermission(u,flags)' in t
assert 'setPositiveButton(UiText.t("Удалить")' in t and 'getSharedPreferences("titles"' in t
assert 'r.track.matches(' in t and 'search.addTextChangedListener' in t
# // TEST: thin vector tools, independent selected states, direct details.
# // TEST: keep the toolbar inside the parent's clip bounds, with an opaque seek track.
assert "dock.setMargins(-dp(" not in t
assert "bar.setProgressDrawable(" in t and "colors.track" in t
assert 'PopupMenu' not in t and 'tool(UiText.t("Сведения")' in t and 'tool("Ещё"' not in t and 'tool(UiText.t("Ещё")' not in t
assert 'checked?"marked":"empty"' in t and 'setContentDescription(checked?' in t
for name in ('share','rename','delete','all','details','empty','marked','play','pause','search'):
    icon=ET.parse(p/'res'/'drawable'/('pura_'+name+'.xml')).getroot()
    assert icon.tag=='vector'
    assert all(float(path.get(a+'strokeWidth'))<=2 for path in icon.findall('path'))
    if name=='marked':assert len(icon.findall('path'))==2
assert 'setBackground(null)' in t and 'setCompoundDrawables' in t
print('PASS: private player, scoped optional deletion, explicit sharing, unchanged recording components')
