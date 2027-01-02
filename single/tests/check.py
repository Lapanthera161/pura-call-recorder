# // TEST: check the shipped DEX and manifest, not just Java source.
from pathlib import Path
import sys, subprocess, zipfile, xml.etree.ElementTree as ET
p=Path(__file__).resolve().parents[1]
# // TEST: Windows PowerShell 5.1 needs a BOM to parse the Russian filenames and ZIP readme.
assert (p.parent/'windows/Build.ps1').read_bytes().startswith(b'\xef\xbb\xbf')
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse(p/'AndroidManifest.xml').getroot()
app=m.find('application')
# // TEST: check both resource sets and minimum text and button contrast.
assert app.get(a+'theme')=='@style/PuraTheme'
def lum(hexcolor):
    c=[int(hexcolor[i:i+2],16)/255 for i in (1,3,5)]
    return sum(k*(v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4) for k,v in zip((.2126,.7152,.0722),c))
for night in (False,True):
    path=p.parent/'res'/('values-night' if night else 'values')/'pura_theme.xml'
    root=ET.parse(path).getroot()
    # // TEST: configure icons in the theme, before the first DecorView exists.
    for attr in ('windowLightStatusBar','windowLightNavigationBar'):
        assert root.find("style/item[@name='android:"+attr+"']").text==str(not night).lower()
    colors={n.get('name'):lum(n.text) for n in root.findall('color')}
    assert (colors['paper']<.1)==night
    assert root.find('style').get('parent')=='@android:style/Theme.Material.'+('' if night else 'Light.')+'NoActionBar'
    x,y=sorted([colors['track'],colors['card']])
    assert (y+.05)/(x+.05)>=3.0
    for fg,bg in [('ink','paper'),('sub','paper'),('ink','card'),('sub','card'),('accent','card'),('accent','paper'),('accent','soft'),('danger','card'),('on_action','action')]:
        x,y=sorted([colors[fg],colors[bg]])
        assert (y+.05)/(x+.05)>=4.5,(fg,bg)
assert 'getInsetsController(' not in (p.parent/'src/PuraColors.java').read_text(encoding="utf-8")
# // TEST: optional contacts, optional read-only call history, GitHub update check.
assert [x.get(a+'name') for x in m.findall('uses-permission')]==['android.permission.READ_CONTACTS','android.permission.READ_CALL_LOG','android.permission.INTERNET','android.permission.ACCESS_NETWORK_STATE','android.permission.ACCESS_WIFI_STATE','android.permission.RECEIVE_BOOT_COMPLETED','android.permission.WRITE_SECURE_SETTINGS','android.permission.RECORD_AUDIO','android.permission.REQUEST_INSTALL_PACKAGES']
updates=(p/'src/Updates.java').read_text(encoding="utf-8")
assert 'getBoolean("daily",false)' in updates and 'setInstanceFollowRedirects(false)' in updates
assert 'api.github.com/repos/' in updates and 'Lapanthera161/pura-call-recorder' in updates
assert not any(k in updates for k in ('getPhone','getDeviceId','getSubscriberId','getFilesDir','getContentResolver','getOutputStream','getExternalStorageDirectory'))
assert not any('openConnection(' in f.read_text(encoding='utf-8') for f in (p/'src').glob('*.java') if f.name!='Updates.java')
# // TEST: one private read-only APK provider, signer and downgrade checks.
delivery=(p/'src/UpdateFile.java').read_text('utf-8')
provider=app.find("provider[@"+a+"name='local.pura.UpdateFile']")
assert provider.get(a+'exported')=='false' and provider.get(a+'grantUriPermissions')=='true'
assert 'MODE_READ_ONLY' in delivery and 'getApkContentsSigners()' in delivery and 'getLongVersionCode()' in delivery
assert 'REQUEST_INSTALL_PACKAGES' in (p/'AndroidManifest.xml').read_text('utf-8')
assert 'release.getBoolean("prerelease")' in updates and 'MessageDigest' in updates
assert 'canRequestPackageInstalls()' in updates and 'App.self.busy' in updates
# // TEST: calendar drafts require a user gesture and never write events or share a transcript.
notes=(p/'asr/TranscriptActivity.java').read_text('utf-8')
# // TEST: no preview cutoff, no raw audio or contact fields in saved transcripts.
engine=(p/'asr/SpeechEngine.java').read_text('utf-8')
# // TEST: apply the same typography to restored lines and summary quotes.
# // TEST: group before pagination, retain the original lines for quotes and corrections.
assert 'paragraphs(result.lines)' in notes and 'result.lines.subList(start,end)' not in notes
assert 'Punctuation.format(block.text(result.lines))' in notes and 'excerpt(Punctuation.format(l.text))' in notes
assert 'edit(block)' in notes and 'result.lines.get(block.from)' in notes
assert '!group && result.count>2' in notes and 'result.pair(' in notes
assert 'TooLong' not in engine and 'SpeechWindows' in engine and 'transcribe(' in engine
assert 'TranscriptStore' in notes and 'result.notes' in notes and 'до закрытия экрана' not in notes
storage=(p/'asr/TranscriptStore.java').read_text('utf-8')
assert 'finishWrite(' in storage and 'failWrite(' in storage and 'CatalogStore.fingerprint(' in storage
assert 'getNoBackupFilesDir(' in (p.parent/'src/CatalogStore.java').read_text('utf-8')
assert 'CatalogStore.forgetTranscript(' in (p.parent/'src/Player.java').read_text('utf-8')
assert 'CallDates.find(' not in notes
assert 'расшифровки и конспекты' in (p.parent/'src/Player.java').read_text('utf-8')
for kind in ('TranscriptData','TranscriptStore'):
    saved='\n'.join(line for line in (p/('asr/'+kind+'.java')).read_text('utf-8').splitlines() if not line.lstrip().startswith('//'))
    assert not any(x in saved for x in ('contact','writeUTF(','writeObject(','float[][]','writeChars('))
assert 'Intent.ACTION_INSERT' in notes and 'vnd.android.cursor.dir/event' in notes and 'CalendarContract.Events.CONTENT_URI' in notes
assert 'getContentResolver().insert' not in notes and 'CalendarContract.Events.DESCRIPTION' not in notes
assert not any('CALENDAR' in x.get(a+'name') for x in m.findall('uses-permission'))
assert not m.findall('queries')
# // TEST: opt-in and fail closed. Keep names outside persistent storage and dialer policy.
names=(p.parent/'src/ContactNames.java').read_text(encoding='utf-8')
player=(p.parent/'src/Player.java').read_text(encoding='utf-8')
assert 'getBoolean("showContacts",false)&&canReadNames()' in player
assert 'lookup!=signal||!foreground||!namesAllowed()' in player
assert 'Показать имена из контактов' in player and 'Скрыть имена из контактов' in player
assert 'PhoneLookup.CONTENT_FILTER_URI' in names and 'n.equals(Tracks.caller(' in names
assert not any(k in names for k in ('Log.', 'SharedPreferences','openConnection','CallLog','getOutputStream'))
# // TEST: both phone book spellings use the same local identity, no write or redirection.
assert 'Tracks.spellings(' in names and 'Все записи номера' in player
assert not any('WRITE_CONTACTS' in str(e.attrib) or 'WRITE_CALL_LOG' in str(e.attrib) or 'CALL_REDIRECTION' in str(e.attrib) for e in m.iter())
assert 'ContactNames' not in (p/'src/App.java').read_text(encoding='utf-8')
# // TEST: opt-in shortcut restricted to Huawei Recorder, no interaction with other apps.
service=app.find("service[@"+a+"name='local.pura.RecorderButton']")
assert service.get(a+'permission')=='android.permission.BIND_ACCESSIBILITY_SERVICE'
# // TEST: one settings entry, same opt-in service identity and both independent preferences.
assert service.get(a+'label')=='@string/pura_shortcuts'
hub=(p/'src/SettingsHub.java').read_text(encoding="utf-8")
# // TEST: help for a missing Huawei icon must distinguish dialing from an existing recording.
assert all(t in hub for t in ('Значок ▶', 'через 8', '+7', 'Все записи номера'))
# // TEST: help always points to the new destinations.
assert 'Мои записи' not in hub and 'Мои записи' not in (p/'src/RecorderButton.java').read_text('utf8')
for file in ['Build.ps1','PuraStart.cs']:
    helper=(p.parent/'windows'/file).read_text('utf8')
    assert 'Pura → четыре точки → Диагностика' in helper
    assert 'четыре точки → Настройки → Автозапуск по Wi-Fi' in helper
assert 'Переходы из вызовов' in hub and 'Кнопка в «Диктофоне»' not in hub
assert 'JournalPlayback.enable(' in hub and 'JournalPlayback.enableList(' in hub
assert 'ACTION_ACCESSIBILITY_SETTINGS' in hub and 'не читает текст' in hub
assert app.find("activity[@"+a+"name='local.pura.SettingsHub']").get(a+'exported')=='false'
# // TEST: the wizard is private. No unsolicited setup from a journal entry, shared number or USB helper.
assert app.find("activity[@"+a+"name='local.pura.FirstSetup']").get(a+'exported')=='false'
entry=(p/'src/Home.java').read_text(encoding="utf-8")
assert 'Intent.ACTION_MAIN.equals(launch.getAction())' in entry
assert 'launch.hasCategory(Intent.CATEGORY_LAUNCHER))FirstSetup.offer(this)' in entry
setup=(p/'src/FirstSetup.java').read_text(encoding="utf-8")
assert 'SettingsHub.openAccess(' in setup and 'RecorderButton.connected' in setup
# // TEST: direct details only when allowed, fail back to the standard Android page.
assert 'android.settings.ACCESSIBILITY_DETAILS_SETTINGS' in hub and 'Intent.EXTRA_COMPONENT_NAME' in hub
assert 'requestPermissions(' in setup and 'SetupPolicy.batch(' in setup
assert 'Settings.Secure.put' not in hub and 'explain();' not in setup
# // TEST: collect only system flags on disconnection and forget the snapshot when clearing events.
history=(p/'src/ServiceJournal.java').read_text(encoding="utf-8")
assert 'powerAtLoss' in history and 'isPowerSaveMode' in history and 'isBackgroundRestricted' in history
assert 'remove("powerAtLoss")' in history and 'sampleLoss(' in history
report=(p/'src/SetupReport.java').read_text(encoding="utf-8")
# // TEST: a failed first attempt must be visible even when sync remains off.
sync=(p/'src/HuaweiSync.java').read_text(encoding='utf-8')
screen=(p/'src/DiagnosticsActivity.java').read_text(encoding='utf-8')
assert 'a.summary.report()' in report and 'app.summary.report()' in screen, 'Missing Huawei sync diagnostics'
assert 'app.summary.clearReport()' in screen
assert 'getMessage()' not in sync and 'Log.' not in sync
assert 'обновить подпись Huawei' not in sync
assert 'подпис' not in (p/'src/RecordingSettings.java').read_text(encoding='utf-8')
for field in ('isPowerSaveMode','isBackgroundRestricted','isIgnoringBatteryOptimizations','allow_charging_adb','READ_CALL_LOG','READ_CONTACTS','RecorderButton.connected','WifiRecovery','getHistoricalProcessExitReasons'):
    assert field in report,field
for unsafe in ('getSSID','getBSSID','getLine1Number','getSubscriberId','getDescription()','getMessage()','getSerial('):
    assert unsafe not in report,unsafe
handoff=(p/'src/WifiOffer.java').read_text(encoding="utf-8")
assert 'FLAG_SECURE' in handoff and 'WifiPolicy.offer(' in handoff
assert all(k not in handoff for k in ('putExtra(', 'getSharedPreferences', 'Log.', 'Clipboard', 'System.out'))
assert 'Binder.getCallingUid()' in (p/'src/Bridge.java').read_text(encoding='utf-8')
assert 'Settings.Secure.put' not in setup and 'WifiRecovery.enable' not in setup
assert 'Мастер настройки' in hub and 'FirstSetup.class' in hub

config=ET.parse(p.parent/'res/xml/pura_recorder_access.xml').getroot()
assert config.get(a+'packageNames')=='com.huawei.soundrecorder'
assert config.get(a+'canPerformGestures')=='false'
button=(p/'src/RecorderButton.java').read_text(encoding="utf-8")
assert all(key not in button for key in ('getText(','getContentDescription(','dispatchGesture(','performGlobalAction('))
# // TEST: a tap must dismiss the empty Huawei task before opening Player, never during playback.
assert 'button.setOnClickListener(v->closeAndOpen())' in button
# // TEST: manual tap and scoped, opt-in journal entry share a single toolbar action.
assert 'chosen=choice;closeAndOpen();' in button and 'chosen==null||chosen.file==null?playing():!playing()' in button
assert 'JournalPlayback.CONTACTS.contentEquals(next.getPackageName())' in button
assert button.count('closeAndOpen()')==3 and button.count('performAction(')==1
tap=button.split('private void closeAndOpen(){',1)[1].split('\n    }',1)[0]
assert tap.index('eligible(')<tap.index('PhonePolicy.close(')<tap.index('arrow.performAction(AccessibilityNodeInfo.ACTION_CLICK)')<tap.index('ui.postDelayed(open')
assert button.count('startActivity(')==1 and 'isMusicActive()' in button
assert 'Закрыть и открыть в Pura' in button
assert 'Диспетчер запуска' in (p/'src/SettingsHub.java').read_text(encoding="utf-8")
assert 'getBoolean("on",false)' in (p/'src/HuaweiSync.java').read_text(encoding="utf-8")
# // TEST: a standalone app_process has no TelephonyServiceManager by default.
server=(p/'src/SingleServer.java').read_text(encoding="utf-8")
assert server.index('initializeMainlineModules')<server.index('thread.getMethod("systemMain")')
bridge=(p.parent/'src/PhoneBridge.java').read_text(encoding="utf-8")
assert 'getCallStateForSubscription' in bridge and 'getActiveSubscriptionInfoList' in bridge
assert 'getContentProviderExternal' in bridge and 'removeContentProviderExternal' in bridge
assert 'enable_record_auto_key' in bridge and 'getContentResolver()' not in bridge
# // TEST: one fixed key only. Creation must require the second dialog and a live service.
settings=(p/'src/RecordingSettings.java').read_text(encoding="utf-8")
assert 'if(app.summary.requestEnable())offerCreate();' in settings
assert 'setOnDismissListener(d->app.summary.cancelCreate())' in settings
assert settings.count('app.summary.create()')==1 and 'Создать и проверить' in settings
assert 'Secure.getUriFor(FLAG)' in bridge and '"DELETE_secure"' in bridge
assert 'cursor.getCount()==0' in bridge and 'result_rows_deleted' in bridge
assert 'getViewIdResourceName()' in button and 'call_record_list_fragment_id' in button
# // TEST: only the app can view the local event history.
assert app.find("activity[@"+a+"name='local.pura.DiagnosticsActivity']").get(a+'exported')=='false'
assert not any(k in (p/'src/ServiceJournal.java').read_text(encoding="utf-8") for k in ('getLine1Number','getSubscriberId','Log.','getSerial('))
# // TEST: Android ignores row-level direction without this application flag.
assert app.get(a+'supportsRtl')=='true'
# // TEST: entry points use a private player, Android protects the quick settings service.
tile=app.find("service[@"+a+"name='local.pura.JournalTile']")
assert tile is not None and tile.get(a+'permission')=='android.permission.BIND_QUICK_SETTINGS_TILE'
assert tile.find('intent-filter/action').get(a+'name')=='android.service.quicksettings.action.QS_TILE'
home=app.find("activity[@"+a+"name='local.pura.Home']")
actions={x.get(a+'name') for x in home.findall("intent-filter/action")}
assert actions=={'android.intent.action.MAIN','android.intent.action.SEND','android.intent.action.PROCESS_TEXT'}
assert {x.get(a+'mimeType') for x in home.findall("intent-filter/data")}=={'text/plain'}
assert "getPrimaryClip(" not in (p/'src/Home.java').read_text(encoding="utf-8")
assert 'getBoolean("directions",false)&&canReadCalls()' in player
assert 'signal!=directions||!foreground||!directionsAllowed()' in player
assert 'stamp.setCompoundDrawablesRelativeWithIntrinsicBounds(badge,null,null,null)' in player
directions=(p.parent/'src/CallDirections.java').read_text(encoding='utf-8')
assert 'Calls.NUMBER,Calls.DATE,Calls.DURATION,Calls.TYPE' in directions
assert not any(k in directions for k in ('Log.d(', '.insert(', '.update(', '.delete(', 'SharedPreferences','openConnection'))
for name in ('incoming','outgoing'):
    assert ET.parse(p.parent/'res/drawable'/('pura_'+name+'.xml')).getroot().get(a+'width')=='16dp'
assert all('CallLog' not in f.read_text(encoding='utf-8') for f in (p/'src').glob('*.java'))
alias=app.find('activity-alias')
assert alias.get(a+'name')=='com.android.phone.recorder.autorecord.AutoRecordCall'
assert alias.get(a+'targetActivity')=='local.pura.RecordingSettings'
assert alias.get(a+'permission')=='android.permission.MODIFY_PHONE_STATE'
assert app.find("activity[@"+a+"name='local.pura.RecordingSettings']").get(a+'exported')=='false'
assert app.find('service/intent-filter/action').get(a+'name')=='com.android.phone.action.voiceRecoderService'
assert m.get('package')=='com.huawei.phone.recorder' and m.get(a+'versionCode')=='2212' and m.get(a+'versionName')=='2.2.1'
assert app.get(a+'allowBackup')=='false'
assert len(app.findall('provider'))==2
assert app.find('provider').get(a+'permission')=='android.permission.INTERACT_ACROSS_USERS_FULL'
assert app.find('service').get(a+'permission')=='android.permission.MODIFY_PHONE_STATE'
assert not any(x.get(a+'exported')=='true' and x.get(a+'name')!='local.pura.Home' and not x.get(a+'permission') for x in app)
assert app.find("activity[@"+a+"name='local.pura.Player']").get(a+'exported')=='false'
src='\n'.join(f.read_text(encoding="utf-8") for f in (p/'src').glob('*.java'))
for bad in ('Runtime.getRuntime','ProcessBuilder','AutoStart.send','MANAGE_DEBUGGING','setGlobalSetting','AudioRecord','startForegroundService'):
    assert bad not in src,bad
# // TEST: only the opt-in task may change the wireless flag. Never toggle developer or USB debugging.
for f in (p/'src').glob('*.java'):
    data=f.read_text('utf-8')
    if f.name!='WifiRecovery.java':assert 'Settings.Global.put' not in data and 'adb_wifi_enabled' not in data
    assert 'Settings.Global.putInt(' not in data.replace('Settings.Global.putInt(a.getContentResolver(),WIRELESS,','')
assert 'Binder.getCallingUid()' in src and 'linkToDeath' in src and 'pingBinder()' in src
if len(sys.argv)>1:
    path=sys.argv[1]
    with zipfile.ZipFile(path) as z:
        assert not z.testzip()
        assert not any(t.lower().endswith(('.apk','.jks','.p12','.m4a','.wav')) for t in z.namelist())
        # // TEST: check packaged models and private screens on the installed ABI.
        for item in ['segment.onnx','voice.onnx','giga.onnx','tokens.txt']:
            assert z.getinfo('assets/speech/'+item).file_size>100
        for name in ['GigaAM-LICENSE.txt','pyannote-LICENSE.txt','ONNXRuntime-MIT.txt','Speech-Components.txt','Shizuku-Apache-2.0.txt']:
            assert z.read(name)==(p.parent/'notices'/name).read_bytes()
        assert 'lib/arm64-v8a/libsherpa-onnx-jni.so' in z.namelist()
        dex=b''.join(z.read(k) for k in z.namelist() if k.endswith('.dex'))
        for screen in ['VoiceSetup','TranscriptActivity']:
            assert ('local/pura/'+screen+';').encode() in dex
            assert app.find("activity[@"+a+"name='local.pura."+screen+"']").get(a+'exported')=='false'
        for file in (p/'asr').glob('*.java'):
            speech=file.read_text('utf-8')
            assert not any(k in speech for k in ('java.net.', 'openOutputStream(', 'getExternalStorageDirectory','android.util.Log'))
            if file.stem!='VoiceSetup':assert 'AudioRecord' not in speech
        for t in (b'local/pura/SingleServer;',b'local/pura/AudioWorker;',b'local/pura/Player;',b'com/android/phone/recorder/RecorderServer;',b'moe/shizuku/server/IShizukuServiceConnection;'):
            assert t in dex,t
        assert b'moe.shizuku.privileged.api' not in dex
    xml=subprocess.check_output([sys.argv[2],'dump','xmltree',path,'AndroidManifest.xml']).decode('utf-8','replace')
    assert all(t not in xml for t in ('WRITE_CALL_LOG','sharedUserId','android:debuggable','ShizukuProvider'))
    # // TEST: the new binder answer must be compiled into this exact APK.
    assert b'PURA_START' in dex and b'usb-setsid' in dex and b'wifi-nohup' in dex
    assert b'local/pura/DiagnosticsActivity;' in dex and b'local/pura/DiagnosticsTest;' not in dex
    assert b'local/pura/HuaweiStatus;' in dex and b'VERIFY_DENIED' in dex and b'WRITE_DENIED' in dex
    assert all(v in dex for v in (b'MISSING',b'CREATED',b'REMOVED',b'DELETE_secure',b'enable_record_auto_key'))
    assert b'local/pura/ContactNames;' in dex and b'DialerTest;' not in dex and b'LookupTest;' not in dex
    assert b'Logic$StartGate;' in dex and b'Logic$TimerGuard;' in dex
    assert b'autoRecord' in dex and b'auto_all' in dex
    assert b'local/pura/CallGuard;' in dex and b'guard-kept' in dex and b'CallGuardTest;' not in dex
    assert '0x8a4' in xml and '2.2.1' in xml
    assert xml.count('E: uses-permission')==9 and 'android.permission.INTERNET' in xml and 'android.permission.READ_CONTACTS' in xml
    assert 'android.permission.READ_CALL_LOG' in xml and b'local/pura/CallDirections;' in dex
    # // TEST: ship the private catalog, never its test harness.
    assert b'local/pura/CatalogStore;' in dex and b'local/pura/CatalogTest;' not in dex
    assert b'local/pura/JournalTile;' in dex and 'android.permission.BIND_QUICK_SETTINGS_TILE' in xml
    assert b'local/pura/RecordingRules;' in dex and b'local/pura/RecordingSettings;' in dex
    assert 'android.permission.REQUEST_INSTALL_PACKAGES' in xml and 'android.permission.INSTALL_PACKAGES' not in xml
    assert xml.count('E: provider')==2 and xml.count('E: service')==4
print('PASS: standalone manifest, narrow bridge, fixed update URL, no manager, private player')
