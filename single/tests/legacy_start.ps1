# // TEST: check the shipped 2.1.0 Windows binary offline. No USB calls, UI or changes to the archive.
param([string]$Release='work\release2103\public',[string]$Apk='work\Pura-2.1.1-2110.apk')
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=Join-Path $Release 'PuraStart-2.1.0-Windows-x64.zip'
if((Get-FileHash -LiteralPath $zip).Hash -ne 'd69b21c304ae595bd1f5f9a90a63401b25099fbcb7247fdf3b549ed11c37d672'){throw 'Not the released ZIP'}
$archive=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $zip).Path)
$bytes=[IO.MemoryStream]::new()
try{
    $stream=$archive.GetEntry('PuraStart.exe').Open()
    try{$stream.CopyTo($bytes)}finally{$stream.Dispose()}
    $binary=[Reflection.Assembly]::Load($bytes.ToArray())
}finally{$archive.Dispose();$bytes.Dispose()}
$activation=$binary.GetType('Activation',$true)
$old=(Get-FileHash -LiteralPath (Join-Path $Release 'Pura-2.1.0.apk')).Hash.ToLowerInvariant()
$new=(Get-FileHash -LiteralPath $Apk).Hash.ToLowerInvariant()
if($old -eq $new -or $activation.GetField('Preview').GetRawConstantValue() -ne $old){throw 'Wrong test inputs'}
# // TEST: the existing Start(hash) and Wi-Fi guards accept only known, pinned APKs.
if(!$activation.GetMethod('Start').Invoke($null,@($old)).Contains($old)){throw 'Missing USB hash check'}
$rejected=$false
try{$null=$activation.GetMethod('Start').Invoke($null,@($new))}
catch{if($_.Exception.GetBaseException() -isnot [InvalidOperationException]){throw};$rejected=$true}
$valid=$binary.GetType('WifiWizard',$true).GetMethod('Valid',[Reflection.BindingFlags]'Static,NonPublic')
if(!$rejected -or !$valid.Invoke($null,@('device',$old)) -or $valid.Invoke($null,@('device',$new))){throw 'Unexpected Windows compatibility'}
'PASS: published Start accepts 2103 and rejects 2110 for direct USB launch and new Wi-Fi pairing'
