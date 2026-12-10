# Chapter 6: Tunneling, Dev Admin & Auto-Start

Self-hosting a chat server on a personal laptop normally hits three real-world walls:
1. Your home/college Wi-Fi doesn't give you a public static IP or let you open router ports.
2. You need a local-only control panel to watch disk usage, users, and security audit logs without exposing admin endpoints to the internet.
3. The server needs to come back automatically after every laptop reboot.

Here is how **safeMess** solves all three.

---

## 6.1 Getting a Permanent Public URL (Cloudflare Named Tunnel vs. Quick Tunnels & Tailscale)

| Approach | How It Works | Pros & Cons for **safeMess** |
| :--- | :--- | :--- |
| **Cloudflare Quick Tunnel** (`*.trycloudflare.com`) | `cloudflared` opens an outbound HTTP/2 tunnel without login | Zero setup, **but generates a brand-new random URL every restart**, forcing you to re-paste links in clients. |
| **Tailscale Funnel** (Legacy) | Exposed `fedora.tail6fe4b7.ts.net` from a personal host | Worked while tied to a personal laptop, replaced when moving the primary backend to `instabox.sh`. |
| **Cloudflare Named Tunnel + Edge Privacy Worker + Supabase Fallback** (**Current Solution**) | Proxies `https://safemess.d1vy.in` -> `127.0.0.1:8000` on `instabox.sh` with Cloudflare TLS; serves `safemess.d1vy.in/privacy*` via an always-on Cloudflare Worker (`safemess-privacy`); falls back to Supabase Edge Function `safemess-relay` v3 + Realtime WS during idle suspension | **Permanent domain (`safemess.d1vy.in`), always-on Play Privacy Policy, zero-knowledge E2EE continuity during `instabox.sh` suspension, and automatic drain back to SQLite when `instabox.sh` wakes.** |

### How [start.sh](../start.sh) Connects Everything
Running `safemess` (or `safemess --tunnel`):
1. Ensures `backend/.venv` exists and has `fastapi`, `uvicorn[standard]`, `websockets`, `cryptography`, and `argon2-cffi` installed.
2. In `--tunnel` mode, launches `uvicorn` on `127.0.0.1:8000` and exposes it through `cloudflared` (named tunnel when configured, or quick tunnel as local dev fallback).

---

## 6.2 `dev safeMess`: Local-Only Admin Dashboard (`127.0.0.1:8001`)

Security rule: **Admin tools must never share the same public tunnel port as user traffic.**
Even if someone accesses `https://safemess.d1vy.in`, none of the `/api/dev/*` routes exist on port `8000`. Instead, [dev-safemess.sh](../dev-safemess.sh) binds [dev-admin/main.py](../dev-admin/main.py) strictly to loopback **`127.0.0.1:8001`**.

### What [dev-admin/main.py](../dev-admin/main.py) & [dev-admin/index.html](../dev-admin/index.html) Give You
1. **Storage & Server Caps Monitor**:
   - Tracks `chat.db` (+ `-wal` / `-shm`) against the **5 GB soft cap** and **10 GB hard burst cap**.
   - Separates text message bytes vs. pending `is_media = 1` bytes awaiting delivery.
   - Displays **reclaimable freelist pages**, SQLite `auto_vacuum` mode, and overall **laptop disk free space** (`shutil.disk_usage`).
   - One-click **Vacuum DB** (`POST /api/dev/vacuum`) and **Purge Media Queue** (`DELETE /api/dev/media-queue`).
2. **Users & Per-User Storage Consumption**:
   - Lists every registered user with Key Backup status (`Key Synced` / `Legacy Key`), active `sessions` count, queued media count/bytes, sent/received counts, profile bytes, total attributed bytes, and key fingerprint.
   - Allows sorting by storage, messages, newest, or username, plus deleting test accounts (`DELETE /api/dev/users/{username}`).
3. **Build & Runtime Health**:
   - Reads live Android `versionCode` / `versionName` directly from [build.gradle.kts](../android/app/build.gradle.kts), checks whether `app-release.apk` exists (plus size & build timestamp), and prints Python & SQLite versions.
4. **Security Audit Logs Viewer**:
   - Reads `security_audit_logs` (`login`, `account_lockout`, `idor_*`, `delete_account`, `oauth_google_*`), color-coded by outcome (`ok`, `denied`, `locked`, `error`) and filterable by level and keyword search, with optional 10s auto-refresh and `Cache-Control: no-store`.

---

## 6.3 Production `systemd` Setup & Hardening (`instabox.sh`)

We run **two `systemd` services** on `instabox.sh`: `safemess.service` (FastAPI/Uvicorn bound strictly to `127.0.0.1:8000` with `NoNewPrivileges=true`, `PrivateTmp=true`, `UMask=0077`, `SAFEMESS_DISABLE_DOCS=1`, `SAFEMESS_ALLOWED_ORIGINS=https://safemess.d1vy.in`, `SAFEMESS_OAUTH_BASE_URL=https://safemess.d1vy.in`, and ES256 fallback signing key `/etc/safemess-fallback.pem`) and `safemess-tunnel.service` (`cloudflared tunnel run --token-file` via systemd `LoadCredential`). On local development hosts, an equivalent user-session unit uses:

```ini
[Unit]
Description=safeMess E2EE Server & Cloudflare Tunnel
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
WorkingDirectory=/home/vaibhavseth/Documents/liveProjects/safeMess/backend
ExecStart=/home/vaibhavseth/Documents/liveProjects/safeMess/backend/.venv/bin/uvicorn main:app --host 127.0.0.1 --port 8000 --ws-max-size 16777216 --log-level warning
Restart=always
RestartSec=3

[Install]
WantedBy=default.target
```

Two Linux features make this rock-solid:
1. **`systemctl enable` / `systemctl --user enable` + `Restart=always`**: Launches `uvicorn` cleanly and restarts it automatically if it ever exits, while `cloudflared` keeps the Cloudflare Named Tunnel pointing to `127.0.0.1:8000`.
2. **`loginctl enable-linger "$USER"` (`Linger=yes`)** on desktop hosts ensures user services start at boot. On `instabox.sh`, whenever an idle sandbox suspends after 30 minutes (producing Cloudflare HTTP 530), clients transparently switch to Supabase Realtime fallback until `instabox.sh` wakes and drains messages back to SQLite (and periodic directory syncs skip redundant HTTPS uploads via SHA-256 digest matching whenever `(users, contacts)` hasn't changed).

---

## 6.4 Automated Daily WAL-Safe PC Database Backups

Because the developer's Windows PC sits behind residential NAT without an inbound SSH server (and `instabox.sh` suspends after 30 min idle), backups run from the PC on a Windows Task Scheduler loop:

1. **[install-backup-task.ps1](../scripts/install-backup-task.ps1)** registers task **`SafeMess-Daily-DB-Backup`** under the current Windows user with two triggers: **At Logon** (1-minute delay) and **Hourly repetition** (`StartWhenAvailable`, `AllowStartIfOnBatteries`, `MultipleInstances=IgnoreNew`).
2. **[backup-instabox-db.ps1](../scripts/backup-instabox-db.ps1)** reads connection details from gitignored `backups/.backup-config.json` (no SSH credentials are stored in git):
   - If `backups/safemess-db-YYYY-MM-DD.zip` already exists and is non-empty, it logs `SKIP` locally and exits `0` immediately without waking `instabox.sh`.
   - Once per day when the PC is on, it runs a remote Python script over SSH (`BatchMode=yes`, port `2222`) using SQLite's online backup API (`sqlite3.Connection.backup()`), verifies `PRAGMA integrity_check == 'ok'`, writes `chat.db` inside a compressed `.zip`, downloads it atomically via `scp`, validates the local zip entry, prunes backups older than `30` days, and deletes temporary files in remote `/tmp`.
   - `backups/` is listed in [.gitignore](../.gitignore) so encrypted messages, user records, and SSH backup config can never be pushed to GitHub.

Next up: **[Appendix: Glossary, API & Methods Reference](./07-Appendix-Glossary-and-Methods-Reference.md)**.
