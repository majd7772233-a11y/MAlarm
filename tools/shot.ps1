param(
    [Parameter(Mandatory = $true)][string]$Name,
    [int]$MaxWidth = 540,
    [string]$Serial = $env:MALARM_SERIAL
)
if (-not $Serial) { throw "Set MALARM_SERIAL to the adb device/address (kept out of the repo)." }
$adb = 'C:\ADB\adb.exe'
$root = Join-Path $PSScriptRoot '..\production\qa\evidence'
$png = Join-Path $root ($Name + '.png')
cmd /c "`"$adb`" -s $Serial exec-out screencap -p > `"$png`""
python (Join-Path $PSScriptRoot 'shrink.py') $png $MaxWidth
