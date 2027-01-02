# FIX: keep this file UTF-8 with BOM for Windows PowerShell 5.1.
param([Parameter(Mandatory=$true)][string]$Apk,[Parameter(Mandatory=$true)][string]$PlatformTools)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot
$compiler="$env:WINDIR\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
if(!(Test-Path $compiler)){throw 'Windows x64 with .NET Framework 4.8 required'}
$d=Join-Path $root 'work\windows'
New-Item $d -ItemType Directory -Force | Out-Null
# FIX: bind the helper to the exact trusted local build as well as the public 1.4.0.
$sha=(Get-FileHash $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
$source=(Get-Content -Raw -Encoding UTF8 "$PSScriptRoot\PuraStart.cs").Replace('PREVIEW_DIGEST',$sha)
$tools=Join-Path $d "platform-tools"
New-Item $tools -ItemType Directory -Force|Out-Null
$map=@{'adb.exe'='ADB_DIGEST';'AdbWinApi.dll'='API_DIGEST';'AdbWinUsbApi.dll'='USB_DIGEST';'libwinpthread-1.dll'='THREAD_DIGEST'}
foreach($file in $map.Keys){
 $f=Join-Path $PlatformTools $file
 if($file -eq 'libwinpthread-1.dll' -and !(Test-Path -LiteralPath $f)){
  $source=$source.Replace(',"THREAD_DIGEST"','').Replace(',"libwinpthread-1.dll"','')
  continue
 }
 $source=$source.Replace($map[$file],(Get-FileHash -LiteralPath $f).Hash.ToLowerInvariant())
 Copy-Item -LiteralPath $f -Destination $tools
}
[IO.File]::WriteAllText("$d\PuraStart.cs",$source,[Text.UTF8Encoding]::new($true))
$flags=@('/nologo','/utf8output','/codepage:65001','/optimize+','/r:System.Windows.Forms.dll','/r:System.Drawing.dll','/r:System.Net.Http.dll','/r:System.Web.Extensions.dll','/r:System.IO.Compression.dll')
# // TEST: inert metadata fixture, never bundled or launched.
[IO.File]::WriteAllText("$d\TestRelease.cs",'[assembly:System.Reflection.AssemblyProduct("Pura Start")][assembly:System.Reflection.AssemblyVersion("2.3.0.0")][assembly:System.Reflection.AssemblyFileVersion("2.3.0.0")][assembly:System.Reflection.AssemblyInformationalVersion("2.3.0")] class Fixture{static void Main(){}}')
& $compiler @flags /target:exe "/out:$d\TestRelease.exe" "$d\TestRelease.cs"
if($LASTEXITCODE){throw 'Windows test fixture'}
& $compiler @flags /target:exe /main:StartTest "/out:$d\StartTest.exe" "$d\PuraStart.cs" "$PSScriptRoot\StartInstaller.cs" "$PSScriptRoot\StartTest.cs"
if($LASTEXITCODE){throw 'Windows compile'}

# // TEST: run offscreen light and dark form measurements at 96, 144 and 192 DPI.
& "$d\StartTest.exe"
if($LASTEXITCODE){throw 'Windows tests'}
& $compiler @flags /target:winexe "/out:$d\PuraStart.exe" "$d\PuraStart.cs" "$PSScriptRoot\StartInstaller.cs"
if($LASTEXITCODE){throw 'Windows build'}
Get-FileHash "$d\PuraStart.exe"
# FIX: ship the helper at the ZIP root. Google distributes the platform-tools separately.
$readme=@'
Pura Start 2.2.0 · 2202 · Windows x64, .NET Framework 4.8

Русский
По умолчанию действует язык системы. На компьютере нажми глобус вверху справа.
На телефоне открой Pura → четыре точки → Настройки → Язык. Выбор независимый.
В меню «Обновления» выбери ручную проверку, уведомления или автоматическое скачивание.
Проверка при запуске раз в сутки. GitHub видит сетевой адрес. Файлы и отчёты не передаются.
После подтверждения Pura Start проверит ZIP, заменит только EXE и откроет новое окно.
Настройка обновлений телефона независимая. Перед установкой заверши сопряжение.

1. Распакуй этот архив в отдельную папку. Если у тебя уже есть Platform Tools 37.0.1,
   можно заменить только PuraStart.exe рядом с папкой platform-tools.
2. Для новой установки ознакомься с условиями Google на https://developer.android.com/tools/releases/platform-tools
   и открой ссылку Google Platform Tools 37.0.1 из этого архива.
   Распакуй папку platform-tools целиком рядом с PuraStart.exe.
   В одной папке должны быть PuraStart.exe и platform-tools\adb.exe.
3. Установи Pura на телефон и разреши подключение в приложении.
   Проверь «Для разработчиков», «Отладка по USB» и «Разрешить отладку по USB в режиме „Только зарядка“».
   При включённой отладке ранее авторизованный компьютер может получить доступ даже при зарядке.
   Подключай телефон только к доверенному ПК и подтверждай отладку только для него.
4. Выбери «Только зарядка». В запросе Huawei PC Manager нажми «ОТМЕНА».
   Если активен сетевой режим RNDIS, отключи связь с PC Manager, USB-модем и трансляцию экрана.
5. Запусти PuraStart.exe. Дождись «Готово к записи», отключи кабель и через 30 секунд
   проверь «Служба на связи» в Pura → четыре точки → Диагностика.
   В Pura 2.2.0 виден способ запуска. Основной — setsid, резервный — nohup.
   Подключение кабеля само по себе не меняет способ запуска уже работающей службы.

При сбое нажми «Скопировать отчёт» в Pura Start. На телефоне та же кнопка находится
в разделе «Диагностика». В отчётах нет кодов, номеров или аудио. Отправки нет.

Необязательно, только для Pura 2.2.0. Чтобы восстанавливать службу после загрузки без ПК,
нажми «Настроить Wi-Fi» в своей защищённой сети. Проверь адрес точки по роутеру.
Потребуется право менять системные настройки, а после сопряжения приложение сможет
выполнять действия с правами ADB. Доверие Android к точке и ключу сохраняется отдельно.
Пока настройка идёт, оставь кабель подключённым. Не передавай код и не публикуй его.
На главной Pura нажми «Связать». Если запроса нет, открой
четыре точки → Настройки → Автозапуск по Wi-Fi и введи десять цифр с ПК. Дождись результата на телефоне.
Нажми «Завершить» на ПК и проверь отключение отладки
по Wi-Fi. Для отмены отключи автозапуск в Pura и нажми «Отозвать доступ» в Pura Start.
Без настроенного Wi-Fi после перезагрузки повтори запуск через USB.
Во время использования Pura на некоторых прошивках нужно оставлять все три переключателя включёнными.
Когда закончишь пользоваться Pura, отключи отладку.

English
Both apps follow the system by default. Change the PC language using the globe at the
top right. On the phone, use Pura → four dots → Settings → Language. Choices are independent.
Choose Manual, Notify me or Download automatically in Updates. Checks run at startup once a day.
GitHub sees your IP address. No files or reports are sent. Confirm installation after pairing.
Pura Start verifies the ZIP, replaces only its EXE and restarts. Phone settings are independent.

1. Extract this ZIP to a folder. If you have Platform Tools 37.0.1, replace PuraStart.exe
   next to your platform-tools folder.
2. For a first installation, review Google's terms at https://developer.android.com/tools/releases/platform-tools
   and open the Google Platform Tools 37.0.1 shortcut included here. Extract the entire
   platform-tools folder next to PuraStart.exe. Check that platform-tools\adb.exe exists.
3. Install Pura on the phone and allow connection. Enable Developer options, USB debugging
   and Allow ADB debugging in charge only mode. Only authorize your own trusted PC.
   Previously authorized computers can access the phone even while charging.
4. Choose Charge only. Select CANCEL when Huawei PC Manager offers to connect.
   If RNDIS is active, disconnect PC Manager, USB tethering and screen sharing.
5. Run PuraStart.exe. Wait for Ready to record. Unplug USB and after 30 seconds check
   Pura → four dots → Diagnostics for Service connected. Pura 2.2.0 shows the original
   launch method (setsid or the nohup fallback). Reconnecting USB does not change it.

For support, select Copy report in Pura Start and in Diagnostics on your phone.
Reports exclude pairing codes, phone numbers and audio. Nothing is sent automatically.

Optional Wi-Fi auto-start requires the matching 2202 APK. On your secure home network,
select Set up Wi-Fi and check the access point address against your router. This grants
system settings access and allows local ADB shell actions after pairing. Android stores
trust for the network and key separately. Keep USB connected. Do not share the code.
Tap Pair on the Pura home screen. If you see no prompt, open the four dots → Settings →
Wi-Fi auto-start and enter all ten digits from the PC. Wait for the result on your phone.
Select Finish on your PC and verify wireless debugging is off. To undo, turn off auto-start
in Pura, then select Revoke access on your PC. Without Wi-Fi setup, repeat USB startup
after restarting your phone. On some firmware all three developer switches must stay
enabled while using Pura. Turn off debugging when you stop using Pura.
'@
$utf8=[Text.UTF8Encoding]::new($true)
$names=@('PuraStart.exe','README.txt','Google Platform Tools 37.0.1.url')
[IO.File]::WriteAllText("$d\$($names[1])",$readme,$utf8)
[IO.File]::WriteAllText("$d\$($names[2])","[InternetShortcut]`r`nURL=https://dl.google.com/android/repository/platform-tools_r37.0.1-win.zip`r`n",[Text.Encoding]::ASCII)
$sums=foreach($name in $names){(Get-FileHash -LiteralPath "$d\$name" -Algorithm SHA256).Hash.ToLowerInvariant()+'  '+$name}
[IO.File]::WriteAllLines("$d\SHA256SUMS.txt",[string[]]$sums,[Text.UTF8Encoding]::new($false))
$names+='SHA256SUMS.txt'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip="$d\PuraStart-2.2.0-Windows-x64.zip"
$file=[IO.File]::Create($zip)
try{
 $archive=[IO.Compression.ZipArchive]::new($file,[IO.Compression.ZipArchiveMode]::Create,$true,[Text.Encoding]::UTF8)
 try{
  foreach($name in $names){[void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,"$d\$name",$name)}
 }finally{$archive.Dispose()}
}finally{$file.Dispose()}
# // TEST: exactly four top-level entries, with the tested binary and no bundled ADB or APK.
$archive=[IO.Compression.ZipFile]::OpenRead($zip)
try{
 if($archive.Entries.Count -ne 4 -or (Compare-Object $names @($archive.Entries.FullName))){throw 'ZIP layout'}
 foreach($item in $archive.Entries){
  $stream=$item.Open()
  try{
   $hash=(Get-FileHash -InputStream $stream -Algorithm SHA256).Hash
   if($hash -ne (Get-FileHash -LiteralPath "$d\$($item.Name)" -Algorithm SHA256).Hash){throw 'ZIP entry'}
  }finally{$stream.Dispose()}
 }
}finally{$archive.Dispose()}
Get-FileHash -LiteralPath $zip
