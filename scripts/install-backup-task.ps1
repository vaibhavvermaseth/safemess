<#
.SYNOPSIS
Registers Windows Scheduled Task "SafeMess-Daily-DB-Backup" to check at logon
and every hour while the PC is on, saving a once-per-day zip backup of chat.db.
#>

$ErrorActionPreference = "Stop"

$TaskName = "SafeMess-Daily-DB-Backup"
$ScriptPath = Join-Path $PSScriptRoot "backup-instabox-db.ps1"

if (-not (Test-Path $ScriptPath)) {
    throw "Backup script not found at $ScriptPath"
}

$argLine = "-NoProfile -NonInteractive -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$ScriptPath`""
$action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument $argLine

$logonTrigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$logonTrigger.Delay = "PT1M"

$hourlyTrigger = New-ScheduledTaskTrigger -Once -At (Get-Date).Date -RepetitionInterval (New-TimeSpan -Hours 1)

$settings = New-ScheduledTaskSettingsSet `
    -StartWhenAvailable `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -MultipleInstances IgnoreNew `
    -ExecutionTimeLimit (New-TimeSpan -Minutes 5)

$principal = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited

Register-ScheduledTask `
    -TaskName $TaskName `
    -Action $action `
    -Trigger @($logonTrigger, $hourlyTrigger) `
    -Settings $settings `
    -Principal $principal `
    -Description "Checks multiple times a day when PC is online and saves one WAL-safe zip backup of instabox.sh safeMess chat.db per day." `
    -Force | Out-Null

Write-Host "Registered scheduled task '$TaskName'."
