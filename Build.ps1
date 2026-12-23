# Windows, JDK 17, Android SDK 35. Never fetch or store signing credentials.
param([string]$Sdk=$env:ANDROID_SDK_ROOT,[string]$Keystore)
$ErrorActionPreference='Stop'
if(!$Sdk){$Sdk=$env:ANDROID_HOME}
if(!$Sdk){throw 'Set ANDROID_SDK_ROOT or pass -Sdk'}
if($Keystore){$Keystore=(Resolve-Path -LiteralPath $Keystore).Path}
$bin=Join-Path $Sdk 'build-tools\35.0.0'
$jar=Join-Path $Sdk 'platforms\android-35\android.jar'
Push-Location $PSScriptRoot
try {
python GetDependencies.py
if($LASTEXITCODE){throw 'dependencies'}
$ver=([xml](Get-Content -LiteralPath 'AndroidManifest.xml' -Raw)).manifest.versionCode
$d="work\build$ver-"+[guid]::NewGuid().ToString("N").Substring(0,8)
New-Item -ItemType Directory -Path "$d\out" | Out-Null
function Assert-PuraBuild([string]$step){if($LASTEXITCODE){throw $step}}
$java=@(Get-ChildItem -LiteralPath 'src' -Filter '*.java').FullName
javac -encoding UTF-8 --release 11 -classpath "$jar;lib/*" -d "$d\out" $java
Assert-PuraBuild 'compile'
javac -encoding UTF-8 --release 11 -cp "$d\out" -d $d tests\LogicTest.java tests\SetupTest.java tests\TracksTest.java tests\StartupTest.java tests\DeleteRequestTest.java
Assert-PuraBuild 'compile tests'
java -cp "$d;$d\out" local.pura.DeleteRequestTest
Assert-PuraBuild 'file selection'
java -cp "$d;$d\out" local.pura.StartupTest
Assert-PuraBuild 'startup'
python tests\verify_release.py
Assert-PuraBuild 'boot permissions'
java -cp "$d;$d\out" local.pura.LogicTest
Assert-PuraBuild 'tests'
java -cp "$d;$d\out" local.pura.SetupTest
Assert-PuraBuild 'companion tests'
java -cp "$d;$d\out" local.pura.TracksTest
Assert-PuraBuild 'track tests'
python tests\player_check.py
Assert-PuraBuild 'player safety'
python tests\verify_copy.py
Assert-PuraBuild 'copy audit'
$files=@(Get-ChildItem -LiteralPath "$d\out" -Recurse -Filter '*.class').FullName+@(Get-ChildItem -LiteralPath 'lib' -Filter '*.jar').FullName
& "$bin\d8.bat" --min-api 33 --lib $jar --output $d $files
Assert-PuraBuild 'dex'
& "$bin\aapt2.exe" compile --dir res -o "$d\res.zip"
Assert-PuraBuild 'resources'
& "$bin\aapt2.exe" link -I $jar --manifest .\AndroidManifest.xml -o "$d\unsigned.apk" "$d\res.zip"
Assert-PuraBuild 'link'
Push-Location $d
try{& "$bin\aapt.exe" add unsigned.apk classes.dex; Assert-PuraBuild 'add'}finally{Pop-Location}
& "$bin\zipalign.exe" -p 4 "$d\unsigned.apk" "$d\aligned.apk"
Assert-PuraBuild 'align'
$apk=Join-Path $PSScriptRoot 'PuraRecorder110.apk'
python tests\check_context.py
Assert-PuraBuild 'context'
if($Keystore){
    & "$bin\apksigner.bat" sign --ks $Keystore --out $apk "$d\aligned.apk"
    Assert-PuraBuild 'sign'
    & "$bin\apksigner.bat" verify --verbose $apk
    Assert-PuraBuild 'signature'
}else{
    Copy-Item -LiteralPath "$d\aligned.apk" -Destination $apk
    Write-Output 'UNSIGNED artifact for testing only'
}
& "$bin\zipalign.exe" -c 4 $apk
Assert-PuraBuild 'alignment'
python tests\verify.py "$bin\aapt.exe"
Assert-PuraBuild 'manifest'
Get-FileHash -LiteralPath $apk
}finally{Pop-Location}
