# rc.2 持久化验收：RCON 客户端
# 用法：. .\rc2_persist_lib.ps1; Invoke-Rcon -Port 25575 -Password topolib -Command "topolib stats"

function Send-RconPacket {
    param($Stream, [int]$Id, [int]$Type, [string]$Body)
    $bodyBytes = [System.Text.Encoding]::UTF8.GetBytes($Body)
    $length = $bodyBytes.Length + 10
    $ms = New-Object System.IO.MemoryStream
    $bw = New-Object System.IO.BinaryWriter($ms)
    $bw.Write([int]$length)
    $bw.Write([int]$Id)
    $bw.Write([int]$Type)
    $bw.Write($bodyBytes)
    $bw.Write([byte]0)
    $bw.Write([byte]0)
    $data = $ms.ToArray()
    $Stream.Write($data, 0, $data.Length)
    $Stream.Flush()
}

function Read-RconPacket {
    param($Stream)
    $hdr = New-Object byte[] 4
    $read = 0
    while ($read -lt 4) {
        $n = $Stream.Read($hdr, $read, 4 - $read)
        if ($n -le 0) { return $null }
        $read += $n
    }
    $len = [System.BitConverter]::ToInt32($hdr, 0)
    $buf = New-Object byte[] $len
    $read = 0
    while ($read -lt $len) {
        $n = $Stream.Read($buf, $read, $len - $read)
        if ($n -le 0) { break }
        $read += $n
    }
    $id = [System.BitConverter]::ToInt32($buf, 0)
    $type = [System.BitConverter]::ToInt32($buf, 4)
    $textLen = [Math]::Max(0, $len - 10)
    $text = [System.Text.Encoding]::UTF8.GetString($buf, 8, $textLen)
    return [pscustomobject]@{ Id = $id; Type = $type; Body = $text }
}

function Invoke-Rcon {
    param(
        [string]$HostName = '127.0.0.1',
        [int]$Port = 25575,
        [string]$Password = 'topolib',
        [string]$Command,
        [int]$TimeoutMs = 15000
    )
    $client = New-Object System.Net.Sockets.TcpClient
    $client.ReceiveTimeout = $TimeoutMs
    $client.SendTimeout = $TimeoutMs
    $client.Connect($HostName, $Port)
    $stream = $client.GetStream()
    try {
        Send-RconPacket -Stream $stream -Id 1 -Type 3 -Body $Password
        $auth = Read-RconPacket -Stream $stream
        if ($auth -eq $null -or $auth.Id -eq -1) {
            throw "RCON auth failed"
        }
        Send-RconPacket -Stream $stream -Id 2 -Type 2 -Body $Command
        $parts = @()
        while ($true) {
            $pkt = Read-RconPacket -Stream $stream
            if ($pkt -eq $null) { break }
            $parts += $pkt.Body
            # 命令回包通常是 Type 0；读到一个空/非空后继续到超时或空包
            if ($pkt.Body.Length -eq 0) { break }
            if ($parts.Count -gt 0 -and $Command -ne '') {
                # 再尝试读下一包；若 300ms 内没有就结束
                $client.ReceiveTimeout = 300
                try { $next = Read-RconPacket -Stream $stream } catch { $next = $null }
                if ($next -eq $null) { break }
                $parts += $next.Body
                break
            }
        }
        return ($parts -join "`n").Trim()
    }
    finally {
        $stream.Close()
        $client.Close()
    }
}

function Wait-Rcon {
    param(
        [string]$HostName = '127.0.0.1',
        [int]$Port = 25575,
        [string]$Password = 'topolib',
        [int]$TimeoutSeconds = 180
    )
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $r = Invoke-Rcon -HostName $HostName -Port $Port -Password $Password -Command ''
            return $true
        } catch {
            Start-Sleep -Milliseconds 800
        }
    }
    return $false
}
