# safeMess

A self-hosted, zero-knowledge **end-to-end encrypted (E2EE)** 1-on-1 messaging application with a standalone **Web Client**, a native **Android (Kotlin + Jetpack Compose)** app, and a local-only **Admin Dashboard** (`dev safeMess`).

---

## Architecture & Security Model

- **Zero-Knowledge Server:** The backend never receives plaintext messages or unencrypted private keys. It only stores public keys, password-wrapped key backups, and Base64 `ciphertext` + `iv` pairs.
- **Key Exchange:** `ECDH` on curve `P-256` (`secp256r1`), with public keys exported in cross-platform **X.509 SPKI Base64** format.
- **Message Encryption:** `AES-GCM` (256-bit) using the ECDH-derived shared secret and a fresh random **12-byte IV** per message.
- **Multi-Device Key Sync:** On sign-up, the client wraps the `PKCS#8` private key locally with a key derived from the user's password (`PBKDF2-HMAC-SHA256`, 100,000 iterations + `AES-GCM-256`) before uploading the encrypted backup. On login from another device, the private key is unwrapped locally.

---

## Tech Stack

| Component | Technology |
| :--- | :--- |
| **Backend & DB** | Python, FastAPI, Uvicorn, WebSockets, SQLite (`chat.db`) |
| **Web Client** | Vanilla HTML5, CSS3 (Unified Material You Sapphire & Obsidian Slate theme), Vanilla JS, Web Crypto API, IndexedDB v5 |
| **Android App** | Kotlin, Jetpack Compose (Material 3), OkHttp (REST + WebSockets), Java `KeyAgreement` / `Cipher` |
| **Tunneling & Domain** | Cloudflare Tunnel (`cloudflared` over HTTP/2) on `https://safemess.d1vy.in` with Supabase Realtime backup relay |
| **Local Admin** | FastAPI (`dev-admin/`) bound strictly to `127.0.0.1:8001` |

---

## Project Structure

```text
safeMess/
├── SECURITY_AUDIT.md        # OWASP MASVS / API Top 10 audit, scans & Play permission matrix
├── backend/
│   ├── main.py & routers/   # Modular FastAPI server (GZipMiddleware), SQLite WAL + covering indexes (db.py), schemas & WebSocket manager
│   ├── security.py          # Argon2id, @handle rules, rate limits, lockouts & security audit logs
│   ├── google_auth.py       # Supabase Google OAuth PKCE & Android deep-link handler
│   ├── fallback_sync.py     # ES256 fallback relay tokens, SHA-256 digest-skipped sync & drain loop
│   ├── tests/               # Pytest OWASP API, IDOR, Argon2id, block/report, index, sync, privacy, schedule & nested group test suite (16 tests)
│   └── requirements.txt     # fastapi, uvicorn[standard], websockets, cryptography, argon2-cffi
├── frontend/
│   ├── index.html           # Standalone web chat UI + slide-out drawer
│   ├── style.css            # Unified Material You Sapphire (#0B57D0) & Obsidian Slate (#0E1621) theme
│   ├── app.js, crypto.js, storage.js, utils.js # ES-module Web Crypto, IndexedDB v5 (keypairs/media_cache/users_cache/hidden_messages), sharedKeyCache, multi-select, photo/video viewer, avatar editor & WS client
│   ├── privacy.html         # Always-on Privacy Policy (/privacy)
│   └── delete-account.*     # Self-service Web Account Deletion portal (/delete-account)
├── android/
│   └── app/                 # Native Kotlin + Compose app (R8, SecurePrefs, ImageBitmapCache, LocalCacheStore, play & sideload flavors)
├── dev-admin/
│   ├── main.py              # Local-only admin API (user deletion & security audit logs)
│   └── index.html           # Local admin dashboard
├── docs/
│   ├── CONTEXT.md           # Living engineering context & project ledger
│   └── *.md                 # Complete chapter-wise engineering guide
├── scripts/
│   ├── backup-instabox-db.ps1   # Daily WAL-safe SQLite hot backup -> zip downloader
│   └── install-backup-task.ps1  # Windows Task Scheduler installer (AtLogOn + hourly)
├── start.sh                 # One-command launcher (with optional --tunnel)
└── dev-safemess.sh          # One-command local admin launcher
```

---

## Quick Start (Backend + Web Client)

### 1. Run Locally
```bash
git clone https://github.com/<your-username>/safeMess.git
cd safeMess
./start.sh
```
Open **`http://localhost:8000`** in your browser. FastAPI serves both the web frontend and the backend API from the same origin.

### 2. Expose Over HTTPS on `https://safemess.d1vy.in` (Cloudflare Tunnel)
Install `cloudflared`, configure your named tunnel (via `~/.cloudflared/config.yml`, `SAFEMESS_CLOUDFLARE_TUNNEL`, or `SAFEMESS_CLOUDFLARE_TOKEN`) pointing `safemess.d1vy.in` to `http://127.0.0.1:8000`, and run:
```bash
./start.sh --tunnel
```
This exposes safeMess permanently at **`https://safemess.d1vy.in`** over HTTP/2 so both the web app and Android app connect from any network without Tailscale. (Pass `./start.sh --tunnel --quick` if you ever want a temporary `trycloudflare.com` quick tunnel.)

---

## Google sign-in & Supabase Realtime fallback

Both clients support **Sign up with Google** and **Sign in with Google** directly on the auth screen. Existing `@username`/password accounts can link or unlink Google only **after signing in** from Settings (**`@Username, Keys & Security`** on Android, **Account & Security** on Web). When `instabox.sh` is suspended or unreachable, clients automatically fall back to an authenticated **Supabase Realtime** backup relay (`safemess-relay` v3 Edge Function + ES256 signed tokens) while keeping messages E2EE, and automatically sync and return to `instabox.sh` as soon as it recovers.

1. Enable Google in the Supabase project's [Auth providers](https://supabase.com/dashboard/project/_/auth/providers). Enter the Google OAuth Web client ID and secret there, and register Supabase's callback URL with Google.
2. Add `<SafeMess origin>/api/oauth/google/callback` to [Supabase Auth redirect URLs](https://supabase.com/dashboard/project/_/auth/url-configuration).
3. Set these environment variables on the FastAPI process and restart it:

   | Variable | Value |
   | --- | --- |
   | `SUPABASE_URL` | The Supabase project's HTTPS URL |
   | `SUPABASE_PUBLISHABLE_KEY` | The project's publishable API key |
   | `SAFEMESS_OAUTH_BASE_URL` | The SafeMess origin that browsers and Android can reach, such as `https://safemess.d1vy.in` |
   | `SAFEMESS_FALLBACK_PRIVATE_KEY_PATH` | Path to the ES256 PEM private key used to sign fallback relay tokens (defaults to `/etc/safemess-fallback.pem`) |

The SafeMess origin uses HTTPS. Loopback HTTP is available for local development. The sign-in button appears when the FastAPI settings are present.

## Build the Android App

```bash
cd android
./gradlew assemblePlayDebug
```
For signed R8-minified releases (requiring `android/keystore.properties` or `SAFEMESS_*` env vars):
- **Google Play flavor** (omits `REQUEST_INSTALL_PACKAGES`, signed with `play-upload-keystore.jks`): `./gradlew assemblePlayRelease`
- **Self-hosted OTA flavor** (includes OTA updater, signed with `safemess-release.jks`): `./gradlew assembleSideloadRelease`

---

## Local Admin Dashboard (`dev safeMess`) & Documentation

Inspect users, delete test accounts, and view server-side security audit logs locally (never exposed over the tunnel):

```bash
./dev-safemess.sh
```
Open **`http://127.0.0.1:8001`**. Full engineering documentation lives in [docs/00-Table-of-Contents.md](./docs/00-Table-of-Contents.md), the living project ledger in [docs/CONTEXT.md](./docs/CONTEXT.md), and the security/Play audit report in [SECURITY_AUDIT.md](./SECURITY_AUDIT.md).

---

## REST & WebSocket API

- `GET /api/users/check-username?username=` — Check Instagram-style `@username` validity & availability
- `POST /api/register` — Register `@username`, Argon2id verifier, SPKI `public_key`, and encrypted key backup
- `POST /api/login` — Rate-limited login returning expiring session `token`, encrypted key backup, and `fallback`
- `GET /api/auth/me` & `POST /api/auth/logout-all` — Validate session or revoke all devices via `token_version`
- `POST /api/contacts/add` & `GET /api/users/search?q=` — Add mutual contacts by `@username` and search
- `GET /api/contacts/blocked`, `POST /api/contacts/block`, `DELETE /api/contacts/block/{username}`, & `POST /api/contacts/report` — Play UGC block & abuse reporting controls
- `GET /api/users/{username}/public-key` — Fetch peer SPKI public key & avatar (requires auth + mutual contact)
- `GET /api/messages/{user1}/{user2}`, `POST /api/messages/send`, & `POST/GET/DELETE /api/messages/schedule*` — Fetch history, send via HTTP fallback, or schedule E2EE delivery
- `PUT /api/messages/{id}` & `DELETE /api/messages/{id}` — Edit or delete own encrypted messages
- `PUT /api/profile/handle`, `PUT /api/profile/avatar`, `GET/PUT /api/profile/privacy`, `POST /api/profile/change-password`, & `POST /api/profile/delete-account` — Manage identity, online status privacy, re-wrap keys, or permanently delete account
- `GET /privacy` & `GET /delete-account` — Public Privacy Policy and self-service Account Deletion Portal
- `WS /ws/{username}?token=...` — Real-time encrypted message routing
