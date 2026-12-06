# 收集 1.0.0-rc.2 的 23 个适配器 jar，生成 SHA256SUMS 与 rc2_jars.json。
# 用法：pwsh -File tools/rc2-release/collect.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$out = Join-Path $root 'release\1.0.0-rc.2'
New-Item -ItemType Directory -Force $out | Out-Null

$entries = @(
  @{ loader='Forge'; mc='1.6.4';  path='topolib-adapter-forge-1.6.4\build\libs\BandyBus_Topolib_1.6.4-Forge-1.0.0-rc.2-reobf.jar'; name='BandyBus_Topolib_1.6.4-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.7.10'; path='topolib-adapter-forge-1.7.10\build\libs\BandyBus_Topolib_1.7.10-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.7.10-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.12.2'; path='topolib-adapter-forge-1.12.2\build\libs\BandyBus_Topolib_1.12.2-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.12.2-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.16.5'; path='topolib-adapter-forge-1.16.5\build\libs\BandyBus_Topolib_1.16.5-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.16.5-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.18.2'; path='topolib-adapter-forge-1.18.2\build\libs\BandyBus_Topolib_1.18.2-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.18.2-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.19.2'; path='topolib-adapter-forge-1.19.2\build\libs\BandyBus_Topolib_1.19.2-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.19.2-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.20.1'; path='topolib-forge-1.20.1\build\libs\BandyBus_Topolib_1.20.1-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.20.1-Forge-1.0.0-rc.2.jar' },
  @{ loader='Forge'; mc='1.21.1'; path='topolib-forge-1.21.1\build\libs\BandyBus_Topolib_1.21.1-Forge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.1-Forge-1.0.0-rc.2.jar' },
  @{ loader='Fabric'; mc='1.16.5'; path='topolib-fabric-1.16.5\build\libs\BandyBus_Topolib_1.16.5-Fabric-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.16.5-Fabric-1.0.0-rc.2.jar' },
  @{ loader='Fabric'; mc='1.18.2'; path='topolib-fabric-1.18.2\build\libs\BandyBus_Topolib_1.18.2-Fabric-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.18.2-Fabric-1.0.0-rc.2.jar' },
  @{ loader='Fabric'; mc='1.19.2'; path='topolib-fabric-1.19.2\build\libs\BandyBus_Topolib_1.19.2-Fabric-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.19.2-Fabric-1.0.0-rc.2.jar' },
  @{ loader='Fabric'; mc='1.20.1'; path='topolib-fabric-1.20.1\build\libs\BandyBus_Topolib_1.20.1-Fabric-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.20.1-Fabric-1.0.0-rc.2.jar' },
  @{ loader='Fabric'; mc='1.21.1'; path='topolib-fabric-1.21.1\build\libs\BandyBus_Topolib_1.21.1-Fabric-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.1-Fabric-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.20.1';  path='topolib-neoforge-1.20.1\build\libs\BandyBus_Topolib_1.20.1-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.20.1-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.20.4';  path='topolib-neoforge-1.20.4\build\libs\BandyBus_Topolib_1.20.4-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.20.4-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.20.6';  path='topolib-neoforge-1.20.6\build\libs\BandyBus_Topolib_1.20.6-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.20.6-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.21.1';  path='topolib-neoforge-1.21.1\build\libs\BandyBus_Topolib_1.21.1-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.1-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.21.4';  path='topolib-neoforge-1.21.4\build\libs\BandyBus_Topolib_1.21.4-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.4-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.21.8';  path='topolib-neoforge-1.21.8\build\libs\BandyBus_Topolib_1.21.8-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.8-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='1.21.11'; path='topolib-neoforge-1.21.11\build\libs\BandyBus_Topolib_1.21.11-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_1.21.11-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='26.1.2'; path='topolib-neoforge-26.1.2\build\libs\BandyBus_Topolib_26.1.2-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_26.1.2-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='26.2';    path='topolib-neoforge-26.2\build\libs\BandyBus_Topolib_26.2-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_26.2-NeoForge-1.0.0-rc.2.jar' },
  @{ loader='NeoForge'; mc='26.3';    path='topolib-neoforge-26.3\build\libs\BandyBus_Topolib_26.3-NeoForge-1.0.0-rc.2.jar'; name='BandyBus_Topolib_26.3-NeoForge-1.0.0-rc.2.jar' }
)

$missing = @()
$records = @()
foreach ($entry in $entries) {
    $src = Join-Path $root $entry.path
    if (-not (Test-Path $src)) {
        $missing += $entry.name
        continue
    }
    $dst = Join-Path $out $entry.name
    Copy-Item $src $dst -Force
    $hash = (Get-FileHash $dst -Algorithm SHA256).Hash.ToLowerInvariant()
    $size = (Get-Item $dst).Length
    $records += [pscustomobject]@{
        mc = $entry.mc
        loader = $entry.loader
        name = $entry.name
        size = $size
        sha256 = $hash
    }
}

if ($missing.Count -gt 0) {
    $missing | ForEach-Object { Write-Error "MISSING: $_" }
    exit 1
}

$records = $records | Sort-Object loader, mc
$records | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $out 'rc2_jars.json') -Encoding UTF8
$records | ForEach-Object { "{0}  {1}" -f $_.sha256, $_.name } |
    Set-Content (Join-Path $out 'SHA256SUMS') -Encoding ASCII
"COLLECTED=$($records.Count) OUT=$out"
