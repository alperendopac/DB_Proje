$pgCtl = "C:\Program Files\PostgreSQL\19\bin\pg_ctl.exe"
$dataDir = Join-Path $PSScriptRoot ".pgdata"
& $pgCtl -D $dataDir stop
