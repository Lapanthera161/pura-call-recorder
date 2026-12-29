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
$flags=@('/nologo','/utf8output','/codepage:65001','/optimize+','/r:System.Windows.Forms.dll','/r:System.Drawing.dll')
& $compiler @flags /target:exe /main:StartTest "/out:$d\StartTest.exe" "$d\PuraStart.cs" "$PSScriptRoot\StartTest.cs"
if($LASTEXITCODE){throw 'Windows compile'}

# // TEST: run offscreen light and dark form measurements at 96, 144 and 192 DPI.
& "$d\StartTest.exe"
if($LASTEXITCODE){throw 'Windows tests'}
& $compiler @flags /target:winexe "/out:$d\PuraStart.exe" "$d\PuraStart.cs"
if($LASTEXITCODE){throw 'Windows build'}
Get-FileHash "$d\PuraStart.exe"
# FIX: ship the helper at the ZIP root. Google distributes the platform-tools separately.
$readme=@'
Pura Start 2.1.0 · Windows x64, .NET Framework 4.8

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
   В Pura 2.1.0 виден способ запуска. Основной — setsid, резервный — nohup.
   Подключение кабеля само по себе не меняет способ запуска уже работающей службы.

Необязательно, только для Pura 2.1.0. Чтобы восстанавливать службу после загрузки без ПК,
нажми «Настроить Wi-Fi» в своей защищённой сети. Проверь адрес точки по роутеру.
Потребуется право менять системные настройки, а после сопряжения приложение сможет
выполнять действия с правами ADB. Доверие Android к точке и ключу сохраняется отдельно.
Пока настройка идёт, оставь кабель подключённым. Не передавай код и не публикуй его.
На телефоне открой Pura → четыре точки → Настройки → Автозапуск по Wi-Fi → Ввести код.
Введи десять цифр с компьютера. Нажми «Завершить» на ПК и проверь отключение отладки
по Wi-Fi. Для отмены отключи автозапуск в Pura и нажми «Отозвать доступ» в Pura Start.
Без настроенного Wi-Fi после перезагрузки повтори запуск через USB.
Во время использования Pura на некоторых прошивках нужно оставлять все три переключателя включёнными.
Когда закончишь пользоваться Pura, отключи отладку.
'@
$utf8=[Text.UTF8Encoding]::new($true)
$names=@('PuraStart.exe','Прочти меня.txt','Google Platform Tools 37.0.1.url')
[IO.File]::WriteAllText("$d\$($names[1])",$readme,$utf8)
[IO.File]::WriteAllText("$d\$($names[2])","[InternetShortcut]`r`nURL=https://dl.google.com/android/repository/platform-tools_r37.0.1-win.zip`r`n",[Text.Encoding]::ASCII)
$sums=foreach($name in $names){(Get-FileHash -LiteralPath "$d\$name" -Algorithm SHA256).Hash.ToLowerInvariant()+'  '+$name}
[IO.File]::WriteAllLines("$d\SHA256SUMS.txt",[string[]]$sums,[Text.UTF8Encoding]::new($false))
$names+='SHA256SUMS.txt'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip="$d\PuraStart-2.1.0-Windows-x64.zip"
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
