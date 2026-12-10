# Building **safeMess** — The Complete Engineering Book

> *A beginner-friendly, start-to-finish guide to every technology, cryptographic lock, backend engine, mobile/web UI, and server automation trick inside **safeMess**.*

---

## Who This Book Is For

Whether you are revisiting **safeMess** months from now, teaching a friend how end-to-end encrypted chat works, or preparing to extend it into a bigger project, these notes explain **what** each piece does, **why** it was chosen, and **exactly how** the Python backend on `instabox.sh`, Web frontend, Kotlin Android app, and backup/admin tooling work together.

---

## Chapters

| Chapter | Title | What You Will Learn |
| :--- | :--- | :--- |
| **[Chapter 1](./01-The-Big-Picture.md)** | **The Big Picture & Architecture** | How the four parts of safeMess (Web, Android, FastAPI Backend, Dev Admin) fit together, what "Zero-Knowledge" means, and what happens the moment you tap Send. |
| **[Chapter 2](./02-Cryptography-and-Security.md)** | **How Messages Are Secured (E2EE Deep Dive)** | ECDH `P-256` key exchange, `AES-256-GCM` encryption, fresh 12-byte IVs, key fingerprints, Argon2id password hashing, brute-force lockouts, expiring/revocable sessions, encrypted private-key cloud backup, and Android Keystore `SecurePrefs`. |
| **[Chapter 3](./03-The-Backend-Engine.md)** | **The FastAPI & SQLite Backend** | Database schema (`users`, `sessions`, `messages`, `blocked_users`, `user_reports`, `auth_failures`, `security_audit_logs`), SQLite WAL mode + covering indexes, `@username` handles, IDOR/block/rate-limit enforcement, `GZipMiddleware`, CSP/HSTS/CORS headers, self-service account deletion, store-and-forward media deletion (`is_media`), 5 GB / 10 GB caps, and OTA update APIs. |
| **[Chapter 4](./04-The-Web-App.md)** | **The Web App (Pure HTML, CSS & JS)** | Unified Material You Sapphire & Obsidian Slate ES-module UI (`app.js`, `crypto.js`, `storage.js`, `utils.js`), browser `Web Crypto API`, `sharedKeyCache`, `IndexedDB` v5 (`keypairs`, `media_cache`, `users_cache`, `hidden_messages`), multi-select (1 vs 2+ actions), photo/video viewer lightbox, Canvas avatar crop/rotate/adjust editor, client-side photo compression, `@username` live checks, Block/Report controls, XSS/MIME hardening, and web account deletion. |
| **[Chapter 5](./05-The-Android-App.md)** | **The Native Android App (Kotlin & Compose)** | Jetpack Compose MVVM architecture, Material You UI, `SecurePrefs` (AndroidKeyStore AES-GCM), `E2eeCryptoManager`, `LocalCacheStore` (`chat_cache`, `media_cache`, `directory_cache`, `hidden_messages`), 12 MiB `ImageBitmapCache`, `peerCryptoCache`, `MediaViewerDialog`, `AvatarEditorDialog`, multi-select animations, shared `OkHttpClient` pool, foreground notification service, Bitmap/WS leak fixes, Block/Report UI, R8 obfuscation, and `play` vs `sideload` product flavors. |
| **[Chapter 6](./06-Networking-DevAdmin-and-Deployment.md)** | **Tunneling, Dev Admin, Backups & Fallback** | Permanent HTTPS via Cloudflare Named Tunnel (`https://safemess.d1vy.in`), Supabase Realtime zero-knowledge fallback + `safemess-relay` v3, always-on `/privacy` Cloudflare Worker, `dev-admin` (`127.0.0.1:8001`), `systemd` hardening, and automated daily WAL-safe `.zip` PC backups. |
| **[Appendix](./07-Appendix-Glossary-and-Methods-Reference.md)** | **Glossary, API & Methods Reference** | Complete cheat-sheet of all REST endpoints, WebSocket frames, core functions/classes, and every real-world bug solved along the way. |
| **[Chapter 8](./08-Privacy-Controls-Translation-and-Scheduling.md)** | **Privacy Controls, On-Device Translation, Scheduling & Timezones** | Deep dive into App Lock + Biometrics, Disappearing Messages, Online Status Privacy, ML Kit / Web on-device translation, E2EE Schedule Messages, UTC-to-local (IST) timezone formatting, and the Media Viewer / Avatar Editor / Multi-Select UX (`v2.5.0`–`v2.7.0`). |
| **[CONTEXT.md](./CONTEXT.md)** | **Project Context & Engineering Ledger** | Living handoff document tracking architecture, schemas, Supabase tables, Play flavors, signing keys, and release history (`v2.7.0`). |
| **[FEATURE_TRACKER.md](./FEATURE_TRACKER.md)** | **Feature Roadmap & Progress Tracker** | Live backlog (`To Add` — motto *"Your Conversations belong to you."*) + categorized changelog (`Added`, `Fixed`, `Changed`, `Removed`). |
| **[SECURITY_AUDIT.md](../SECURITY_AUDIT.md)** | **Security Audit & Play Compliance Report** | OWASP MASVS v2, OWASP API Top 10, `pip-audit`, `bandit`, `pytest`, Android Lint/signing verification, and Play Store permission justifications. |

---

## Repository Map at a Glance

```text
safeMess/
├── SECURITY_AUDIT.md        # OWASP MASVS/API audit, scans, & Play permission matrix
├── backend/
│   ├── main.py              # FastAPI app entrypoint, GZip + CSP/HSTS/CORS middleware & router mounting
│   ├── config.py, db.py     # Runtime flags, SQLite WAL schema/covering indexes/caps & auth/block DB helpers
│   ├── schemas.py, ws_manager.py # Pydantic request models & WebSocket ConnectionManager
│   ├── routers/             # auth.py, contacts.py, messages.py, public.py
│   ├── security.py          # Argon2id, @handle rules, rate limits, lockouts, audit logs
│   ├── google_auth.py       # Google OAuth PKCE flow & Android safemess:// deep-link support
│   ├── fallback_sync.py     # ES256 relay tokens, SHA-256 digest-skipped directory sync & drain loop
│   ├── tests/               # Pytest OWASP API, IDOR, Argon2id, block/report, index, sync, privacy & schedule suite (15 tests)
│   └── requirements.txt     # fastapi, uvicorn[standard], websockets, cryptography, argon2-cffi
├── frontend/
│   ├── index.html           # Web app structure (Auth, Drawer, Chats, Chat, Settings)
│   ├── style.css            # Unified Material You Sapphire & Obsidian Slate styles
│   ├── app.js, crypto.js, storage.js, utils.js # ES-module WebCrypto, IndexedDB v5, multi-select, viewer & avatar editor
│   ├── privacy.html         # Public Privacy Policy (divyanshlabs.support@gmail.com)
│   └── delete-account.*     # Self-service Web Account Deletion portal (CSP compliant)
├── android/
│   └── app/
│       ├── build.gradle.kts # R8 minification, externalized keystores, play/sideload flavors
│       ├── proguard-rules.pro
│       ├── src/sideload/    # OTA-enabled manifest (REQUEST_INSTALL_PACKAGES restricted here)
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── res/xml/     # network_security_config, backup_rules, data_extraction_rules, file_paths
│           └── kotlin/com/safemess/app/
│               ├── MainActivity.kt                      # Edge-to-edge & OAuth deep-link entry
│               ├── crypto/SecurePrefs.kt                # AndroidKeyStore AES-256-GCM prefs wrapper
│               ├── crypto/AppLockHelper.kt          # Salted SHA-256 PIN + BiometricPrompt unlock helper
│               ├── crypto/OnDeviceTranslator.kt     # Zero-knowledge ML Kit offline translation helper
│               ├── crypto/E2eeCryptoManager.kt          # ECDH P-256, AES-GCM, PBKDF2 key wrapping
│               ├── network/SafeMessApi.kt               # OkHttp REST/shared ConnectionPool + WebSocket + Supabase relay
│               ├── service/SafeMessNotificationService.kt # Persistent foreground service for notifications
│               └── ui/                                  # Compose screens, ViewModel, LocalCacheStore, ImageBitmapCache, MediaViewerDialog, AvatarEditorDialog & theme
├── dev-admin/
│   ├── main.py              # Local-only admin server (127.0.0.1:8001)
│   └── index.html           # Storage bars, per-user consumption, DB vacuum, security audit logs
├── docs/                    # Engineering book & CONTEXT.md ledger
├── scripts/
│   ├── backup-instabox-db.ps1   # Daily WAL-safe SQLite hot backup -> zip -> PC downloader
│   └── install-backup-task.ps1  # Windows Scheduled Task installer (AtLogOn + hourly)
├── start.sh                 # `safemess` / `safemess --tunnel` launcher
└── dev-safemess.sh          # Local admin dashboard launcher
```
