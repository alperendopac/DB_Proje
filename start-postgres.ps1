$pgCtl = "C:\Program Files\PostgreSQL\19\bin\pg_ctl.exe"
$dataDir = Join-Path $PSScriptRoot ".pgdata"
$logFile = Join-Path $dataDir "postgres.log"

$status = & $pgCtl -D $dataDir status 2>&1
if ($LASTEXITCODE -eq 0) {
    Write-Host "PostgreSQL 19 is already running."
} else {
    & $pgCtl -D $dataDir -l $logFile start
}
