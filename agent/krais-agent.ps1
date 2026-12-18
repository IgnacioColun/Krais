<#
.SYNOPSIS
  Krais LAN Ping & Sync Agent para Windows (Sin dependencias externas, sin permisos Admin requeridos).
.DESCRIPTION
  Sirve la app web Krais en la red local y expone API real de ICMP Ping, prueba TCP y sincronizacion de racks.
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\agent\krais-agent.ps1 -Port 8787
#>
param(
  [int]$Port = 8787,
  [string]$BindAddress = "0.0.0.0"
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
$TeamFile = Join-Path $RootDir "data\team-workspace.json"

$MimeTypes = @{
  ".html" = "text/html; charset=utf-8"
  ".js"   = "application/javascript; charset=utf-8"
  ".css"  = "text/css; charset=utf-8"
  ".json" = "application/json; charset=utf-8"
  ".svg"  = "image/svg+xml"
  ".png"  = "image/png"
  ".jpg"  = "image/jpeg"
  ".webp" = "image/webp"
  ".ico"  = "image/x-icon"
  ".webmanifest" = "application/manifest+json; charset=utf-8"
}

function Send-HttpResponse($Stream, [int]$StatusCode, [string]$StatusText, [string]$ContentType, [byte[]]$BodyBytes) {
  $headers = @(
    "HTTP/1.1 $StatusCode $StatusText",
    "Content-Type: $ContentType",
    "Content-Length: $($BodyBytes.Length)",
    "Access-Control-Allow-Origin: *",
    "Access-Control-Allow-Methods: GET, PUT, OPTIONS",
    "Access-Control-Allow-Headers: Content-Type",
    "Access-Control-Allow-Private-Network: true",
    "Cache-Control: no-store",
    "Connection: close",
    "",
    ""
  ) -join "`r`n"
  $headerBytes = [System.Text.Encoding]::ASCII.GetBytes($headers)
  $Stream.Write($headerBytes, 0, $headerBytes.Length)
  if ($BodyBytes.Length -gt 0) {
    $Stream.Write($BodyBytes, 0, $BodyBytes.Length)
  }
  $Stream.Flush()
}

function Send-Json($Stream, [int]$Code, $Obj) {
  $json = $Obj | ConvertTo-Json -Depth 12 -Compress
  $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
  $text = if ($Code -eq 200) { "OK" } elseif ($Code -eq 400) { "Bad Request" } else { "Error" }
  Send-HttpResponse $Stream $Code $text "application/json; charset=utf-8" $bytes
}

function Parse-Query([string]$QueryStr) {
  $map = @{}
  if (-not $QueryStr) { return $map }
  foreach ($pair in ($QueryStr.TrimStart('?') -split '&')) {
    if (-not $pair) { continue }
    $kv = $pair -split '=', 2
    $k = [System.Uri]::UnescapeDataString($kv[0])
    $v = if ($kv.Length -gt 1) { [System.Uri]::UnescapeDataString($kv[1]) } else { "" }
    $map[$k] = $v
  }
  return $map
}

function Invoke-IcmpPing([string]$TargetHost, [int]$Count) {
  if ($TargetHost -notmatch '^[a-zA-Z0-9._:-]{2,253}$') {
    throw "Host invalido"
  }
  $Count = [Math]::Max(1, [Math]::Min(10, $Count))
  $pinger = New-Object System.Net.NetworkInformation.Ping
  $samples = @()
  $resolvedIp = $TargetHost
  $ttlLast = $null

  for ($i = 1; $i -le $Count; $i++) {
    try {
      $reply = $pinger.Send($TargetHost, 1600)
      if ($reply.Status -eq [System.Net.NetworkInformation.IPStatus]::Success) {
        if ($reply.Address) { $resolvedIp = $reply.Address.ToString() }
        $ttl = if ($reply.Options) { $reply.Options.Ttl } else { $null }
        if ($ttl) { $ttlLast = $ttl }
        $rtt = [Math]::Round([double]$reply.RoundtripTime, 1)
        $samples += [ordered]@{ seq = $i; ok = $true; rttMs = $rtt; ttl = $ttl; status = "ICMP Echo Reply" }
      } else {
        $samples += [ordered]@{ seq = $i; ok = $false; rttMs = $null; ttl = $null; status = $reply.Status.ToString() }
      }
    } catch {
      $samples += [ordered]@{ seq = $i; ok = $false; rttMs = $null; ttl = $null; status = $_.Exception.Message }
    }
  }
  $pinger.Dispose()

  $rtts = @($samples | Where-Object { $_.ok } | ForEach-Object { [double]$_.rttMs })
  $recv = $rtts.Count
  $loss = [Math]::Round((($Count - $recv) / $Count) * 100)
  return [ordered]@{
    ok = ($recv -gt 0)
    host = $TargetHost
    resolvedIp = $resolvedIp
    sent = $Count
    received = $recv
    lossPct = $loss
    minMs = if ($recv -gt 0) { ($rtts | Measure-Object -Minimum).Minimum } else { $null }
    avgMs = if ($recv -gt 0) { [Math]::Round(($rtts | Measure-Object -Average).Average, 1) } else { $null }
    maxMs = if ($recv -gt 0) { ($rtts | Measure-Object -Maximum).Maximum } else { $null }
    ttl = $ttlLast
    samples = $samples
  }
}

function Invoke-TcpProbe([string]$TargetHost, [string]$PortsRaw) {
  if ($TargetHost -notmatch '^[a-zA-Z0-9._:-]{2,253}$') { throw "Host invalido" }
  $portNums = @($PortsRaw -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '^\d+$' } | ForEach-Object { [int]$_ } | Select-Object -First 12)
  if ($portNums.Count -eq 0) { $portNums = @(22, 80, 443, 3389, 8080) }

  $results = @()
  foreach ($p in $portNums) {
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $client = New-Object System.Net.Sockets.TcpClient
    $open = $false
    try {
      $ar = $client.BeginConnect($TargetHost, $p, $null, $null)
      $ok = $ar.AsyncWaitHandle.WaitOne(750, $false)
      if ($ok -and $client.Connected) {
        $client.EndConnect($ar)
        $open = $true
      }
    } catch {
      $open = $false
    } finally {
      $sw.Stop()
      $client.Close()
    }
    $results += [ordered]@{ port = $p; open = $open; ms = [Math]::Round($sw.Elapsed.TotalMilliseconds, 1) }
  }
  return [ordered]@{ ok = $true; host = $TargetHost; ports = $results }
}

$ipBind = if ($BindAddress -eq "0.0.0.0") { [System.Net.IPAddress]::Any } else { [System.Net.IPAddress]::Parse($BindAddress) }
$listener = New-Object System.Net.Sockets.TcpListener($ipBind, $Port)
$listener.Start()

$lanIps = @([System.Net.Dns]::GetHostAddresses([System.Net.Dns]::GetHostName()) |
  Where-Object { $_.AddressFamily -eq [System.Net.Sockets.AddressFamily]::InterNetwork -and $_.ToString() -ne "127.0.0.1" } |
  ForEach-Object { $_.ToString() })

Write-Host ""
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "  KRAIS LAN AGENT ACTIVO (Windows PowerShell)" -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "  Local : http://127.0.0.1:$Port"
foreach ($lip in $lanIps) {
  Write-Host "  Celular / LAN : http://${lip}:$Port" -ForegroundColor Yellow
}
Write-Host "  Presiona Ctrl+C para detener."
Write-Host ""

try {
  while ($true) {
    $tcpClient = $listener.AcceptTcpClient()
    $tcpClient.ReceiveTimeout = 5000
    $tcpClient.SendTimeout = 8000
    $stream = $tcpClient.GetStream()
    try {
      $rawBuf = New-Object System.Collections.Generic.List[byte]
      $tmp = New-Object byte[] 4096
      $headerEnd = -1
      while ($headerEnd -lt 0) {
        $n = $stream.Read($tmp, 0, $tmp.Length)
        if ($n -le 0) { break }
        for ($i = 0; $i -lt $n; $i++) { [void]$rawBuf.Add($tmp[$i]) }
        $arr = $rawBuf.ToArray()
        for ($j = 0; $j -le ($arr.Length - 4); $j++) {
          if ($arr[$j] -eq 13 -and $arr[$j+1] -eq 10 -and $arr[$j+2] -eq 13 -and $arr[$j+3] -eq 10) {
            $headerEnd = $j + 4
            break
          }
        }
        if ($rawBuf.Count -gt 65536) { break }
      }
      if ($headerEnd -lt 0) { $tcpClient.Close(); continue }

      $allBytes = $rawBuf.ToArray()
      $headerStr = [System.Text.Encoding]::ASCII.GetString($allBytes, 0, $headerEnd)
      $headerLines = $headerStr -split "`r`n"
      $requestLine = $headerLines[0]
      if (-not $requestLine) { $tcpClient.Close(); continue }

      $parts = $requestLine -split ' '
      $method = $parts[0]
      $rawTarget = if ($parts.Length -gt 1) { $parts[1] } else { "/" }

      $contentLength = 0
      foreach ($line in $headerLines) {
        if ($line -match '^Content-Length:\s*(\d+)') {
          $contentLength = [int]$matches[1]
        }
      }

      $bodyStr = ""
      if ($contentLength -gt 0) {
        $bodyList = New-Object System.Collections.Generic.List[byte]
        for ($k = $headerEnd; $k -lt $allBytes.Length; $k++) {
          if ($bodyList.Count -lt $contentLength) { [void]$bodyList.Add($allBytes[$k]) }
        }
        while ($bodyList.Count -lt $contentLength) {
          $need = [Math]::Min($tmp.Length, $contentLength - $bodyList.Count)
          $n = $stream.Read($tmp, 0, $need)
          if ($n -le 0) { break }
          for ($i = 0; $i -lt $n; $i++) { [void]$bodyList.Add($tmp[$i]) }
        }
        $bodyStr = [System.Text.Encoding]::UTF8.GetString($bodyList.ToArray())
      }

      if ($method -eq "OPTIONS") {
        Send-HttpResponse $stream 204 "No Content" "text/plain" ([byte[]]@())
        $tcpClient.Close()
        continue
      }

      $qSplit = $rawTarget -split '\?', 2
      $reqPath = $qSplit[0]
      $qRaw = if ($qSplit.Length -gt 1) { $qSplit[1] } else { "" }
      $query = Parse-Query $qRaw

      if ($reqPath -eq "/api/health") {
        Send-Json $stream 200 ([ordered]@{
          app = "krais-agent"
          version = "1.0.0"
          platform = "windows-powershell"
          hostname = [System.Net.Dns]::GetHostName()
        })
      }
      elseif ($reqPath -eq "/api/ping") {
        try {
          $cnt = if ($query["count"]) { [int]$query["count"] } else { 4 }
          $res = Invoke-IcmpPing $query["host"] $cnt
          Send-Json $stream 200 $res
        } catch {
          Send-Json $stream 400 @{ error = $_.Exception.Message }
        }
      }
      elseif ($reqPath -eq "/api/tcp") {
        try {
          $res = Invoke-TcpProbe $query["host"] $query["ports"]
          Send-Json $stream 200 $res
        } catch {
          Send-Json $stream 400 @{ error = $_.Exception.Message }
        }
      }
      elseif ($reqPath -eq "/api/workspace") {
        if ($method -eq "PUT") {
          $utf8 = New-Object System.Text.UTF8Encoding($false)
          [System.IO.File]::WriteAllText($TeamFile, $bodyStr, $utf8)
          Send-Json $stream 200 @{ ok = $true; saved = $true }
        } else {
          if (Test-Path $TeamFile) {
            $bytes = [System.IO.File]::ReadAllBytes($TeamFile)
            Send-HttpResponse $stream 200 "OK" "application/json; charset=utf-8" $bytes
          } else {
            Send-Json $stream 200 @{ racks = @() }
          }
        }
      }
      else {
        $rel = if ($reqPath -eq "/") { "index.html" } else { $reqPath.TrimStart('/') }
        $rel = $rel -replace '/', '\'
        $fullPath = [System.IO.Path]::GetFullPath((Join-Path $RootDir $rel))
        if (-not $fullPath.StartsWith($RootDir) -or -not (Test-Path $fullPath -PathType Leaf)) {
          $nf = [System.Text.Encoding]::UTF8.GetBytes("404 Not Found")
          Send-HttpResponse $stream 404 "Not Found" "text/plain" $nf
        } else {
          $ext = [System.IO.Path]::GetExtension($fullPath).ToLower()
          $mime = if ($MimeTypes.ContainsKey($ext)) { $MimeTypes[$ext] } else { "application/octet-stream" }
          $bytes = [System.IO.File]::ReadAllBytes($fullPath)
          Send-HttpResponse $stream 200 "OK" $mime $bytes
        }
      }
    } catch {
      Write-Host "[Krais-Err] $($_.Exception.ToString())" -ForegroundColor Red
    } finally {
      $tcpClient.Close()
    }
  }
} finally {
  $listener.Stop()
}
