param(
    [string[]]$Keys = @(),
    [int]$PhaseATimeoutSeconds = 420,
    [int]$PhaseBTimeoutSeconds = 300
)

if ($Keys.Count -eq 0 -and $env:RC2_KEYS) {
    $Keys = @($env:RC2_KEYS)
}

$ErrorActionPreference = 'Continue'
$root = 'D:\JavaYY\InfWh Transplant\libraries\Topolib'
$resultFile = Join-Path $root 'rc2_persist_results.jsonl'

$descriptors = @{
    neo1201  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.20.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.20.1\run'; Args = @('--console=plain') }
    neo1204  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.20.4:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.20.4\run'; Args = @('--console=plain') }
    neo1206  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.20.6:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.20.6\run'; Args = @('--console=plain') }
    neo1211  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.21.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.21.1\run'; Args = @('--console=plain') }
    neo1214  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.21.4:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.21.4\run'; Args = @('--console=plain') }
    neo1218  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.21.8:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.21.8\run'; Args = @('--console=plain') }
    neo12111 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-1.21.11:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-1.21.11\run'; Args = @('--console=plain') }
    neo2612  = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-26.1.2:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-26.1.2\run'; Args = @('--console=plain') }
    neo262   = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-26.2:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-26.2\run'; Args = @('--console=plain') }
    neo263   = @{ Dir = $root; Kind = 'root'; Task = ':topolib-neoforge-26.3:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-neoforge-26.3\run'; Args = @('--console=plain') }
    forge1201 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-test-1.20.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-test-1.20.1\run'; Args = @('--console=plain') }
    forge1211 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-forge-1.21.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-forge-1.21.1\run'; Args = @('--console=plain') }
    fabric1165 = @{ Dir = $root; Kind = 'project'; Project = 'topolib-fabric-1.16.5'; Java = 'D:\Java\jdk 17'; Self = 'env'; RunDir = 'topolib-fabric-1.16.5\run'; Args = @('--console=plain') }
    fabric1182 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-fabric-1.18.2:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-fabric-1.18.2\run'; Args = @('--console=plain') }
    fabric1192 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-fabric-1.19.2:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-fabric-1.19.2\run'; Args = @('--console=plain') }
    fabric1201 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-fabric-1.20.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-fabric-1.20.1\run'; Args = @('--console=plain') }
    fabric1211 = @{ Dir = $root; Kind = 'root'; Task = ':topolib-fabric-1.21.1:runServer'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-fabric-1.21.1\run'; Args = @('--console=plain') }
    forge1710 = @{ Dir = (Join-Path $root 'topolib-adapter-forge-1.7.10'); Kind = 'module'; Java = 'D:\Java\jdk 25'; Self = 'env'; RunDir = 'topolib-adapter-forge-1.7.10\run'; Args = @('--console=plain') }
    forge1122 = @{ Dir = (Join-Path $root 'topolib-adapter-forge-1.12.2'); Kind = 'module'; Java = 'D:\Java\jdk8u504-b01'; Self = 'prop1122'; RunDir = 'topolib-adapter-forge-1.12.2\run'; Args = @('--offline', '--no-daemon', '--console=plain') }
    forge1165 = @{ Dir = (Join-Path $root 'topolib-adapter-forge-1.16.5'); Kind = 'module'; Java = 'D:\Java\jdk8u504-b01'; Self = 'env'; RunDir = 'topolib-adapter-forge-1.16.5\run'; Args = @('--offline', '--no-daemon', '--console=plain') }
    forge1182 = @{ Dir = (Join-Path $root 'topolib-adapter-forge-1.18.2'); Kind = 'module'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-adapter-forge-1.18.2\run'; Args = @('--console=plain') }
    forge1192 = @{ Dir = (Join-Path $root 'topolib-adapter-forge-1.19.2'); Kind = 'module'; Java = 'D:\Java\jdk-21'; Self = 'env'; RunDir = 'topolib-adapter-forge-1.19.2\run'; Args = @('--console=plain') }
}

function Get-ServerPort($desc) {
    $props = Join-Path $root (Join-Path $desc.RunDir 'server.properties')
    if (Test-Path $props) {
        $line = Select-String -Path $props -Pattern '^server-port=' | Select-Object -First 1
        if ($line) { return [int]($line.Line -replace '^server-port=', '') }
    }
    return 25565
}

function Start-TestServer($desc, [bool]$selftest, [string]$logPath) {
    $env:JAVA_HOME = $desc.Java
    Remove-Item Env:OP_TOPOLIB_SELFTEST -ErrorAction SilentlyContinue
    if ($desc.Self -eq 'env') {
        if ($selftest) { $env:TOPOLIB_SELFTEST = 'true' } else { Remove-Item Env:TOPOLIB_SELFTEST -ErrorAction SilentlyContinue }
    } elseif ($desc.Self -eq 'prop1122') {
        $env:GRADLE_OPTS = '-Dnet.minecraftforge.gradle.test_certs=false -Dtopolib.selftest1122=' + ($(if ($selftest) { 'true' } else { 'false' }))
    }
    if (Test-Path $logPath) { Remove-Item $logPath -Force }
    $errPath = "$logPath.err"
    if (Test-Path $errPath) { Remove-Item $errPath -Force }

    $args = @()
    if ($desc.Kind -eq 'root') {
        $gradlew = Join-Path $root 'gradlew.bat'
        $args = $desc.Args + $desc.Task
    } elseif ($desc.Kind -eq 'project') {
        $gradlew = Join-Path $root 'gradlew.bat'
        $args = $desc.Args + @('-p', $desc.Project, 'runServer')
    } else {
        $gradlew = Join-Path $desc.Dir 'gradlew.bat'
        $args = $desc.Args + @('runServer')
    }
    $proc = Start-Process -FilePath $gradlew -ArgumentList $args -WorkingDirectory $desc.Dir `
        -RedirectStandardOutput $logPath -RedirectStandardError $errPath -PassThru -WindowStyle Hidden
    return $proc
}

function Wait-LogLine($logPath, $pattern, $timeoutSeconds) {
    $deadline = (Get-Date).AddSeconds($timeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Path $logPath) {
            $hit = Select-String -Path $logPath -Pattern $pattern -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($hit) { return $hit.Line }
        }
        Start-Sleep -Seconds 3
    }
    return $null
}

function Stop-ByPort($port) {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($conn) {
        Stop-Process -Id $conn.OwningProcess -Force -ErrorAction SilentlyContinue
        return $true
    }
    return $false
}

$keyList = @()
foreach ($chunk in $Keys) {
    $keyList += ($chunk -split '[,;\s]+' | Where-Object { $_ -ne '' })
}
Write-Output ("KEYS=" + ($keyList -join '|'))
foreach ($key in $keyList) {
    if (-not $descriptors.ContainsKey($key)) { Write-Output "SKIP unknown $key"; continue }
    $desc = $descriptors[$key]
    $port = Get-ServerPort $desc
    $logA = Join-Path $root "rc2_persist_${key}_A.log"
    $logB = Join-Path $root "rc2_persist_${key}_B.log"
    Write-Output "=== $key (port $port) ==="

    # 清理可能残留的上一轮进程
    Stop-ByPort $port | Out-Null
    Start-Sleep -Seconds 1

    # Phase A：selftest 写入
    $procA = Start-TestServer $desc $true $logA
    $doneA = Wait-LogLine $logA 'DONE|SELFTEST.*DONE' $PhaseATimeoutSeconds
    Start-Sleep -Seconds 4
    if (-not $procA.HasExited) {
        # 自测若未自行退出，等 30 秒再强停；此时自测已 saveTo
        for ($i = 0; $i -lt 10 -and -not $procA.HasExited; $i++) { Start-Sleep -Seconds 3 }
        if (-not $procA.HasExited) { Stop-ByPort $port | Out-Null }
    }
    $phaseA = if ($doneA) { 'ok' } else { 'timeout' }

    # Phase B：不带 selftest 重启，读存档
    $procB = Start-TestServer $desc $false $logB
    $loadLine = Wait-LogLine $logB 'Topolib loaded [0-9]+ nodes from save' $PhaseBTimeoutSeconds
    $loaded = $null
    if ($loadLine -and $loadLine -match 'Topolib loaded (\d+) nodes from save') { $loaded = [int]$Matches[1] }
    Stop-ByPort $port | Out-Null
    Start-Sleep -Seconds 2
    if (-not $procB.HasExited) { Stop-Process -Id $procB.Id -Force -ErrorAction SilentlyContinue }

    $ok = ($loaded -ne $null -and $loaded -ge 2)
    $obj = [ordered]@{
        key = $key; port = $port; phaseA = $phaseA; loaded = $loaded; ok = $ok
        logA = (Split-Path $logA -Leaf); logB = (Split-Path $logB -Leaf)
    }
    ($obj | ConvertTo-Json -Compress) | Add-Content -Path $resultFile -Encoding UTF8
    Write-Output ("RESULT {0} phaseA={1} loaded={2} ok={3}" -f $key, $phaseA, $loaded, $ok)
}
