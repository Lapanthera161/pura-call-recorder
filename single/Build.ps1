# Windows, JDK 17, Android SDK 35. Output is unsigned unless -Keystore is supplied.
param([string]$Sdk=$env:ANDROID_SDK_ROOT,[string]$Keystore,[string]$PasswordVariable)
$ErrorActionPreference='Stop'
if(!$Sdk){$Sdk=$env:ANDROID_HOME}
if($Keystore){$Keystore=(Resolve-Path -LiteralPath $Keystore).Path}
$bin=Join-Path $Sdk 'build-tools\35.0.0'
$jar=Join-Path $Sdk 'platforms\android-35\android.jar'
function Assert-SingleStep([string]$step){if($LASTEXITCODE){throw $step}}
Push-Location (Split-Path $PSScriptRoot)
try {
python GetDependencies.py
Assert-SingleStep 'dependencies'
$d='work\single-'+[guid]::NewGuid().ToString('N').Substring(0,8)
New-Item -ItemType Directory -Path "$d\out" | Out-Null
python single\wifi_deps.py $d
Assert-SingleStep 'pinned Wi-Fi dependencies'
$java=@(Get-ChildItem -LiteralPath 'single\src' -Filter '*.java').FullName
$java+=@('UiText','PhonePolicy','HuaweiStatus','PhoneBridge','CallGuard','Logic','Tracks','JournalPolicy','ContactNames','CallDirections','Catalog','CatalogStore','DeleteRequest','PuraColors','Player','Conference','AudioTools','ClipPolicy','RecordingView','AudioWorker','CaptureStart','RecorderServer') | ForEach-Object {"src\$_.java"}
# FIX: release and test dependencies are kept outside the git tree.
$java+=@(Get-ChildItem -LiteralPath 'single\asr' -Filter '*.java').FullName
$kotlin=$env:PURA_KOTLIN
if(!$kotlin){$kotlin=Join-Path (Split-Path (Split-Path (Get-Command gradle).Source)) 'lib\kotlin-stdlib-1.9.23.jar'}
python single\speech_deps.py $d $kotlin
Assert-SingleStep 'pinned offline speech models and runtime'
javac -encoding UTF-8 --release 11 -classpath "$jar;lib\aidl.jar;$d\libadb.jar;$d\sherpa.jar;$kotlin" -d "$d\out" $java
Assert-SingleStep 'compile'
javac -encoding UTF-8 --release 11 -cp "$d\out" -d $d single\tests\PunctuationTest.java single\tests\CallDatesTest.java single\tests\CallNotesTest.java single\tests\SpeechRulesTest.java single\tests\TranscriptTest.java single\tests\UiTextTest.java single\tests\PlayerFeaturesTest.java single\tests\WifiPolicyTest.java single\tests\SessionTest.java single\tests\RecordingRulesTest.java single\tests\CaptureStartTest.java single\tests\CatalogTest.java single\tests\JournalTest.java single\tests\JournalPlaybackTest.java single\tests\DiagnosticsTest.java single\tests\SetupPolicyTest.java single\tests\CallGuardTest.java single\tests\PhonePolicyTest.java single\tests\ReleasePolicyTest.java
Assert-SingleStep 'compile tests'
java -cp "$d;$d\out" local.pura.CallNotesTest
Assert-SingleStep 'summary'
java -cp "$d;$d\out" local.pura.PunctuationTest
Assert-SingleStep 'Russian punctuation'
java -cp "$d;$d\out" local.pura.CallDatesTest
Assert-SingleStep 'event suggestions'
java -cp "$d;$d\out" local.pura.SpeechRulesTest
Assert-SingleStep 'offline transcript and owner'
java -Xmx64m -cp "$d;$d\out" local.pura.TranscriptTest
Assert-SingleStep 'long calls and saved notes'
java -cp "$d;$d\out" local.pura.UiTextTest
Assert-SingleStep 'language selection'
python single\tests\languages.py
Assert-SingleStep 'localized UI'
java -cp "$d;$d\out" local.pura.PlayerFeaturesTest
Assert-SingleStep 'conference and audio'
python single\tests\player_features.py
Assert-SingleStep 'player features'
java -cp "$d;$d\out" local.pura.WifiPolicyTest
Assert-SingleStep 'wifi'
python single\tests\wifi_check.py
Assert-SingleStep 'wireless consent'
java -cp "$d;$d\out" local.pura.SessionTest
Assert-SingleStep 'session'
java -cp "$d;$d\out" local.pura.RecordingRulesTest
Assert-SingleStep 'selection'
java -cp "$d;$d\out" local.pura.CaptureStartTest
Assert-SingleStep 'quiet start'
java -cp "$d;$d\out" local.pura.CatalogTest
Assert-SingleStep 'catalog'
java -cp "$d;$d\out" local.pura.JournalTest
Assert-SingleStep 'journal'
java -cp "$d;$d\out" local.pura.JournalPlaybackTest
Assert-SingleStep 'journal playback'
python single\tests\journal_check.py
Assert-SingleStep 'journal routing'
java -cp "$d;$d\out" local.pura.DiagnosticsTest
Assert-SingleStep 'service diagnostics'
java -cp "$d;$d\out" local.pura.SetupPolicyTest
Assert-SingleStep 'first launch and upgrades'
java -cp "$d;$d\out" local.pura.CallGuardTest
Assert-SingleStep 'autonomous call control'
java -cp "$d;$d\out" local.pura.PhonePolicyTest
Assert-SingleStep 'SIM and Huawei settings'
java -cp "$d;$d\out" local.pura.ReleasePolicyTest
Assert-SingleStep 'update check'
# FIX: keep d8.bat below cmd.exe's command length limit even in a long worktree.
$files=@(Get-ChildItem -LiteralPath "$d\out" -Recurse -Filter '*.class').FullName
[IO.File]::WriteAllLines((Join-Path $PWD "$d\classes.txt"),[string[]]$files,[Text.UTF8Encoding]::new($false))
& "$bin\d8.bat" --min-api 33 --lib $jar --output $d "@$d\classes.txt" lib\aidl.jar "$d\libadb.jar" "$d\spake.jar" "$d\bc.jar" "$d\conscrypt.jar" "$d\sherpa.jar" "$kotlin"
Assert-SingleStep 'dex'
& "$bin\aapt2.exe" compile --dir res -o "$d\res.zip"
Assert-SingleStep 'resources'
& "$bin\aapt2.exe" link -I $jar --manifest single\AndroidManifest.xml -o "$d\unsigned.apk" "$d\res.zip"
Assert-SingleStep 'link'
python single\wifi_deps.py $d package
Assert-SingleStep 'APK and notices'
python single\speech_deps.py $d $kotlin package
Assert-SingleStep 'package speech'
& "$bin\zipalign.exe" -P 16 -f 4 "$d\unsigned.apk" "$d\aligned.apk"
Assert-SingleStep 'align'
$apk='work\Pura-2.2.1-2211.apk'
if($Keystore){
    $opt=@()
    if($PasswordVariable){$opt=@('--ks-pass',"env:$PasswordVariable")}
    & "$bin\apksigner.bat" sign --ks $Keystore @opt --out $apk "$d\aligned.apk"
    Assert-SingleStep 'sign'
    & "$bin\apksigner.bat" verify $apk
    Assert-SingleStep 'signature'
}else{
    $apk='work\Pura-2.2.1-2211-unsigned.apk'
    Copy-Item "$d\aligned.apk" $apk
}
& "$bin\zipalign.exe" -c 4 $apk
Assert-SingleStep 'alignment'
python single\tests\check.py $apk "$bin\aapt.exe"
Assert-SingleStep 'APK'
Get-FileHash -LiteralPath $apk
}finally{Pop-Location}
