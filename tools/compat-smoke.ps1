param(
    [Parameter(Mandatory = $true)]
    [string] $JavaPath,

    [Parameter(Mandatory = $true)]
    [string] $ServerJar,

    [Parameter(Mandatory = $true)]
    [string] $WorkingDirectory,

    [switch] $ExerciseAdminCommands,

    [int] $TimeoutSeconds = 240
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $JavaPath -PathType Leaf)) {
    throw "Java executable not found: $JavaPath"
}
if (-not (Test-Path -LiteralPath $ServerJar -PathType Leaf)) {
    throw "Paper jar not found: $ServerJar"
}
if (-not (Test-Path -LiteralPath $WorkingDirectory -PathType Container)) {
    throw "Server directory not found: $WorkingDirectory"
}

$startInfo = [System.Diagnostics.ProcessStartInfo]::new()
$startInfo.FileName = $JavaPath
$startInfo.WorkingDirectory = $WorkingDirectory
$startInfo.UseShellExecute = $false
$startInfo.RedirectStandardInput = $true
$startInfo.RedirectStandardOutput = $true
$startInfo.RedirectStandardError = $true
$startInfo.CreateNoWindow = $true
$startInfo.ArgumentList.Add('-Dcom.mojang.eula.agree=true')
$startInfo.ArgumentList.Add('-Xms512M')
$startInfo.ArgumentList.Add('-Xmx1G')
$startInfo.ArgumentList.Add('-jar')
$startInfo.ArgumentList.Add($ServerJar)
$startInfo.ArgumentList.Add('nogui')

$process = [System.Diagnostics.Process]::new()
$process.StartInfo = $startInfo
$null = $process.Start()
$standardErrorTask = $process.StandardError.ReadToEndAsync()
$deadline = [DateTimeOffset]::UtcNow.AddSeconds($TimeoutSeconds)
$lines = [System.Collections.Generic.List[string]]::new()
$ready = $false
$commandsSent = $false
$readTask = $process.StandardOutput.ReadLineAsync()

try {
    while (-not $process.HasExited) {
        if ([DateTimeOffset]::UtcNow -gt $deadline) {
            throw "Paper did not finish the smoke test within $TimeoutSeconds seconds."
        }

        if (-not $readTask.Wait(1000)) {
            continue
        }

        $line = $readTask.Result
        if ($null -eq $line) {
            break
        }
        $readTask = $process.StandardOutput.ReadLineAsync()
        $lines.Add($line)
        Write-Output $line

        if (-not $ready -and $line -match 'Done \([0-9.]+s\)!') {
            $ready = $true
            $commands = [System.Collections.Generic.List[string]]::new()
            $commands.Add('farmdebug')
            $commands.Add('farmlist')
            if ($ExerciseAdminCommands) {
                $commands.Add('farmadmin settime kelp_farm 149')
                $commands.Add('farmadmin setspeed kelp_farm 32')
                $commands.Add('farmadmin seticon kelp_farm KELP')
                $commands.Add('farmadmin setslot kelp_farm 12')
                $commands.Add('farmadmin guirows 5')
                $commands.Add('farmadmin guifiller GRAY_STAINED_GLASS_PANE')
                $commands.Add('farmadmin setpermission kyrox.testshop')
                $commands.Add('farmadmin setpermissiondefault OP')
                $commands.Add('farmadmin setcommand compatshop')
                $commands.Add('compatshop')
                $commands.Add('farms')
                $commands.Add('farmadmin setcommand farms')
                $commands.Add('farms')
                $commands.Add('compatshop')
                $commands.Add('shopfarms')
            }
            $commands.Add('stop')

            foreach ($command in $commands) {
                $process.StandardInput.WriteLine($command)
                $process.StandardInput.Flush()
                Start-Sleep -Milliseconds 250
            }
            $commandsSent = $true
        }
    }

    if (-not $process.HasExited) {
        $process.WaitForExit(30000) | Out-Null
    }
    if (-not $process.HasExited) {
        throw 'Paper did not stop cleanly after the smoke-test commands.'
    }

    $stderr = $standardErrorTask.GetAwaiter().GetResult()
    if (-not [string]::IsNullOrWhiteSpace($stderr)) {
        Write-Output $stderr
    }

    $latestLogPath = Join-Path $WorkingDirectory 'logs\latest.log'
    $latestLog = if (Test-Path -LiteralPath $latestLogPath) {
        Get-Content -LiteralPath $latestLogPath -Raw
    } else {
        ''
    }
    $combined = if (-not [string]::IsNullOrWhiteSpace($latestLog)) {
        $latestLog
    } else {
        ($lines -join "`n") + "`n" + $stderr
    }
    $badPatterns = @(
        'Failed to remap plugin',
        'Could not load.*kyroxFarmshop',
        'Error occurred while enabling kyroxFarmshop',
        'Exception.*kyroxFarmshop',
        'Duplicate key'
    )
    foreach ($pattern in $badPatterns) {
        if ($combined -match $pattern) {
            throw "Smoke test found failure pattern: $pattern"
        }
    }

    if ($ExerciseAdminCommands) {
        if ($combined -match 'Invalid value') {
            throw 'An in-game admin setting command rejected a valid smoke-test value.'
        }
        if ($combined -notmatch 'Updated kelp_farm: icon = KELP') {
            throw 'The farm icon admin command did not persist a valid material.'
        }
        if ($combined -notmatch 'Updated shop: command = /farms') {
            throw 'The dynamic shop command was not renamed successfully.'
        }
        $playerOnlyMatches = [regex]::Matches($combined, 'This command can only be used by a player\.').Count
        if ($playerOnlyMatches -ne 2) {
            throw "Expected exactly two live shop command executions, found $playerOnlyMatches; a stale command may still be registered."
        }
    }

    if (-not $ready -or -not $commandsSent) {
        throw 'Paper never reached the ready state.'
    }
    if ($combined -notmatch 'kyroxFarmshop enabled with 4 farm definitions') {
        throw 'kyroxFarmshop did not enable with all four farm definitions.'
    }
    if ($process.ExitCode -ne 0) {
        throw "Paper exited with code $($process.ExitCode)."
    }

    Write-Output 'KYROX_SMOKE_TEST=PASS'
} finally {
    if (-not $process.HasExited) {
        try {
            $process.StandardInput.WriteLine('stop')
            $process.StandardInput.Flush()
            if (-not $process.WaitForExit(15000)) {
                $process.Kill($true)
            }
        } catch {
            $process.Kill($true)
        }
    }
    $process.Dispose()
}
