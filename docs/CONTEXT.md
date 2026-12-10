# safeMess — Project Context & Engineering Ledger (`CONTEXT.md`)

> **Purpose:** Living source of truth for any AI agent or engineer working on **safeMess**. Update this file **and** [FEATURE_TRACKER.md](./FEATURE_TRACKER.md) (plus the side-pane `safemess_progress_tracker.html` dashboard) at the end of every meaningful change (`To Add`, `Added`, `Fixed`, `Changed`, `Removed`).
> **Branch & Release Policy:** Develop and test all changes on `divyansh`. **Only deploy/roll out to `instabox.sh` (`https://safemess.d1vy.in` & OTA APK) from `main`** after merging `divyansh` into `main` (enforced by `scripts/deploy-from-main.ps1`).
> **Backward-Compatibility Rule:** All updates must remain compatible with older app versions. New API/WS fields must be additive/optional, and when an older client receives an unsupported `__safemess__` feature envelope, it must gracefully display `"This message uses a newer safeMess feature. Update the app to check it out."` instead of crashing or failing decryption.
> **Product Motto:** *"Your Conversations belong to you."*
> **Location:** `docs/CONTEXT.md`
> **Last Verified Baseline:** `v2.9.0` (`versionCode = 35`, branch `divyansh`), deployed on `https://safemess.d1vy.in` & audited on branch `divyansh`.

---

## 1. High-Level Architecture & Goals

**safeMess** is a zero-knowledge, end-to-end encrypted (E2EE) 1-on-1 messaging platform with Web and native Android clients.

- **E2EE Model (Unchanged Core Invariant):**
  - **Key Exchange:** ECDH `P-256` (`secp256r1`, X.509 SPKI public key, PKCS#8 private key).
  - **Message Encryption:** `AES-256-GCM` with fresh random 12-byte IV per message and 128-bit authentication tag.
  - **Key Backup:** Private key wrapped locally using PBKDF2-HMAC-SHA256 (`100,000` iterations, 16-byte salt) + `AES-256-GCM` (12-byte IV) with the user's backup password before syncing to the server.
  - **Zero-Knowledge Guarantee:** Neither `instabox.sh` (`chat.db`), Cloudflare, nor Supabase fallback tables ever receive plaintext messages, unencrypted private keys, or backup passwords.
- **Dual-Transport Continuity:**
  - **Primary:** Self-hosted FastAPI + SQLite on `instabox.sh` exposed via Cloudflare Named Tunnel at `https://safemess.d1vy.in`.
  - **Fallback:** Free `instabox.sh` instances auto-suspend after 30 minutes of idle time (freezing `cloudflared` and producing Cloudflare HTTP `530` / Error `1033`). When primary is unreachable, clients switch seamlessly to Supabase Edge Function `safemess-relay` + Supabase Realtime Broadcast (`realtime:inbox:<inbox_key>`), then drain queued fallback messages back into SQLite and switch exclusively back to `instabox.sh` once `/api/health` returns `200 OK`.

---

## 2. Repository Map

| Path | Role |
| :--- | :--- |
| `backend/security.py` | Argon2id password hashing + legacy PBKDF2 verification/rehash, `@username` Instagram-style handle validation & reserved blocklist, trusted `CF-Connecting-IP` extraction, sliding-window rate limiter, progressive per-account brute-force lockout (`auth_failures`), `security_audit_logs` writer |
| `backend/main.py`, `config.py`, `db.py`, `schemas.py`, `ws_manager.py`, `routers/` | Modularized FastAPI REST + WebSocket server (`v2.4.1`–`v2.8.0`): `routers/auth.py`, `contacts.py`, `messages.py`, `groups.py` (nested tree groups, `1200×400` banners, roles, slowmode, audit logs), `public.py`, `GZipMiddleware(minimum_size=512)`, SQLite WAL + covering indexes, centralized Pydantic `schemas.py`, `ConnectionManager` |
| `backend/tests/` | Modular pytest OWASP API security, IDOR, Argon2id, brute-force, session TTL/revocation, account deletion, block/report, SQLite index, digest skip, WebSocket safety, online status privacy, disappearing messages, scheduled messages, and nested tree groups test suite (`16/16` passing) |
| `backend/google_auth.py` | Supabase Google OAuth PKCE flow (`/api/oauth/google/*`) with strict `HTTPSConnection` exchange, Android deep-link callback (`safemess://oauth/google`), `428 signup_required`, authenticated link/unlink, audit logging |
| `backend/fallback_sync.py` | ES256 (`P-256`) fallback token signer (`/etc/safemess-fallback.pem`, 7-day TTL + `token_version`), SHA-256 digest-skipped directory/contacts sync (`_last_directory_digest`), drain + `ack_drained` loop over verified HTTPS |
| `backend/requirements.txt` | Python dependencies (`fastapi`, `uvicorn[standard]`, `websockets`, `cryptography`, `argon2-cffi>=23.1.0`) |
| `dev-admin/main.py`, `dev-admin/index.html` | Local-only admin dashboard bound strictly to `127.0.0.1:8001` via `dev-safemess.sh` (displays `security_audit_logs`) |
| `frontend/privacy.html`, `frontend/delete-account.html`, `frontend/delete-account.js` | Public Privacy Policy (`divyanshlabs.support@gmail.com`) and self-service Account Deletion Portal served at `/privacy` and `/delete-account` (CSP `script-src 'self'` compliant) |
| `frontend/index.html`, `app.js`, `crypto.js`, `storage.js`, `utils.js`, `style.css` | Zero-build ES module Web client (`v2.4.1`, unified Sapphire/Obsidian Material You UI theme parity, `@username` live checks, Block/Report drawer + Unblock settings, `IndexedDB` v5 [`keypairs`, `media_cache`, `users_cache`, `hidden_messages`], `sharedKeyCache` ECDH cache, multi-select 1 vs 2+ actions, in-app photo/video viewer, clickable avatar Crop/Rotate/Adjust editor, XSS-hardened DOM rendering & timer cleanup) |
| `.github/workflows/ci.yml` | GitHub Actions CI running `pytest backend/tests`, `bandit -ll`, `pip-audit`, Node JS syntax checks, and `./gradlew testPlayDebugUnitTest lintPlayDebug` |
| `android/app/build.gradle.kts`, `android/app/proguard-rules.pro` | Android Gradle config (`v2.8.0` `versionCode = 32`, externalized `keystore.properties` signing, R8 shrinking/obfuscation `isMinifyEnabled = true`, `play` & `sideload` product flavors) |
| `android/app/src/main/AndroidManifest.xml`, `src/sideload/AndroidManifest.xml` | Manifest permissions (`allowBackup="false"`, `usesCleartextTraffic="false"`, `network_security_config`), with `REQUEST_INSTALL_PACKAGES` strictly isolated to `sideload` flavor |
| `android/app/src/main/kotlin/com/safemess/app/crypto/SecurePrefs.kt`, `AppLockHelper.kt` | AndroidKeyStore AES-256-GCM encrypted SharedPreferences wrapper + App Lock salted SHA-256 PIN & `BiometricPrompt` helper |
| `android/app/src/main/kotlin/com/safemess/app/ui/LocalCacheStore.kt`, `components/ImageBitmapCache.kt` | Persistent `chat_cache`, `media_cache`, `directory_cache`, and `hidden_messages` hydration/removal + bounded 12 MiB LRU bitmap cache (`RGB_565` avatars & subsampled message images) |
| `android/app/src/main/kotlin/com/safemess/app/ui/components/MediaViewerDialog.kt`, `AvatarEditorDialog.kt` | In-app `HorizontalPager` photo & `VideoView` gallery viewer (sent/received) and interactive Crop, Rotate (`-90°/+90°`), Brightness/Contrast/Saturation avatar editor wired to sign-up, Chats bar, Drawer & Settings |
| `android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt`, `ui/SafeMessViewModel.kt` | Shared `OkHttpClient` `ConnectionPool` (`healthClient = client.newBuilder()`), `peerCryptoCache` session ECDH cache, and `searchQuery` preview-scan skipping |
| `scripts/backup-instabox-db.ps1`, `scripts/install-backup-task.ps1` | Automated Windows Task Scheduler (`SafeMess-Daily-DB-Backup`, logon + hourly) performing WAL-safe SQLite hot backup -> zip -> `backups/safemess-db-YYYY-MM-DD.zip` once per day when PC is on (`30`-day retention, gitignored) |
| `SECURITY_AUDIT.md` | Full OWASP MASVS v2, OWASP API Top 10, `pip-audit`, `bandit`, `pytest`, Android Lint/tests, secrets/infra inventory, and Play Store permission declarations |

---

## 3. Infrastructure & Deployment Topology

### 3.1 Primary Host (`instabox.sh`)
- **SSH Access:** `ssh -4 -p 2222 ibssh_qdkul6qr2tougwwdfrtuj63sm4@ssh.instabox.sh` (IPv4 `-4` required on Windows to avoid IPv6 NAT64 aborts; use `scp -4 -P 2222` or tar archives instead of piping binary tar through PowerShell).
- **App Directory:** `/data/safemess-release-4ac3d8e896ea` (contains live `backend/chat.db` and `.venv/` — never overwrite either on deploy).
- **Systemd Services:**
  - `safemess.service`: `User=user`, `WorkingDirectory=/data/safemess-release-4ac3d8e896ea/backend`, runs `uvicorn main:app --host 127.0.0.1 --port 8000 --no-access-log --ws-max-size 16777216`, `Environment=SAFEMESS_OAUTH_BASE_URL=https://safemess.d1vy.in`, `Environment=SUPABASE_URL=https://qpmoqnamwfxqlnyjympv.supabase.co`, `EnvironmentFile=-/etc/safemess.env`.
  - `safemess-tunnel.service`: runs `cloudflared` tunnel `safemess-instabox` (ID `09e3e87b-c2ae-4bb2-830c-f670849219a7`) in Cloudflare account `a303181e9db1e69ca56252d04434d809`, routing DNS zone `d1vy.in` (`d7721d1a4c742cdfb377494d42e721ad`) `safemess.d1vy.in` -> `http://127.0.0.1:8000`.
- **Host Secret Files (Never commit or expose):**
  - `/etc/safemess.env` (`-rw------- root:root`): holds `SUPABASE_PUBLISHABLE_KEY`.
  - `/etc/safemess-fallback.pem` (`-rw-r----- root:user`): EC `P-256` private key used to sign ES256 `x-safemess-token` assertions (`kid = 'instabox-v1'`).
  - `/etc/systemd/system/safemess.service.d/hardening.conf` (`-rw------- root:root`): sets `SAFEMESS_DISABLE_DOCS=1` and `SAFEMESS_ALLOWED_ORIGINS=https://safemess.d1vy.in`.
- **Always-On Privacy Route (Cloudflare Worker):**
  - Worker `safemess-privacy` (compatibility date `2026-12-09`, logs/traces enabled) bound to `safemess.d1vy.in/privacy*` so the Play Store Privacy Policy (`divyanshlabs.support@gmail.com`) stays `200 OK` 24/7 even when `instabox.sh` auto-suspends after 30 min idle.
- **OTA Rollout Artifacts (`sideload` flavor):**
  - `/data/safemess-release-4ac3d8e896ea/backend/updates/app-release.apk` (`1.88 MB` R8-minified APK, `1,969,735` bytes)
  - `/data/safemess-release-4ac3d8e896ea/backend/updates/version.json` (`{"version_code": 35, "version_name": "2.9.0"}`)

### 3.2 Supabase Project (`qpmoqnamwfxqlnyjympv`)
- **URL:** `https://qpmoqnamwfxqlnyjympv.supabase.co`
- **Google OAuth:** Enabled in Supabase Auth with PKCE callback `https://safemess.d1vy.in/api/oauth/google/callback`.
- **Postgres Tables (`public` schema, RLS enabled, `PUBLIC`/`anon`/`authenticated` revoked, DML granted only to `service_role`):**
  - `safemess_signing_keys` (`kid`, `public_jwk`, `active`, `created_at`) — active `kid = 'instabox-v1'`
  - `safemess_directory` (`username`, `uid`, `handle`, `display_name`, `token_version`, `public_key`, `avatar`, `inbox_key`, `updated_at`)
  - `safemess_contacts` (`owner`, `peer`, `created_at`)
  - `safemess_fallback_messages` (`id`, `client_msg_id`, `sender`, `recipient`, `ciphertext`, `iv`, `is_media`, `reply_to_id`, `edited`, `created_at`)
  - `safemess_relay_rate_limits` (`bucket_key`, `window_start`, `count`)
- **Edge Function:** `safemess-relay` v3 (`verify_jwt: false`, self-verifies ES256 `x-safemess-token` against `safemess_signing_keys` & enforces `tv` `token_version` revocation + Postgres rate limits). Server actions: `sync_directory`, `drain`, `ack_drained`. User actions: `search_users`, `add_contact_by_username`, `peer_profile`, `send` (broadcasts to `inbox:<inbox_key>`), `typing`, `history`.

### 3.3 Android Signing & Build Flavors
- Signing credentials load from gitignored `android/keystore.properties` or `SAFEMESS_KEYSTORE_*` / `SAFEMESS_PLAY_KEYSTORE_*` env vars (no secrets committed in `build.gradle.kts`).
- **Flavors (`distribution`):** `play` (`ENABLE_IN_APP_OTA = false`, no `REQUEST_INSTALL_PACKAGES`, signed with fresh 4096-bit `play-upload-keystore.jks` SHA-256 `48a5b906...`) and `sideload` (`ENABLE_IN_APP_OTA = true`, includes `REQUEST_INSTALL_PACKAGES` for self-hosted OTA, signed with `safemess-release.jks`).
- Both release flavors run R8 shrinking & resource shrinking. `android/local.properties` is gitignored (`ANDROID_HOME` -> Android SDK 36).

---

## 4. Current Database Schema (`backend/chat.db`)

- `users`: `id`, `username` (UNIQUE), `password_hash` (Argon2id), `public_key`, `encrypted_private_key`, `key_salt`, `key_iv`, `avatar`, `uid` (legacy mirror), `handle` (UNIQUE case-insensitive `@username`), `display_name`, `inbox_key`, `token_version`, `show_online_status`, `created_at`
- `contacts`: `(owner, peer)` PRIMARY KEY, `created_at`
- `sessions`: `token` PRIMARY KEY (`sha256:<hex>`), `username`, `expires_at`, `token_version`, `created_at`
- `messages`: `id`, `sender`, `recipient`, `ciphertext`, `iv`, `edited`, `is_media`, `delivered_at`, `seen_at`, `reactions_json`, `pinned`, `reply_to_id`, `client_msg_id` (UNIQUE partial index), `expires_at` (`idx_messages_expires_at`), `timestamp`
- `scheduled_messages`: `id`, `sender`, `recipient`, `ciphertext`, `iv`, `is_media`, `reply_to_id`, `expires_in_seconds`, `scheduled_for`, `status`, `created_at` (`idx_scheduled_due`)
- `google_sign_in`: `ticket_hash`, `launch_hash`, `verifier`, `expires_at`, `subject`, `error`, `link_user_id`, `suggested_username`, `client_type`
- `google_accounts`: `subject` PRIMARY KEY, `user_id` UNIQUE
- `auth_failures`: `username` PRIMARY KEY, `fail_count`, `locked_until`, `last_failed_at`
- `security_audit_logs`: `id`, `event_type`, `actor`, `ip_address`, `outcome`, `details`, `created_at` (90-day retention)
- `blocked_users`: `(blocker, blocked)` PRIMARY KEY, `created_at`
- `user_reports`: `id`, `reporter`, `reported_user`, `reason`, `details`, `created_at`
- `groups`: `id`, `name`, `description`, `parent_group_id` (recursive FK `ON DELETE CASCADE`), `banner_data`, `post_permission` (`'everyone'`|`'admins_only'`), `slowmode_seconds`, `created_by`, `created_at`, `updated_at` (`idx_groups_parent`)
- `group_members`: `group_id`, `username`, `role` (`'owner'`|`'admin'`|`'member'`), `encrypted_group_key`, `key_wrap_iv`, `key_sender`, `muted_until`, `joined_at` (`idx_group_members_user`)
- `group_messages`: `id`, `group_id`, `sender`, `ciphertext`, `iv`, `is_media`, `edited`, `reply_to_id`, `reactions_json`, `pinned`, `client_msg_id`, `timestamp` (`idx_group_msgs_group_time`)
- `group_audit_logs`: `id`, `group_id`, `actor`, `action`, `target_user`, `message_id`, `details`, `created_at` (`idx_group_audit_time`)

---

## 5. Security & Compliance Status (`v2.4.0` Hardened)

All pre-hardening findings were resolved in `v2.4.0`; full scan outputs, test counts, and remaining recommendations are maintained in [SECURITY_AUDIT.md](../SECURITY_AUDIT.md).

1. **IDOR / Access Control:** `GET /api/users/{username}/public-key` requires Bearer authentication and mutual contact/participant relationship; all message endpoints enforce sender/participant authorization.
2. **Password Hashing & Credential Strength:** Argon2id (`time_cost=3, memory_cost=65536, parallelism=2`) with transparent PBKDF2 legacy rehash on login; 8+ char minimum password enforcement.
3. **Brute-Force, Rate Limiting & Session Expiration:** Sliding-window rate limiters across auth/contacts/messaging + progressive account lockouts (`5/8/12` failures -> `5m/15m/60m`); 14-day bounded sliding session TTL + `token_version` global revocation; strict `SAFEMESS_ALLOWED_ORIGINS` CORS.
4. **Input Validation, Headers & XSS:** Strict `@handle` & Base64/SPKI/avatar-MIME validation; CSP, HSTS, `X-Frame-Options: DENY`, `nosniff`, `no-referrer`; DOM XSS & active-MIME attachment risks removed in `frontend/app.js`.
5. **Android MASVS & Build Security:** Keystore passwords externalized to gitignored `android/keystore.properties`; R8 minification/obfuscation enabled (`play` `1,842,691` bytes, `sideload` `1,855,019` bytes); `allowBackup="false"` & `usesCleartextTraffic="false"`; AndroidKeyStore `SecurePrefs`; `REQUEST_INSTALL_PACKAGES` confined to `sideload` flavor.
6. **Debug Telemetry Removed:** Removed temporary transport pills/cards/sheets, `TransportInfoBottomSheet`, `POST /api/logs`, and crash-trace uploaders; retained server-side `security_audit_logs`.
7. **Play UGC Compliance, UX Polish & Concurrency/Leak Fixes:** Added peer Block & Report controls (`blocked_users`, `user_reports`, block enforcement across search/contacts/keys/messages/WS typing, Blocked users list + Unblock in Settings), live `@username` availability checks on sign-up/profile, collapsed self-hosted server URL under `Advanced`, enabled SQLite `WAL` + `busy_timeout`, added `_safe_int` WS frame guard + WS rate limits + `disconnect_all_for_user` revocation, fixed Web `logout()`/`stopSupabaseFallback()` timer leaks, and fixed Android Bitmap OOM/leak (`decodeSampledBitmap`, `.recycle()`, `RGB_565` avatars) and duplicate foreground-service WS reconnects.
8. **Always-On Privacy Policy & Support:** `https://safemess.d1vy.in/privacy` with support email `divyanshlabs.support@gmail.com`.

---

## 6. Version & Change Log

| Version | Commit | Summary |
| :--- | :--- | :--- |
| `v2.2.2` | `8ca62cd` | Base release on `main` (E2EE chats, UID contacts, OTA updater) |
| `v2.3.0` | `a861628` | `safemess.d1vy.in` via `cloudflared`, `15s` connection banner debounce, Google OAuth signup/login + auth-only linking, Supabase Realtime fallback + `safemess-relay` |
| `v2.3.1` | `81b4d25` | Multi-socket WS + `/api/messages/send` HTTP fallback, swipe/`✕` dismissible errors, temporary transport status UI, OTA release APK |
| `v2.3.2` | `79a1dc7` | `safemess://oauth/google` deep link + Chrome Custom Tab + Android 16 OAuth resume + full DB wipe |
| `v2.3.3` | `8aa7734` | Fixed `StandaloneCoroutine was cancelled` (`CompletableDeferred` wakeup + non-self-cancelling poll cleanup) |
| `v2.4.0` | `ce34ce4` | Argon2id, brute-force lockouts & rate limits, expiring + revocable sessions, IDOR fix, `@username` handles, AndroidKeyStore `SecurePrefs`, R8 + `play`/`sideload` flavors, fresh Play upload keystore, in-app & web Account Deletion (`/delete-account`), `SECURITY_AUDIT.md`, always-on `/privacy` Worker, Block/Report UGC controls, live `@username` checks, SQLite WAL + WS/Bitmap/timer leak fixes |
| `v2.4.1` | `ce34ce4`+ | Pre-Play OTA bump (`versionCode = 27`), daily WAL-safe `chat.db` zip backup, code/test/frontend/Android modularization, Lint cleanup (`31 -> 21` warnings), dead template removal, `PRODUCT.md`/`DESIGN.md` sync, GitHub Actions CI, multi-layer local caching & efficiency upgrades (`ImageBitmapCache`, `directory_cache`, IndexedDB v5 `users_cache`/`hidden_messages`, ECDH key cache, shared `OkHttpClient` pool, FastAPI GZip, SQLite covering indexes, SHA-256 sync skip), Web-Android UI theme parity, multi-select 1 vs 2+ actions + animations, in-app photo/video viewer, and clickable avatar Crop/Rotate/Adjust editor |
| `v2.5.0` | `58f20bd` | Versioned release rollout of multi-select deletion (`1` vs `2+`), media viewer, avatar editor, and Web-Android UI parity (`versionCode = 28`) |
| `v2.6.0` | `a96a566` | Privacy Controls (`App Lock + Biometric Auth` PIN + `BiometricPrompt`/WebAuthn, `Disappearing Messages` `Off`/`1m`/`1h`/`24h`/`7d` server + client expiry purge, `Online Status Privacy` `GET/PUT /api/profile/privacy`), `versionCode = 29` |
| `v2.7.0` | `7073ec7` | E2EE **Schedule Messages** (`scheduled_messages` + 5s dispatcher + `POST/GET/DELETE /api/messages/schedule*`) and **Local Timezone Display (UTC -> IST / user location)** across Android & Web (`versionCode = 30`) |
| `v2.7.1` | HEAD | Removed ML Kit / Web translation feature (shrinking APKs back to `~1.87 MB`) and fixed `404` errors when deleting delivered images (`is_media = 1` rows already purged after `delivered_ack`) (`versionCode = 31`) |
