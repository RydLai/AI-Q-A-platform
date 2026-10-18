param(
    [string]$Server = "182.92.60.12",
    [string]$User = "root",
    [int]$MySqlPort = 3306,
    [int]$RedisPort = 6379,
    [int]$EsPort = 9200,
    [int]$CanalPort = 11111
)
$ErrorActionPreference = "Stop"
Write-Host "Enter the SSH password and keep this window open. Local forwarded ports must be free."
& ssh -N -o ExitOnForwardFailure=yes -o ServerAliveInterval=30 -o ServerAliveCountMax=3 `
    -L "${MySqlPort}:127.0.0.1:3306" -L "${RedisPort}:127.0.0.1:6379" `
    -L "${EsPort}:127.0.0.1:9200" -L "${CanalPort}:127.0.0.1:11111" "${User}@${Server}"
if ($LASTEXITCODE -ne 0) { throw "SSH tunnel exited. Check the login credentials and local port availability." }
