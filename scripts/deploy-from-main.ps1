# Deploy safeMess to instabox.sh ONLY from a clean `main` branch.
$ErrorActionPreference = "Stop"

$git = "C:\Program Files\Git\cmd\git.exe"
$branch = (& $git branch --show-current).Trim()
if ($branch -ne "main") {
    Write-Error "Refusing to deploy from '$branch'. Merge 'divyansh' into 'main' and checkout 'main' first."
    exit 1
}

$dirty = (& $git status --porcelain)
if ($dirty) {
    Write-Error "Working tree is not clean. Commit or stash changes before deploying from 'main'."
    exit 1
}

$h = "ibssh_qdkul6qr2tougwwdfrtuj63sm4@ssh.instabox.sh"
$r = "/data/safemess-release-4ac3d8e896ea"

scp -4 -P 2222 backend\*.py "${h}:${r}/backend/"
scp -4 -P 2222 backend\routers\*.py "${h}:${r}/backend/routers/"
scp -4 -P 2222 frontend\* "${h}:${r}/frontend/"

$apk = "android\app\build\outputs\apk\sideload\release\app-sideload-release.apk"
if (Test-Path $apk) {
    scp -4 -P 2222 $apk "${h}:${r}/backend/updates/app-release.apk"
}

ssh -4 -p 2222 $h "sudo -n systemctl restart safemess.service && sleep 2 && systemctl is-active safemess.service safemess-tunnel.service"
Write-Output "Deployed 'main' ($(& $git rev-parse --short HEAD)) to instabox.sh."
