# Registers a Windows scheduled task that runs the AH Tracker updater every
# 30 minutes (and at logon), so Data.lua is always fresh. Runs as your user,
# only while you're logged in, with no console window.
#
#   Install:    powershell -ExecutionPolicy Bypass -File updater\install-task.ps1
#   Remove:     Unregister-ScheduledTask -TaskName "AH Tracker updater" -Confirm:$false
#   Run now:    Start-ScheduledTask -TaskName "AH Tracker updater"
param(
    [string]$AddOns = "",                                   # leave empty to auto-detect
    [string]$Java = "C:\Program Files\Java\jdk-21\bin\javaw.exe"
)

$script = Join-Path $PSScriptRoot "AhTrackerUpdater.java"
if (-not (Test-Path $Java))   { throw "Java 21 not found at $Java. Pass -Java 'path\to\javaw.exe'." }
if (-not (Test-Path $script)) { throw "Updater not found at $script." }

$arguments = "`"$script`""
if ($AddOns -ne "") { $arguments += " --addons `"$AddOns`"" }

$action   = New-ScheduledTaskAction -Execute $Java -Argument $arguments -WorkingDirectory $PSScriptRoot
$triggers = @(
    (New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME),
    (New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes 30))
)
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
            -ExecutionTimeLimit (New-TimeSpan -Minutes 5)

Register-ScheduledTask -TaskName "AH Tracker updater" -Action $action -Trigger $triggers -Settings $settings `
    -Description "Downloads fresh WoW: Forever auction prices for the AHTracker addon." -Force | Out-Null

Write-Host "Scheduled task 'AH Tracker updater' installed: runs at logon and every 30 minutes."
