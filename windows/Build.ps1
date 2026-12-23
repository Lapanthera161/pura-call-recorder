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
& "$d\StartTest.exe"
if($LASTEXITCODE){throw 'Windows tests'}
& $compiler @flags /target:winexe "/out:$d\PuraStart.exe" "$d\PuraStart.cs"
if($LASTEXITCODE){throw 'Windows build'}
Get-FileHash "$d\PuraStart.exe"
