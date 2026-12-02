# safeMess

A minimal, self-hosted, zero-knowledge **end-to-end encrypted (E2EE)** 1-on-1 chat application with a Google-inspired claymorphic web UI.

- **Frontend:** Plain HTML, CSS, and Vanilla JavaScript (no PWA, no Service Workers, no bundler). Served directly by FastAPI on `/` so users never need to enter a backend URL manually.
- **Cryptography:** Client-side Web Crypto API (`ECDH P-256` key exchange + `AES-GCM 256-bit` encryption with a fresh 12-byte IV per message). Private keys are stored non-extractably in browser `IndexedDB` and never leave the client.
- **Backend:** Decoupled Python `FastAPI` + `Uvicorn` + `WebSockets` + `SQLite` (`backend/chat.db`), ready for a future native Android client.
- **Remote Diagnostics:** Non-sensitive client errors and crypto/WebSocket events are synced to `POST /api/logs` (`client_logs` table in `chat.db`) and can be read at `GET /api/logs` or copied from the UI for Gemini debugging.

---

## 1. Run Locally (Single Command)

FastAPI now serves both the API and the `frontend/` UI from the same origin:

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000 --reload
```

Open **`http://localhost:8000`** in two browser tabs, sign up as two different users (e.g., `alice` and `bob`), search for each other in **People**, and chat.

---

## 2. Host 24/7 from an Android Smartphone (Easiest & Safest Method)

Because mobile carriers use CGNAT and dynamic IPs, opening router ports is unreliable and unsafe. The safest, zero-port-forwarding method is **Termux + Cloudflare Tunnel (`cloudflared`)**:

### Step A: Install Termux & Backend on Your Phone
1. Install **Termux** from **F-Droid** (do not use the outdated Play Store version).
2. Inside Termux, update packages and install Python + Git:
   ```bash
   pkg update && pkg upgrade -y
   pkg install python git cloudflared -y
   ```
3. Copy or `git clone` `safeMess` onto the phone, then install Python dependencies:
   ```bash
   cd safeMess/backend
   python -m venv .venv
   source .venv/bin/activate
   pip install -r requirements.txt
   ```

### Step B: Keep Termux Alive 24/7
1. Run `termux-wake-lock` in Termux so Android doesn't sleep the CPU.
2. In Android **Settings → Apps → Termux → Battery**, set it to **Unrestricted**.
3. Keep the phone plugged into a charger (ideally with an 80% charge limit if your phone supports it).

### Step C: Expose Safely Over HTTPS with Cloudflare Tunnel
1. Start `safeMess` in Termux:
   ```bash
   uvicorn main:app --host 127.0.0.1 --port 8000
   ```
2. In a second Termux session (swipe from left → **New Session**):
   - **Quick temporary URL (no account needed):**
     ```bash
     cloudflared tunnel --url http://127.0.0.1:8000
     ```
     This gives you a free `https://....trycloudflare.com` URL (with automatic HTTPS + WSS for Web Crypto & WebSockets).
   - **Permanent custom domain URL (recommended for 24/7):**
     Create a free Cloudflare account, add a domain, run `cloudflared tunnel login`, create a named tunnel pointing to `http://127.0.0.1:8000`, and route your subdomain (e.g. `https://chat.yourdomain.com`).

---

## 3. Inspect `chat.db` and Diagnostic Logs

### View Stored Logs via Browser or `curl`
```bash
curl http://localhost:8000/api/logs
```

### Inspect `chat.db` with `sqlite3`
```bash
sqlite3 backend/chat.db
```
```sql
.headers on
.mode column
SELECT id, username, substr(public_key, 1, 28) || '...' AS pubkey, created_at FROM users;
SELECT id, sender, recipient, substr(ciphertext, 1, 24) || '...' AS cipher, iv, timestamp FROM messages;
SELECT id, username, level, event, created_at FROM client_logs ORDER BY id DESC LIMIT 20;
.quit
```
