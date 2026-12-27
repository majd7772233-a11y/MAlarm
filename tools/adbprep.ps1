function Connect-Tablet {
    param([string]$serial = $env:MALARM_SERIAL)
    if (-not $serial) { throw "Set MALARM_SERIAL to the adb device/address (kept out of the repo)." }
    $adb = 'C:\ADB\adb.exe'
    & $adb start-server 2>$null | Out-Null
    for ($i = 0; $i -lt 12; $i++) {
        & $adb connect $serial 2>$null | Out-Null
        Start-Sleep -Milliseconds 800
        $ok = (& $adb -s $serial shell echo ok 2>$null | Out-String).Trim()
        if ($ok -eq 'ok') { return $adb }
        Start-Sleep -Seconds 2
    }
    throw "Device $serial is not reachable via adb"
}

function Unlock-Tablet {
    param(
        [string]$adb = 'C:\ADB\adb.exe',
        [string]$serial = $env:MALARM_SERIAL,
        [string]$pin = $env:MALARM_PIN
    )
    if (-not $serial) { throw "Set MALARM_SERIAL (device address)." }
    if (-not $pin) { throw "Set MALARM_PIN (device lock PIN) in the environment for this run only." }
    & $adb -s $serial shell input keyevent KEYCODE_WAKEUP
    Start-Sleep -Milliseconds 900
    & $adb -s $serial shell input swipe 400 1120 400 300 250
    Start-Sleep -Milliseconds 1400
    & $adb -s $serial shell input text $pin
    Start-Sleep -Milliseconds 500
    & $adb -s $serial shell input keyevent 66
    Start-Sleep -Milliseconds 1500
}
