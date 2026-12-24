# Windows development instance. Does not modify an installed MySQL service.
param(
    [ValidateSet('Start','Stop','Status','Database')]
    [string]$Action = 'Start',
    [int]$DbPort = 13306,
    [int]$ApiPort = 8080,
    [string]$MySqlBin,
    [switch]$Rebuild
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$work = Join-Path $root 'integration-mysql'
$backend = Join-Path $root 'backend'
$jar = 'target\civrs-backend-0.1.0-SNAPSHOT.jar'
$secrets = Join-Path $work 'credentials.local'
$pidFile = Join-Path $work 'api.pid'
$health = "http://127.0.0.1:$ApiPort/api/v1/health"

function New-LocalSecret {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
}
function Test-LocalPort([int]$Port) {
    $client = [Net.Sockets.TcpClient]::new()
    try { return $client.ConnectAsync('127.0.0.1', $Port).Wait(300) -and $client.Connected }
    catch { return $false } finally { $client.Dispose() }
}
function Test-LocalApi {
    try { return (Invoke-RestMethod -Uri $health -TimeoutSec 3).data.status -eq 'UP' }
    catch { return $false }
}
function Invoke-LocalSql([string]$Sql) {
    $prior = $env:MYSQL_PWD
    try {
        $env:MYSQL_PWD = $keys.root
        & (Join-Path $MySqlBin 'mysql.exe') --no-defaults --protocol=TCP --host=127.0.0.1 "--port=$DbPort" --user=root --connect-timeout=3 -N -B -e $Sql
        if ($LASTEXITCODE -ne 0) { throw 'Cannot authenticate this local project database. Check the port and credentials.local.' }
    } finally { $env:MYSQL_PWD = $prior }
}

New-Item -Path $work -ItemType Directory -Force | Out-Null
if (!$MySqlBin) {
    $portable = Get-ChildItem -Path $work -Filter 'mysql-8*-winx64' -Directory | Select-Object -First 1
    if ($portable) { $MySqlBin = Join-Path $portable.FullName 'bin' }
    else { $MySqlBin = Split-Path (Get-Command mysqld.exe).Source }
}
$server = Join-Path $MySqlBin 'mysqld.exe'
if ($Action -eq 'Status') {
    Write-Output "MySQL port $DbPort reachable = $(Test-LocalPort $DbPort)"
    Write-Output "$health UP = $(Test-LocalApi)"
    return
}
if (Test-Path -LiteralPath $secrets) {
    $keys = Get-Content -LiteralPath $secrets -Raw | ConvertFrom-Json
    if ($DbPort -ne $keys.port) { throw "Use -DbPort $($keys.port) for the existing data directory." }
}
if ($Action -eq 'Stop') {
    if (Test-Path -LiteralPath $pidFile) {
        $api = Get-Process -Id ([int](Get-Content -LiteralPath $pidFile)) -ErrorAction SilentlyContinue
        if ($api) {
            $cmd = (Get-CimInstance Win32_Process -Filter "ProcessId = $($api.Id)").CommandLine
            if ($api.ProcessName -ne 'java' -or !$cmd.Contains($jar) -or !$cmd.Contains($work)) { throw 'Unexpected API process. Refusing to stop.' }
            Stop-Process -InputObject $api
            $api.WaitForExit(10000) | Out-Null
        }
        Remove-Item -LiteralPath $pidFile
    }
    if ($keys -and (Test-LocalPort $DbPort)) {
        $uuid = Invoke-LocalSql 'SELECT @@server_uuid'
        if (!$keys.uuid -or $uuid -ne $keys.uuid) { throw 'Unexpected server. Refusing to shut down.' }
        Invoke-LocalSql 'SHUTDOWN'
        for ($i = 0; $i -lt 50 -and (Test-LocalPort $DbPort); $i++) { Start-Sleep -Milliseconds 200 }
    }
    return
}
if (!$keys) {
    if ((Test-Path -LiteralPath (Join-Path $work 'data')) -or (Test-LocalPort $DbPort)) {
        throw 'Data directory or port is already in use. No files were changed.'
    }
    $keys = [pscustomobject]@{ root=New-LocalSecret; password=New-LocalSecret; jwt=New-LocalSecret; port=$DbPort; uuid='' }
    $keys | ConvertTo-Json | Set-Content -LiteralPath $secrets -Encoding ASCII
}
if (!(Test-LocalPort $DbPort)) {
    $options = @('--no-defaults','--datadir=./data','--log-error=../mysql.log','--mysqlx=OFF',
        '--bind-address=127.0.0.1',"--port=$DbPort",'--default-time-zone=+08:00','--skip-log-bin',
        '--character-set-server=utf8mb4','--collation-server=utf8mb4_unicode_ci')
    if (!(Test-Path -LiteralPath (Join-Path $work 'data'))) {
        $init = Start-Process -FilePath $server -ArgumentList ($options + '--initialize-insecure') -WorkingDirectory $work -WindowStyle Hidden -Wait -PassThru
        if ($init.ExitCode -ne 0) { throw "MySQL init failed. See $work\mysql.log" }
    }
    $bootstrap = Join-Path $work 'init.local'
    if (!$keys.uuid) {
        @(
            "ALTER USER 'root'@'localhost' IDENTIFIED BY '$($keys.root)';"
            'CREATE DATABASE IF NOT EXISTS civrs CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;'
            "CREATE USER IF NOT EXISTS 'civrs'@'127.0.0.1' IDENTIFIED BY '$($keys.password)';"
            "GRANT ALL ON civrs.* TO 'civrs'@'127.0.0.1';"
        ) | Set-Content -LiteralPath $bootstrap -Encoding ASCII
        $options += '--init-file=../init.local'
    }
    try {
        $db = Start-Process -FilePath $server -ArgumentList ($options + '--no-monitor') -WorkingDirectory $work -WindowStyle Hidden -PassThru -RedirectStandardError (Join-Path $work 'mysql-error.log')
        for ($i = 0; $i -lt 120 -and !$db.HasExited -and !(Test-LocalPort $DbPort); $i++) { Start-Sleep -Milliseconds 500 }
        if ($db.HasExited -or !(Test-LocalPort $DbPort)) { throw "MySQL failed to start. See $work\mysql.log" }
    } finally { if (Test-Path -LiteralPath $bootstrap) { Remove-Item -LiteralPath $bootstrap } }
}
$uuid = Invoke-LocalSql 'SELECT @@server_uuid'
if (!$keys.uuid) {
    $keys.uuid = $uuid
    $keys | ConvertTo-Json | Set-Content -LiteralPath $secrets -Encoding ASCII
}
if ($keys.uuid -ne $uuid) { throw 'Unexpected MySQL server UUID.' }
Write-Output "MySQL $(Invoke-LocalSql 'SELECT VERSION()') at 127.0.0.1:$DbPort/civrs"
if ($Action -eq 'Database') { return }
if (Test-LocalPort $ApiPort) {
    if (!$Rebuild -and (Test-Path -LiteralPath $pidFile) -and (Test-LocalApi)) { Write-Output "$health UP"; return }
    throw "API port $ApiPort occupied. Stop this project first or select another -ApiPort."
}
if ($Rebuild -or !(Test-Path -LiteralPath (Join-Path $backend $jar))) {
    Push-Location $backend
    try {
        if (Get-Command mvn.cmd -ErrorAction SilentlyContinue) { & mvn.cmd -B -ntp package }
        else { & .\mvnw.cmd -B -ntp package }
        if ($LASTEXITCODE -ne 0) { throw 'Maven build failed' }
    } finally { Pop-Location }
}
$vars = @{
    DB_URL="jdbc:mysql://127.0.0.1:$DbPort/civrs?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
    DB_USERNAME='civrs'; DB_PASSWORD=$keys.password; JWT_SECRET=$keys.jwt
    SERVER_ADDRESS='127.0.0.1'; SERVER_PORT="$ApiPort"; APP_SEED_ENABLED='true'; APP_REDIS_ENABLED='false'
}
$old = @{}
try {
    foreach ($key in $vars.Keys) {
        $old[$key] = [Environment]::GetEnvironmentVariable($key)
        [Environment]::SetEnvironmentVariable($key, $vars[$key])
    }
    $api = Start-Process -FilePath (Get-Command java.exe).Source -WindowStyle Hidden -WorkingDirectory $backend -PassThru `
        -ArgumentList @("-Duser.timezone=Asia/Shanghai", "-Dcivrs.home=`"$work`"", '-jar', $jar) `
        -RedirectStandardOutput (Join-Path $work 'api.log') -RedirectStandardError (Join-Path $work 'api-error.log')
    $api.Id | Set-Content -LiteralPath $pidFile -Encoding ASCII
} finally { foreach ($key in $old.Keys) { [Environment]::SetEnvironmentVariable($key, $old[$key]) } }
for ($i=0; $i -lt 120 -and !$api.HasExited; $i++) {
    if (Test-LocalApi) { Write-Output "$health UP"; return }
    Start-Sleep -Milliseconds 500
}
throw "API did not start. See $work\api.log and api-error.log."
