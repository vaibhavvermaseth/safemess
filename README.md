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
| **Web Client** | Vanilla HTML5, CSS3 (Claymorphism + Dark Mode), Vanilla JS, Web Crypto API, IndexedDB |
| **Android App** | Kotlin, Jetpack Compose (Material 3), OkHttp (REST + WebSockets), Java `KeyAgreement` / `Cipher` |
| **Tunneling & Domain** | Cloudflare Tunnel (`cloudflared` over HTTP/2) on `https://safemess.d1vy.in` with Supabase Realtime backup relay |
| **Local Admin** | FastAPI (`dev-admin/`) bound strictly to `127.0.0.1:8001` |

---

## Project Structure

```text
safeMess/
├── backend/
│   ├── main.py             # FastAPI server, SQLite schema, REST & WebSocket routes
│   └── requirements.txt    # fastapi, uvicorn[standard], websockets
├── frontend/
│   ├── index.html          # Standalone web chat UI + slide-out drawer
│   ├── style.css           # Claymorphism light/dark theme
│   └── app.js              # Web Crypto ECDH/AES-GCM, IndexedDB, WS client
├── android/
│   └── app/src/main/...    # Native Kotlin + Jetpack Compose E2EE Android app
├── dev-admin/
│   ├── main.py             # Local-only admin API (user deletion & client logs)
│   └── index.html          # Local admin dashboard
├── start.sh                # One-command launcher (with optional --tunnel)
└── dev-safemess.sh         # One-command local admin launcher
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

Both clients support **Sign up with Google** and **Sign in with Google** directly on the auth screen. Existing username/password accounts can link or unlink Google only **after signing in** from Settings (**UID, Keys & Server** on Android, **Account & Security** on Web). When `instabox.sh` is suspended or unreachable, clients automatically fall back to an authenticated **Supabase Realtime** backup relay (`safemess-relay` Edge Function + ES256 signed tokens) while keeping messages E2EE, and automatically sync and return to `instabox.sh` as soon as it recovers.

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
./gradlew assembleDebug
```
The APK is generated at `android/app/build/outputs/apk/debug/app-debug.apk`.

*(For a signed release build, configure a keystore in `android/app/build.gradle.kts` and run `./gradlew assembleRelease`.)*

---

## Local Admin Dashboard (`dev safeMess`)

Inspect users, delete test accounts, and view synced client diagnostic logs locally (never exposed over the tunnel):

```bash
./dev-safemess.sh
```
Open **`http://127.0.0.1:8001`**.

---

## REST & WebSocket API

- `POST /api/register` — Register unique username (case-insensitive), password, SPKI `public_key`, and encrypted key backup
- `POST /api/login` — Authenticate and return session `token` + encrypted key backup
- `GET /api/auth/me` — Validate saved session token
- `POST /api/logout` — Revoke session token
- `GET /api/users/search?q=...` — Search users by username
- `GET /api/users/{username}/public-key` — Fetch peer SPKI public key & avatar
- `GET /api/messages/{user1}/{user2}` — Fetch encrypted message history
- `PUT /api/messages/{id}` & `DELETE /api/messages/{id}` — Edit or delete own encrypted messages
- `PUT /api/profile/avatar` & `POST /api/profile/change-password` — Update avatar or re-wrap private key with new password
- `WS /ws/{username}?token=...` — Real-time encrypted message routing
