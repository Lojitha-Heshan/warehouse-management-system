[CmdletBinding()]
param(
    [int]$WaitSeconds = 120
)

$ErrorActionPreference = "Stop"

$rootDir = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $rootDir ".env"
$logDir  = Join-Path $rootDir "logs"
$pidFile = Join-Path $logDir "service-pids.json"

if (-not (Test-Path $envFile)) {
    throw ".env file not found at $envFile"
}

New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# Load .env into current process only (never print values)
Get-Content $envFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line -match '^([^=]+)=(.*)$') {
        $key = $matches[1].Trim()
        $val = $matches[2].Trim()
        if ($val.Length -ge 2 -and (
            ($val.StartsWith('"') -and $val.EndsWith('"')) -or
            ($val.StartsWith("'") -and $val.EndsWith("'"))
        )) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        [System.Environment]::SetEnvironmentVariable($key, $val, "Process")
    }
}

# Bridge .env key names to procurement-service application.yml placeholders
if ([string]::IsNullOrWhiteSpace($env:INTERNAL_CLIENT_ID) -and -not [string]::IsNullOrWhiteSpace($env:SCWMS_INTERNAL_CLIENT_ID)) {
    $env:INTERNAL_CLIENT_ID = $env:SCWMS_INTERNAL_CLIENT_ID
    Write-Host "[ENV] Mapped SCWMS_INTERNAL_CLIENT_ID -> INTERNAL_CLIENT_ID" -ForegroundColor DarkGray
}
if ([string]::IsNullOrWhiteSpace($env:INTERNAL_CLIENT_SECRET) -and -not [string]::IsNullOrWhiteSpace($env:SCWMS_INTERNAL_CLIENT_SECRET)) {
    $env:INTERNAL_CLIENT_SECRET = $env:SCWMS_INTERNAL_CLIENT_SECRET
    Write-Host "[ENV] Mapped SCWMS_INTERNAL_CLIENT_SECRET -> INTERNAL_CLIENT_SECRET" -ForegroundColor DarkGray
}

foreach ($required in @("POSTGRES_PASSWORD", "INTERNAL_CLIENT_SECRET")) {
    $val = [System.Environment]::GetEnvironmentVariable($required, "Process")
    if ([string]::IsNullOrWhiteSpace($val)) {
        throw "Required environment variable '$required' is missing or empty after loading .env"
    }
}

$services = @(
    @{ Name = "warehouse-inventory-service"; Port = 8082; Jar = "services\warehouse-inventory-service\target\warehouse-inventory-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "notification-service";        Port = 8085; Jar = "services\notification-service\target\notification-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "procurement-service";         Port = 8081; Jar = "services\procurement-service\target\procurement-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "fulfilment-service";          Port = 8083; Jar = "services\fulfilment-service\target\fulfilment-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "analytics-service";           Port = 8084; Jar = "services\analytics-service\target\analytics-service-0.1.0-SNAPSHOT.jar" },
    @{ Name = "api-gateway";                 Port = 8080; Jar = "services\api-gateway\target\api-gateway-0.1.0-SNAPSHOT.jar" }
)

$started = New-Object System.Collections.Generic.List[object]

foreach ($svc in $services) {
    $existing = Get-NetTCPConnection -State Listen -LocalPort $svc.Port -ErrorAction SilentlyContinue
    if ($null -ne $existing) {
        Write-Host ("[SKIP] {0} - port {1} is already listening" -f $svc.Name, $svc.Port) -ForegroundColor Yellow
        continue
    }

    $jarPath = Join-Path $rootDir $svc.Jar
    if (-not (Test-Path $jarPath)) {
        throw "JAR not found: $jarPath (run .\mvnw.cmd package -DskipTests)"
    }

    $outLog = Join-Path $logDir "$($svc.Name).out.log"
    $errLog = Join-Path $logDir "$($svc.Name).err.log"

    $proc = Start-Process -FilePath "java" `
        -ArgumentList @("-Xms128m", "-Xmx384m", "-jar", "`"$jarPath`"") `
        -WorkingDirectory $rootDir `
        -RedirectStandardOutput $outLog `
        -RedirectStandardError $errLog `
        -WindowStyle Hidden `
        -PassThru

    Write-Host ("[START] {0} (port {1}, PID {2})" -f $svc.Name, $svc.Port, $proc.Id) -ForegroundColor Cyan
    $started.Add([PSCustomObject]@{
        Name   = $svc.Name
        Port   = $svc.Port
        Pid    = $proc.Id
        OutLog = $outLog
        ErrLog = $errLog
        Proc   = $proc
    })
}

$started | Select-Object Name, Port, Pid | ConvertTo-Json | Set-Content -Path $pidFile -Encoding UTF8

# Wait for all 6 Actuator health endpoints
Write-Host "`nWaiting up to $WaitSeconds seconds for all services to report UP..." -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($WaitSeconds)
$stateMap = @{}
foreach ($svc in $services) {
    $stateMap[$svc.Name] = "WAITING"
}

while ((Get-Date) -lt $deadline) {
    $pending = 0
    foreach ($svc in $services) {
        if ($stateMap[$svc.Name] -in @("UP", "EXITED")) {
            continue
        }

        $entry = $started | Where-Object { $_.Name -eq $svc.Name } | Select-Object -First 1
        if ($null -ne $entry -and $entry.Proc.HasExited) {
            $stateMap[$svc.Name] = "EXITED"
            Write-Host ("[EXIT] {0} exited early (code {1})" -f $svc.Name, $entry.Proc.ExitCode) -ForegroundColor Red
            Write-Host "  --- Last 20 lines of $($entry.OutLog) ---" -ForegroundColor DarkYellow
            Get-Content $entry.OutLog -Tail 20 -ErrorAction SilentlyContinue | ForEach-Object { "  $_" }
            Write-Host "  --- Last 20 lines of $($entry.ErrLog) ---" -ForegroundColor DarkYellow
            Get-Content $entry.ErrLog -Tail 20 -ErrorAction SilentlyContinue | ForEach-Object { "  $_" }
            continue
        }

        try {
            $h = Invoke-RestMethod -Uri ("http://localhost:{0}/actuator/health" -f $svc.Port) -TimeoutSec 2 -ErrorAction Stop
            if ($h.status -eq "UP") {
                $stateMap[$svc.Name] = "UP"
                Write-Host ("[UP] {0} (port {1})" -f $svc.Name, $svc.Port) -ForegroundColor Green
                continue
            }
        } catch {
            # Still booting
        }
        $pending++
    }

    if ($pending -eq 0) {
        break
    }
    Start-Sleep -Seconds 3
}

Write-Host "`n=== Service Startup Summary ===" -ForegroundColor Cyan
$notUp = 0
foreach ($svc in $services) {
    $st = $stateMap[$svc.Name]
    $color = if ($st -eq "UP") { "Green" } else { "Red"; $notUp++ }
    Write-Host ("  {0,-28} port {1} : {2}" -f $svc.Name, $svc.Port, $st) -ForegroundColor $color
}

if ($notUp -gt 0) {
    Write-Host "`nCheck logs in: $logDir" -ForegroundColor Yellow
    exit 1
}

Write-Host "`nAll 6 services are UP. Logs: $logDir" -ForegroundColor Green
exit 0
