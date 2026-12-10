<#
.SYNOPSIS
Creates a once-per-day WAL-safe zip backup of safeMess chat.db from instabox.sh.
Intended to run on logon and hourly via Windows Task Scheduler: when the PC is on
and today's zip has not yet been downloaded, it hot-copies SQLite chat.db, verifies
integrity, zips it, downloads it via SCP, and enforces 30-day retention.
#>

param(
    [switch]$Force
)

$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$BackupDir = Join-Path $RepoRoot "backups"
$ConfigPath = Join-Path $BackupDir ".backup-config.json"
$LogPath = Join-Path $BackupDir "backup.log"

New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null

function Write-Log {
    param([string]$Message)
    $ts = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    $line = "[$ts] $Message"
    Add-Content -Path $LogPath -Value $line -Encoding UTF8
    if ((Get-Item $LogPath -ErrorAction SilentlyContinue).Length -gt 524288) {
        $tail = Get-Content -Path $LogPath -Tail 500
        Set-Content -Path $LogPath -Value $tail -Encoding UTF8
    }
}

if (-not (Test-Path $ConfigPath)) {
    Write-Log "ERROR: Missing backup config at $ConfigPath"
    exit 1
}

$cfg = Get-Content -Path $ConfigPath -Raw | ConvertFrom-Json
$sshUser = [string]$cfg.ssh_user
$sshHost = [string]$cfg.ssh_host
$sshPort = [int]$cfg.ssh_port
$remoteDb = [string]$cfg.remote_db_path
$retentionDays = if ($cfg.retention_days) { [int]$cfg.retention_days } else { 30 }

if ([string]::IsNullOrWhiteSpace($sshUser) -or [string]::IsNullOrWhiteSpace($sshHost)) {
    Write-Log "ERROR: Incomplete ssh_user or ssh_host in $ConfigPath"
    exit 1
}

$today = Get-Date -Format "yyyy-MM-dd"
$destZip = Join-Path $BackupDir "safemess-db-$today.zip"

if (-not $Force -and (Test-Path $destZip) -and ((Get-Item $destZip).Length -gt 0)) {
    Write-Log "SKIP: Backup already exists for $today ($destZip)"
    exit 0
}

$remotePython = @"
import os, sqlite3, sys, tempfile, zipfile

db_path = sys.argv[1]
if not os.path.isfile(db_path):
    raise FileNotFoundError(f"Missing DB: {db_path}")

tmp_db_fd, tmp_db_path = tempfile.mkstemp(prefix="safemess-bak-", suffix=".db", dir="/tmp")
os.close(tmp_db_fd)
tmp_zip_fd, tmp_zip_path = tempfile.mkstemp(prefix="safemess-bak-", suffix=".zip", dir="/tmp")
os.close(tmp_zip_fd)

try:
    src = sqlite3.connect(db_path, timeout=30.0)
    dst = sqlite3.connect(tmp_db_path, timeout=30.0)
    try:
        src.backup(dst)
        dst.commit()
        chk = dst.execute("PRAGMA integrity_check").fetchone()
        if not chk or chk[0] != "ok":
            raise RuntimeError(f"SQLite integrity check failed: {chk}")
    finally:
        dst.close()
        src.close()

    with zipfile.ZipFile(tmp_zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        zf.write(tmp_db_path, arcname="chat.db")
finally:
    if os.path.exists(tmp_db_path):
        os.remove(tmp_db_path)

print(f"READY:{tmp_zip_path}")
"@

$sshTarget = "$sshUser@$sshHost"
$tmpLocalZip = Join-Path $BackupDir "safemess-db-$today.zip.tmp"
$remoteZipPath = $null

try {
    $escapedDb = $remoteDb.Replace("'", "'\''")
    $sshOut = $remotePython | & ssh.exe -4 -p $sshPort -o BatchMode=yes -o ConnectTimeout=15 -o ServerAliveInterval=10 $sshTarget "tr -d '\r' | python3 - '$escapedDb'" 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "SSH snapshot failed (exit $LASTEXITCODE): $($sshOut -join ' ')"
    }

    $readyLine = ($sshOut | Where-Object { $_ -match "^READY:(.+)$" } | Select-Object -Last 1)
    if (-not $readyLine) {
        throw "Unexpected remote snapshot output: $($sshOut -join ' ')"
    }
    $remoteZipPath = $readyLine -replace "^READY:", ""

    if (Test-Path $tmpLocalZip) {
        Remove-Item $tmpLocalZip -Force
    }
    $scpOut = & scp.exe -4 -P $sshPort -o BatchMode=yes -o ConnectTimeout=15 "${sshTarget}:${remoteZipPath}" "$tmpLocalZip" 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "SCP download failed (exit $LASTEXITCODE): $($scpOut -join ' ')"
    }

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zipCheck = [System.IO.Compression.ZipFile]::OpenRead($tmpLocalZip)
    try {
        $entry = $zipCheck.Entries | Where-Object { $_.FullName -eq "chat.db" } | Select-Object -First 1
        if (-not $entry -or $entry.Length -le 0) {
            throw "Downloaded zip missing valid chat.db entry"
        }
    } finally {
        $zipCheck.Dispose()
    }

    if (Test-Path $destZip) {
        Remove-Item $destZip -Force
    }
    Move-Item -Path $tmpLocalZip -Destination $destZip -Force
    $sizeKb = [math]::Round((Get-Item $destZip).Length / 1024.0, 1)
    Write-Log "OK: Saved $destZip ($sizeKb KB)"

    $cutoff = (Get-Date).AddDays(-$retentionDays)
    Get-ChildItem -Path $BackupDir -Filter "safemess-db-*.zip" | Where-Object { $_.LastWriteTime -lt $cutoff } | ForEach-Object {
        Remove-Item $_.FullName -Force -ErrorAction SilentlyContinue
        Write-Log "PRUNE: Removed expired backup $($_.Name)"
    }
} catch {
    Write-Log "ERROR: $($_.Exception.Message)"
    if (Test-Path $tmpLocalZip) {
        Remove-Item $tmpLocalZip -Force -ErrorAction SilentlyContinue
    }
    exit 1
} finally {
    if ($remoteZipPath) {
        $safeRmPath = $remoteZipPath.Replace("'", "'\''")
        & ssh.exe -4 -p $sshPort -o BatchMode=yes -o ConnectTimeout=10 $sshTarget "rm -f '$safeRmPath'" 2>$null | Out-Null
    }
}
