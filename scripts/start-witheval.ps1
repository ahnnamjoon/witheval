# WithEVAL 시작: PostgreSQL(Docker) + Spring Boot
# 포트가 비어 있으면 기동, 이미 WithEVAL이 응답 중이면 스킵
param(
    [int] $Port = 0,
    [switch] $Force,
    [switch] $NewWindow
)

$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path $PSScriptRoot -Parent
Set-Location $ProjectRoot

function Read-DotEnvValue {
    param([string] $Key, [string] $Default)
    $envFile = Join-Path $ProjectRoot ".env"
    if (-not (Test-Path $envFile)) {
        return $Default
    }
    foreach ($line in Get-Content $envFile -Encoding UTF8) {
        if ($line -match "^\s*$Key=(.*)$") {
            $val = $Matches[1].Trim()
            if ($val) { return $val }
        }
    }
    return $Default
}

function Get-ListenerPid {
    param([int] $ListenPort)
    $line = netstat -ano | Select-String ":\s*$ListenPort\s+.*LISTENING" | Select-Object -First 1
    if (-not $line) { return $null }
    $parts = ($line -replace '\s+', ' ').ToString().Trim().Split(' ')
    return [int]$parts[-1]
}

function Test-WithEvalHttp {
    param([int] $ListenPort)
    try {
        $resp = Invoke-WebRequest -Uri "http://localhost:$ListenPort/" -UseBasicParsing -TimeoutSec 5
        return ($resp.StatusCode -eq 200) -and ($resp.Content -match "WithEVAL")
    } catch {
        return $false
    }
}

if ($Port -le 0) {
    $Port = [int](Read-DotEnvValue -Key "SERVER_PORT" -Default "8080")
}

Write-Host "==> WithEVAL start (port $Port)" -ForegroundColor Cyan

if (Test-WithEvalHttp -ListenPort $Port) {
    Write-Host "Already running: http://localhost:$Port" -ForegroundColor Green
    exit 0
}

$pidOnPort = Get-ListenerPid -ListenPort $Port
if ($null -ne $pidOnPort) {
    if (-not $Force) {
        Write-Host "Port $Port is in use (PID $pidOnPort). Stop it or re-run with -Force" -ForegroundColor Yellow
        exit 1
    }
    Write-Host "Stopping PID $pidOnPort (-Force)..." -ForegroundColor Yellow
    Stop-Process -Id $pidOnPort -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Error "Docker CLI not found. Install Docker Desktop."
    exit 1
}

Write-Host "==> docker compose up -d (postgres)" -ForegroundColor Cyan
docker compose up -d
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$deadline = (Get-Date).AddSeconds(90)
do {
    $health = docker inspect --format "{{.State.Health.Status}}" witheval-postgres 2>$null
    if ($health -eq "healthy") { break }
    Start-Sleep -Seconds 2
} while ((Get-Date) -lt $deadline)

if ($health -ne "healthy") {
    Write-Warning "PostgreSQL health not confirmed; continuing anyway."
}

if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    Write-Error "Maven (mvn) not found in PATH."
    exit 1
}

Write-Host "==> mvn spring-boot:run" -ForegroundColor Cyan

if ($NewWindow) {
    Start-Process powershell -ArgumentList @(
        "-NoExit",
        "-Command",
        "Set-Location '$ProjectRoot'; mvn spring-boot:run"
    )
    Write-Host "Started in a new window. Wait for 'Started WithEvalApplication'." -ForegroundColor Green
    exit 0
}

$mvn = Start-Process -FilePath "mvn" -ArgumentList @("spring-boot:run") -WorkingDirectory $ProjectRoot -PassThru -NoNewWindow
Write-Host "Maven PID: $($mvn.Id). Waiting for http://localhost:$Port ..." -ForegroundColor Cyan

$readyDeadline = (Get-Date).AddMinutes(3)
while ((Get-Date) -lt $readyDeadline) {
    if ($mvn.HasExited) {
        Write-Error "spring-boot:run exited with code $($mvn.ExitCode)"
        exit $mvn.ExitCode
    }
    if (Test-WithEvalHttp -ListenPort $Port) {
        Write-Host "Ready: http://localhost:$Port" -ForegroundColor Green
        exit 0
    }
    Start-Sleep -Seconds 2
}

Write-Warning "Server still starting. Check Maven output."
exit 0