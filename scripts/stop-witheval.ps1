# WithEVAL Spring Boot 프로세스 종료 (지정 포트 LISTEN 중인 PID)
param([int] $Port = 0)

$ProjectRoot = Split-Path $PSScriptRoot -Parent
$envFile = Join-Path $ProjectRoot ".env"

if ($Port -le 0 -and (Test-Path $envFile)) {
    foreach ($line in Get-Content $envFile -Encoding UTF8) {
        if ($line -match "^\s*SERVER_PORT=(\d+)\s*$") {
            $Port = [int]$Matches[1]
            break
        }
    }
}
if ($Port -le 0) { $Port = 8080 }

$line = netstat -ano | Select-String ":\s*$Port\s+.*LISTENING" | Select-Object -First 1
if (-not $line) {
    Write-Host "No listener on port $Port"
    exit 0
}

$parts = ($line -replace '\s+', ' ').ToString().Trim().Split(' ')
$listenerPid = [int]$parts[-1]
Stop-Process -Id $listenerPid -Force
Write-Host "Stopped PID $listenerPid (port $Port)"