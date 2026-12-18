[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"

$rootDir = Split-Path -Parent $PSScriptRoot
$pidFile = Join-Path $rootDir "logs\service-pids.json"
$ports   = @(8080, 8081, 8082, 8083, 8084, 8085)

$stoppedPids = New-Object System.Collections.Generic.HashSet[int]

if (Test-Path $pidFile) {
    $raw = Get-Content -Path $pidFile -Raw
    if (-not [string]::IsNullOrWhiteSpace($raw)) {
        $entries = $raw | ConvertFrom-Json
        foreach ($entry in $entries) {
            if ($null -eq $entry -or $null -eq $entry.Pid) { continue }
            $procId = [int]$entry.Pid
            $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($null -ne $proc -and $proc.ProcessName -like "java*") {
                Stop-Process -Id $procId -Force
                [void]$stoppedPids.Add($procId)
                Write-Host ("[STOP] {0} (port {1}, PID {2})" -f $entry.Name, $entry.Port, $procId) -ForegroundColor Yellow
            } else {
                Write-Host ("[SKIP] {0} (PID {1} not running)" -f $entry.Name, $procId) -ForegroundColor DarkGray
            }
        }
    }
    Remove-Item -Path $pidFile -Force -ErrorAction SilentlyContinue
}

foreach ($port in $ports) {
    $conns = Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue
    if ($null -ne $conns) {
        $portPids = $conns | Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($procId in $portPids) {
            if ($stoppedPids.Contains([int]$procId)) { continue }
            $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
            if ($null -ne $proc -and $proc.ProcessName -like "java*") {
                Stop-Process -Id $procId -Force
                [void]$stoppedPids.Add([int]$procId)
                Write-Host ("[STOP] Java process on port {0} (PID {1})" -f $port, $procId) -ForegroundColor Yellow
            }
        }
    }
}

if ($stoppedPids.Count -eq 0) {
    Write-Host "No running SCWMS Java services found." -ForegroundColor DarkGray
} else {
    Write-Host ("Stopped {0} SCWMS service process(es)." -f $stoppedPids.Count) -ForegroundColor Green
}