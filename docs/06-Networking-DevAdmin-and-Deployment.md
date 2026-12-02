# Chapter 6: Tunneling, Dev Admin & Auto-Start

Self-hosting a chat server on a personal laptop normally hits three real-world walls:
1. Your home/college Wi-Fi doesn't give you a public static IP or let you open router ports.
2. You need a local-only control panel to watch disk usage, users, and client crashes without exposing admin endpoints to the internet.
3. The server needs to come back automatically after every laptop reboot.

Here is how **safeMess** solves all three.

---

## 6.1 Getting a Permanent Public URL (Cloudflare vs. `playit.gg` vs. Tailscale Funnel)

| Approach | How It Works | Pros & Cons for **safeMess** |
| :--- | :--- | :--- |
| **Cloudflare Quick Tunnel** (`*.trycloudflare.com`) | `cloudflared` opens an outbound HTTP/2 tunnel without login | Zero setup, **but generates a brand-new random URL every restart**, forcing you to re-paste links in the Android app. |
| **`playit.gg`** | TCP/UDP game-server tunnel (great for Minecraft) | Free tier gives raw `host:port` TCP without HTTPS/TLS, which **breaks WebCrypto (`crypto.subtle`) in browsers** and exposes unencrypted WebSockets at the transport layer. |
| **Tailscale Funnel** (**Current Solution**) | Proxies `https://fedora.tail6fe4b7.ts.net` → `127.0.0.1:8000` with automatic Let's Encrypt TLS | **100% free, unlimited bandwidth, permanent HTTPS + WSS URL**, works from any phone/browser without installing Tailscale on friends' phones. |

### How [start.sh](../start.sh) Connects Everything
Running `safemess` (or `safemess --tunnel`):
1. Ensures `backend/.venv` exists and has `fastapi`, `uvicorn[standard]`, and `websockets` installed.
2. In `--tunnel` mode, inspects `tailscale status --json`: if `BackendState == "Running"`, it launches `uvicorn` on `127.0.0.1:8000` and exposes it permanently via `tailscale funnel 8000` (with `safemess --tunnel --cloudflare` kept only as an offline fallback).

---

## 6.2 `dev safeMess`: Local-Only Admin Dashboard (`127.0.0.1:8001`)

Security rule: **Admin tools must never share the same public tunnel port as user traffic.**
Even if someone accesses `https://fedora.tail6fe4b7.ts.net`, none of the `/api/dev/*` routes exist on port `8000`. Instead, [dev-safemess.sh](../dev-safemess.sh) binds [dev-admin/main.py](../dev-admin/main.py) strictly to loopback **`127.0.0.1:8001`**.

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
4. **Error Messages & Client Logs Viewer**:
   - Color-coded log stream (`error` = red, `warn` = amber, `info` = blue) filterable by level (`all`, `error`, `warn`, `info`) and keyword search, with optional 10s auto-refresh and `Cache-Control: no-store` so the UI never shows stale cached HTML.

---

## 6.3 Automatic Startup on Laptop Reboot (`systemd --user`)

You should never have to remember to open a terminal and type `safemess --tunnel` after restarting Fedora. We configured a **systemd user service** (`~/.config/systemd/user/safemess.service`):

```ini
[Unit]
Description=safeMess E2EE Server & Tailscale Funnel
After=network-online.target tailscaled.service
Wants=network-online.target

[Service]
Type=simple
WorkingDirectory=/home/vaibhavseth/Documents/liveProjects/safeMess/backend
ExecStart=/home/vaibhavseth/Documents/liveProjects/safeMess/backend/.venv/bin/uvicorn main:app --host 127.0.0.1 --port 8000 --ws-max-size 16777216 --log-level warning
ExecStartPost=-/usr/bin/tailscale funnel --bg 8000
Restart=always
RestartSec=3

[Install]
WantedBy=default.target
```

Two Linux features make this rock-solid:
1. **`systemctl --user enable safemess.service`** + **`Restart=always`**: Launches `uvicorn` cleanly and restarts it within 3 seconds if it ever crashes, while `tailscale funnel --bg 8000` ensures Tailscale's persistent proxy points to port `8000`.
2. **`loginctl enable-linger "$USER"` (`Linger=yes`)**: Normally, user systemd services only start after you log into the desktop. With **linger enabled**, Fedora starts your user manager — and therefore **safeMess** — **immediately on boot before anyone even logs in**!

Next up: **[Appendix: Glossary, API & Methods Reference](./07-Appendix-Glossary-and-Methods-Reference.md)**.
