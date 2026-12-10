# safeMess Security Audit, Penetration Test & Play Compliance Report (`v2.9.0`)

**Audit Date:** December 10, 2026
**Target Release:** `v2.9.0` (`versionCode = 35`, branch `divyansh`; builds on hardened `v2.4.0` baseline)
**Support & Privacy Contact:** `divyanshlabs.support@gmail.com`
**Public Privacy Policy URL:** `https://safemess.d1vy.in/privacy` (always-on Cloudflare Worker `safemess-privacy` + backend origin route `/privacy`)

---

## 1. Executive Summary

safeMess `v2.4.0` completed a full security hardening overhaul across the FastAPI backend, SQLite & Supabase fallback layers, web client, and native Android application, replacing legacy `slug-4digits` UIDs with normalized Instagram/Telegram/Discord-style `@username` handles (`^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$`, 3–30 chars) and removing all temporary transport/debug UI telemetry (`Instabox`/`Supabase` pills, transport diagnostics modal, and `POST /api/logs`).

All automated security & efficiency unit/integration tests (`pytest` 17/17 passed), Android security unit tests (`SecurityChecksTest` 5/5 passed), dependency scans (`pip-audit` 0 CVEs), static analysis (`bandit` 0 High / 0 Medium across `6,020` LoC), R8 release builds (`play` `1,957,411` bytes signed with a fresh 4096-bit Play upload key and `sideload` `1,969,735` bytes), Android Lint (`0` errors, `21` warnings, `4` hints), APK bytecode secret scans, and live HTTPS checks against `https://safemess.d1vy.in` passed after the final edits.

In addition, `v2.4.0` includes Play UGC **Block & Report** controls (`blocked_users`, `user_reports`), live `@username` availability validation, collapsed self-hosted server URL settings under `"Advanced"` on the Auth screen, SQLite `WAL` concurrency + `busy_timeout`, WebSocket frame/rate-limit/revocation hardening (`_safe_int`, `disconnect_all_for_user`), and Web/Android timer & Bitmap memory-leak fixes.

---

## 2. OWASP MASVS v2 Assessment (Android)

| Category | Control Implemented in `v2.4.0` | Verification Status |
| :--- | :--- | :--- |
| **MASVS-STORAGE** | `SecurePrefs.kt` encrypts ECDH `P-256` keys (`safemess_e2ee_keys`), `auth_token`, and `fallback_config` (`safemess_prefs`) using `AndroidKeyStore` `AES/GCM/NoPadding` (256-bit key, randomized 12-byte IV), migrating legacy plaintext values automatically. `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude `sharedpref`, `database`, and `file`. Download filenames are sanitized (`[^A-Za-z0-9._-]`). | Verified in code review, R8 release compilation & unit tests |
| **MASVS-CRYPTO** | Client-side ECDH `P-256` (`secp256r1`) + `AES-256-GCM` E2EE messages & media; PBKDF2-HMAC-SHA256 key wrapping (`100,000` iter + 12-byte IV). No custom crypto primitives. | Verified (`E2eeCryptoManager.kt`, `SecurePrefs.kt`) |
| **MASVS-AUTH** | 8+ character password enforcement on sign-up, registration, Google key backup, and password change; `@username` handle normalization & validation (`SecurityChecksTest`). `logoutAllSessions` calls `/api/auth/logout-all`. | Verified (`SecurityChecksTest` 2/2 passed) |
| **MASVS-NETWORK** | `android:usesCleartextTraffic="false"`, `network_security_config.xml` restricts trust anchors to system CAs in release builds (debug loopback exception isolated to `src/debug/res/xml/`). `SafeMessViewModel` rejects `http://` server URLs in release builds. | Verified in merged manifest & APK build |
| **MASVS-PLATFORM** | Removed `REQUEST_INSTALL_PACKAGES` from `play` flavor (`src/sideload/AndroidManifest.xml` only via `BuildConfig.ENABLE_IN_APP_OTA`). `safemess://oauth/google` intent filter restricted by scheme/host/pathPrefix. | Verified via `aapt2 dump permissions` on both APKs |
| **MASVS-CODE / RESILIENCE** | Externalized signing credentials to gitignored `android/keystore.properties` + env vars; separated Play upload signing (`play-upload-keystore.jks`, 4096-bit RSA, `CN=DivyanshLabs`) from sideload signing (`safemess-release.jks`); enabled R8 shrinking & obfuscation (`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro` stripping `Log.d/v/i`). | Verified via `apksigner verify --print-certs` & APK bytecode scan (`0` leaked secrets) |

---

## 3. OWASP API Security Top 10 & Backend Hardening

| Risk | Control & Fix Applied | Test / Probe Result |
| :--- | :--- | :--- |
| **API1: Broken Object Level Authorization (IDOR)** | `GET /api/users/{username}/public-key` now requires Bearer auth AND mutual contact/message-pair relationship (401 unauth, 403 non-contact). Participant/sender checks verified across `/api/messages/{u1}/{u2}`, `/info`, `/react`, `/pin`, `PUT` edit, `DELETE`, and `/ack-delivered`. | `test_idor_protection_across_public_keys_messages_and_actions` PASSED; live `GET /api/users/testuser/public-key` -> `401` |
| **API2: Broken Authentication** | Argon2id password hashing (`time_cost=3, memory_cost=65536, parallelism=2`) with transparent PBKDF2 legacy rehash on login; 14-day bounded sliding session TTL (`expires_at`); SHA-256 hashed session tokens in SQLite; `token_version` global revocation (`POST /api/auth/logout-all`, password change); 7-day ES256 fallback TTL verified in `safemess-relay` v3. | `test_argon2id_hashing_and_legacy_pbkdf2_rehash`, `test_password_strength_and_pbkdf2_upgrade_on_login`, `test_session_expiration_and_token_version_revocation` PASSED |
| **API3: Property / Schema Validation** | Strict Pydantic validators for `@handle` rules + reserved handles, SPKI Base64 bounds (`64–256` bytes), wrapped-key Base64/IV lengths, avatar MIME allowlist (`jpeg`/`png`/`webp` <= 200 KB), and HTTP body cap (`MAX_HTTP_BODY_BYTES = 10 MB`). | `test_handle_validation_instagram_style` PASSED; live `GET /api/users/check-username?username=%40test.user` -> `200 {"valid":true,"available":true,"handle":"test.user"}` |
| **API4: Unrestricted Resource Consumption** | Sliding-window in-memory rate limiters across login IP, register, search, handle checks, contacts, messaging, and OAuth flows; progressive account lockouts (`5/8/12` failures -> `5m/15m/60m` `429 Retry-After`); Postgres `safemess_relay_rate_limits` enforced in Supabase Edge Function `safemess-relay`. | `test_brute_force_lockout_and_audit_log_recording` PASSED |
| **API5 / API8: Security Misconfiguration** | Added CSP, `Strict-Transport-Security`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, and `Permissions-Policy`; strict `SAFEMESS_ALLOWED_ORIGINS=https://safemess.d1vy.in` CORS; `SAFEMESS_DISABLE_DOCS=1` disables `/docs` & OpenAPI in production; Web JS `.innerHTML` templates replaced with `.textContent` + attachment MIME allowlisting. | `test_security_headers_cors_and_removed_debug_endpoint` PASSED; live `/docs` -> `404` and strict headers present |
| **API9: Improper Assets / Debug Surfaces** | Removed `POST /api/logs` debug ingestion endpoint, raw transport diagnostics UI, and client crash-trace uploader; added structured `security_audit_logs` (90-day retention) visible only on loopback `127.0.0.1:8001` `dev-admin`. | Live `POST /api/logs` -> `405` |

---

## 4. Automated Scans, Tests & Live Verification Results

| Check | Command / Target | Outcome |
| :--- | :--- | :--- |
| **Dependency Vulnerability Scan** | `python -m pip_audit -r backend\requirements.txt` | **PASS** — `No known vulnerabilities found` (`exit 0`) |
| **Python Static Analysis (SAST)** | `python -m bandit -r backend dev-admin -ll` | **PASS** — `0` High, `0` Medium issues (`exit 0`, 6,020 LoC scanned; remediated prior `B310` `urlopen` via `http.client.HTTPSConnection` scheme check and `B608` dynamic SQL strings) |
| **Backend API Security & Penetration Suite** | `python -m pytest backend\tests -v` | **PASS** — `17 passed in 14.20s` (`exit 0`, covers Argon2id, handles, TTL/revocation, IDOR, brute-force, headers/CORS, `/delete-account`, block/report enforcement, WS malformed frame guard, WS media ack, WS `logout-all` kick, online status privacy, disappearing messages expiry/purge, scheduled message queueing/delivery, nested tree groups/invites/roles/permissions/audit logs, and student workspace/marketplace IDOR) |
| **Web Client Syntax & Cleanup Check** | `node --input-type=module --check` (`utils.js`, `storage.js`, `crypto.js`, `app.js`) & `node --check frontend\delete-account.js` | **PASS** — `exit 0`, zero telemetry leftovers |
| **Android Unit Tests** | `.\gradlew.bat testPlayDebugUnitTest --no-daemon` | **PASS** — `5 tests completed, 0 failed` (`SecurityChecksTest` 5/5 including `AppLockHelper` PIN verification and IST local timezone conversion) |
| **Android Lint & Release Builds** | `.\gradlew.bat assemblePlayRelease assembleSideloadRelease lintPlayRelease --no-daemon` | **PASS** — `BUILD SUCCESSFUL`; `lintPlayRelease`: `0` errors, `21` warnings, `4` hints; `lintVitalSideloadRelease`: `0` errors; `app-play-release.apk` (`1,957,411` bytes), `app-sideload-release.apk` (`1,969,735` bytes) |
| **APK Bytecode & Permission Check** | `aapt2 dump permissions` + `apksigner verify` + `zipfile` binary scan | **PASS** — `play` signed by fresh 4096-bit Play upload key (`48a5b9...`) & omits `REQUEST_INSTALL_PACKAGES`; `sideload` preserves OTA key (`171032...`); `0` occurrences of `safemess123`, `service_role`, or `eyJhbGci` |
| **Live Production Endpoints** | `https://safemess.d1vy.in` (`/api/health`, `/privacy`, `/delete-account`, `/api/app/version`, `/api/users/check-username`, `/api/contacts/blocked`, `/crypto.js`, `/storage.js`, `/utils.js`) | **PASS** — All HTTP status codes and CSP/HSTS/XFO/XCTO headers verified after restart; test DB cleared (`users=0`, Supabase synced) |

---

## 5. Secrets, Database, Key Material & Infrastructure Audit

- **Host Secrets & File Permissions (`instabox.sh`):**
  - `/etc/safemess.env` (`-rw------- root:root`): stores `SUPABASE_PUBLISHABLE_KEY` (loaded via systemd `EnvironmentFile`).
  - `/etc/safemess-fallback.pem` (`-rw-r----- root:user`): EC `P-256` signing key (`kid = 'instabox-v1'`) for ES256 relay assertions.
  - `/etc/systemd/system/safemess.service` (`-rw------- root:root`) + `/etc/systemd/system/safemess.service.d/hardening.conf` (`-rw------- root:root`): enforces `User=user`, `NoNewPrivileges=true`, `PrivateTmp=true`, `UMask=0077`, `SAFEMESS_DISABLE_DOCS=1`, `SAFEMESS_ALLOWED_ORIGINS=https://safemess.d1vy.in`, bound exclusively to `127.0.0.1:8000`.
  - `/data/safemess-release-4ac3d8e896ea/backend/chat.db` (`0600`) encrypted passwords via Argon2id, bearer sessions via `sha256:` digests; no SQLite database password required for local filesystem DB.
  - Cloudflared (`safemess-tunnel.service`) loads connector token via systemd `LoadCredential` (`/run/credentials/.../connector-token`).
  - `dev-admin/main.py` is started exclusively on `127.0.0.1:8001` via `dev-safemess.sh` (not exposed through tunnel).
  - **SMTP / Email Credentials:** None configured or stored anywhere in codebase or server environment.
- **Git History Finding & Recommendation:**
  - `git log --all -S "safemess123"` identified the historical dev keystore password in initial commit `2234dea` (`android/app/build.gradle.kts`). No Supabase `eyJhbGci` service keys or PEM private keys exist in git history (`0` matches).
  - **Remediated in `v2.4.0`:** Signing config moved to gitignored `android/keystore.properties` / `SAFEMESS_KEYSTORE_*` env vars, AND a brand-new 4096-bit RSA Play Upload Keystore (`android/app/play-upload-keystore.jks`, SHA-256 `48a5b9061f572e461a27718f31ded4aba0fbcac98b4f3f8115803d1107431d60`) was generated exclusively for `play` builds (with `safemess-release.jks` kept only for `sideload` OTA backwards compatibility).
- **Scheduled PC Database Backups (Gitignored Secret Separation):** `scripts/backup-instabox-db.ps1` reads the `instabox.sh` SSH token solely from gitignored `backups/.backup-config.json` (while `backups/` is excluded in `.gitignore`), uses SQLite's online WAL-safe `backup()` API + `PRAGMA integrity_check`, verifies the zip archive locally, and cleans temporary snapshots in `/tmp`.
- **Play Account Deletion Compliance:**
  - In-app password-confirmed account deletion (`POST /api/profile/delete-account` via Settings / `AccountSecuritySheet`) + public web self-service portal (`https://safemess.d1vy.in/delete-account`) immediately delete `users`, `sessions`, `contacts`, `messages`, `google_accounts`, `auth_failures`, local E2EE keys, and trigger `sync_directory_to_supabase_sync`.
- **Supabase (`qpmoqnamwfxqlnyjympv`) Posture:**
  - Tables (`safemess_signing_keys`, `safemess_directory`, `safemess_contacts`, `safemess_fallback_messages`, `safemess_relay_rate_limits`) have RLS enabled, `PUBLIC`/`anon`/`authenticated` revoked, and DML granted solely to `service_role`.
  - Edge Function `safemess-relay` v3 enforces ES256 `x-safemess-token` verification + `tv` (`token_version`) revocation + Postgres rate limits + contact/participant isolation.
  - *(Note: Automated `supabase:get_advisors` could not be invoked in the final resumed environment because MCP tools were not attached after session compaction.)*

---

## 6. Google Play Permission Declarations & Justifications

| Permission | Declared In | Play Console Justification |
| :--- | :--- | :--- |
| `android.permission.INTERNET` | `play` & `sideload` | Core E2EE messaging transport over HTTPS/WSS (`https://safemess.d1vy.in`) and fallback encrypted relay. |
| `android.permission.ACCESS_NETWORK_STATE` | `play` & `sideload` | Detect network transitions (`NetworkCallback`) to seamlessly reconnect WebSockets or switch between primary and backup relay without polling battery drain. |
| `android.permission.POST_NOTIFICATIONS` | `play` & `sideload` | User-opt-in notifications alerting the recipient when a new encrypted message arrives (runtime permission requested on Android 13+). |
| `android.permission.FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_DATA_SYNC` | `play` & `sideload` | Keep encrypted message WebSocket alerts reliable when the user enables background notifications in Settings (`foregroundServiceType="dataSync"`). |
| `android.permission.USE_BIOMETRIC` | `play` & `sideload` | Optional local biometric unlock (`BiometricPrompt`) for App Lock; biometric checks stay strictly on-device and never leave the phone. |
| `android.permission.REQUEST_INSTALL_PACKAGES` | **`sideload` ONLY** | Excluded entirely from `play` builds (`ENABLE_IN_APP_OTA = false`); used strictly in self-hosted GitHub/direct APK builds to install signed OTA updates. |

---

## 7. Play Console Reviewer & User Safety Controls Checklist

- **UGC Block & Report Enforcement:** Users can block or report peers inside chat security details (`PeerSecuritySheet` on Android / right info drawer on Web) and manage/unblock blocked accounts from Settings (`AccountSecuritySheet` / Web Settings).
- **Play Console App Access (Demo Credentials):** Before submitting to Google Play review, register two non-expired demo accounts on `https://safemess.d1vy.in` (e.g., `@reviewer1` & `@reviewer2`) and supply the login credentials under **Play Console -> App content -> App access** so automated and human Play reviewers can sign in immediately and test messaging without hitting Google OAuth interactive verification.
