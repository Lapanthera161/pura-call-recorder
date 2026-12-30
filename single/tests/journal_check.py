# // TEST: no caller or path in the intent, no public activity, no global media controls.
from pathlib import Path
root=Path(__file__).resolve().parents[2]
src=root/'single/src'
player=(root/'src/Player.java').read_text('utf8')
assert 'takeJournal(' in player, 'Player only opens a manual selection or the latest recording'
assert player.index('takeJournal(')<player.index('if(latest&&!rows.isEmpty())')
assert 'JournalPolicy.match(' in player and 'JournalPolicy.resume(' in player
assert 'Intent.FLAG_ACTIVITY_MULTIPLE_TASK' in player and 'finishAndRemoveTask()' in player
assert 'if(focused)continueOnce()' in player and 'waitingForFocus=null;playWhenReady=false' in player
assert 'putExtra("journalId"' in player and 'getStringExtra("file' not in player
watch=(src/'JournalPlayback.java').read_text('utf8')
button=(src/'RecorderButton.java').read_text('utf8')
assert 'getBoolean("journal_play",false)' in watch
assert 'JournalPolicy.origin(' in watch and 'JournalPolicy.track(' in watch
assert 'JournalPolicy.menu(' in watch and 'JournalPolicy.quiet(' in button
assert 'getBoolean("journal_list",false)' in watch
assert 'FLAG_ACTIVITY_NO_ANIMATION' in button and 'makeCustomAnimation(this,0,0)' in button
assert 'overrideActivityTransition(' in player
assert 'MediaSessionManager' in watch and 'getActiveSessions(' in watch
assert 'android:exported="false"' in (root/'single/AndroidManifest.xml').read_text('utf8').split('local.pura.Player')[1].split('/>')[0]
assert 'PKG.contentEquals' in button and 'JournalPolicy.fresh(' in button
for token in ('performGlobalAction(', 'dispatchGesture(', 'getContentDescription(', 'getText(', 'dispatchMediaKeyEvent(', 'Log.', 'ProcessBuilder(', 'Runtime.getRuntime('):
    assert token not in watch+button,token
# // TEST: no access menu below the list. Settings retains first-time and existing grants.
assert player.count('forget=action(bottom,UiText.t("Доступ")')==1
assert 'if(!App.CATALOG)forget=action(bottom,UiText.t("Доступ")' in player
assert 'root.post(' in player and 'forget.post(' not in player
assert 'active||(App.CATALOG&&pick.getVisibility()!=View.VISIBLE)' in player
assert 'putExtra("manageAccess",true)' in (src/'SettingsHub.java').read_text('utf8')
assert 'if(folder==null)choose();else access();' in player
assert 'pick=action(bottom,UiText.t("Выбрать CallRecord")' in player
# // TEST: start the exact verified original before touching the rest of the folder.
load=player.split("private void load(){",1)[1].split("private boolean inCall()",1)[0]
assert load.index("firstJournalRow(")<load.index("getContentResolver().query(")
assert "media==null" in load and "journal!=first" in load
assert "current!=null" in load and "closeTrack()" in load
assert 'getActivePlaybackConfigurations()' in watch and 'JournalPolicy.onlyRecorder(' in watch
assert "JournalPolicy.awaitStop(" in button and 'unavailable("still-playing")' in button
early=player.split("private Row firstJournalRow(",1)[1].split("private void load()",1)[0]
assert 'CatalogStore.indexedOriginal(' in early and 'JournalPolicy.match(' in early
assert 'if(early!=null&&!found.contains(early))' in load and "found.add(early)" in load
print('PASS: private one-shot journal entry, optional, no global actions or UI text')
