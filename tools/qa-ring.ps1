param(
    [Parameter(Mandatory = $true)][string]$Name,
    [Parameter(Mandatory = $true)][string]$Challenge,
    [string]$Difficulty = 'NORMAL',
    [string]$Serial = $env:MALARM_SERIAL,
    [int]$AlarmId = 1,
    [switch]$Snooze,
    [int]$WaitSec = 3,
    [int]$MaxWidth = 800,
    [string]$Lang = '',
    [switch]$SkipUnlock
)
if (-not $Serial) { throw "Set MALARM_SERIAL to the adb device/address (kept out of the repo)." }
$adb = 'C:\ADB\adb.exe'
$tplPath = Join-Path $PSScriptRoot 'qa-prefs-template.xml'
$tmp = Join-Path $env:TEMP 'malarm-qa-prefs.xml'
$xml = Get-Content $tplPath -Raw -Encoding UTF8
$xml = $xml -replace '&quot;challenge&quot;:&quot;[A-Z_]+&quot;', ('&quot;challenge&quot;:&quot;' + $Challenge + '&quot;')
$xml = $xml -replace '&quot;difficulty&quot;:&quot;[A-Z_]+&quot;', ('&quot;difficulty&quot;:&quot;' + $Difficulty + '&quot;')
$xml = $xml -replace '&quot;enabled&quot;:false', '&quot;enabled&quot;:true'
if ($Lang) {
    $xml = $xml -replace '&quot;language&quot;:&quot;[A-Z]+&quot;', ('&quot;language&quot;:&quot;' + $Lang + '&quot;')
}
[System.IO.File]::WriteAllText($tmp, $xml, (New-Object System.Text.UTF8Encoding($false)))

& $adb -s $Serial shell am force-stop com.magd.malarm
& $adb -s $Serial push $tmp /data/local/tmp/malarm-qa-prefs.xml 2>$null | Out-Null
& $adb -s $Serial shell chmod 644 /data/local/tmp/malarm-qa-prefs.xml
& $adb -s $Serial shell run-as com.magd.malarm cp /data/local/tmp/malarm-qa-prefs.xml /data/data/com.magd.malarm/shared_prefs/malarm_store.xml
& $adb -s $Serial shell rm -f /data/local/tmp/malarm-qa-prefs.xml
$now = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$sn = if ($Snooze) { 'true' } else { 'false' }
$launch = "am start -W -n com.magd.malarm/.RingActivity --ei alarm_id $AlarmId --ez is_snooze $sn --el fired_at $now"
if (-not $SkipUnlock) {
    if (-not $env:MALARM_PIN) { throw "Set MALARM_PIN (or pass -SkipUnlock when the device is already unlocked)." }
    # Wake, unlock and launch in ONE adb shell call: the lock screen sleeps within seconds of idle,
    # so separate adb round-trips let it fall asleep between steps.
    & $adb -s $Serial shell "input keyevent 224; sleep 1; input swipe 640 440 640 100 250; sleep 1.2; input text $($env:MALARM_PIN); sleep 0.4; input keyevent 66; sleep 1; input keyevent 224; sleep 1; $launch" 2>&1 | Select-Object -Last 1
} else {
    & $adb -s $Serial shell $launch 2>&1 | Select-Object -Last 1
}
Start-Sleep -Seconds $WaitSec
& (Join-Path $PSScriptRoot 'shot.ps1') -Name $Name -MaxWidth $MaxWidth -Serial $Serial
