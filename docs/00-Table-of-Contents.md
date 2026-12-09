# Building **safeMess** — The Complete Engineering Book

> *A beginner-friendly, start-to-finish guide to every technology, cryptographic lock, backend engine, mobile/web UI, and server automation trick inside **safeMess**.*

---

## Who This Book Is For

Whether you are revisiting **safeMess** months from now, teaching a friend how end-to-end encrypted chat works, or preparing to extend it into a bigger project, these notes explain **what** each piece does, **why** it was chosen, and **exactly how** the Python backend, Web frontend, Kotlin Android app, and Fedora Linux server work together.

---

## Chapters

| Chapter | Title | What You Will Learn |
| :--- | :--- | :--- |
| **[Chapter 1](./01-The-Big-Picture.md)** | **The Big Picture & Architecture** | How the four parts of safeMess (Web, Android, FastAPI Backend, Dev Admin) fit together, what "Zero-Knowledge" means, and what happens the moment you tap Send. |
| **[Chapter 2](./02-Cryptography-and-Security.md)** | **How Messages Are Secured (E2EE Deep Dive)** | ECDH `P-256` key exchange (paint-mixing analogy), `AES-256-GCM` encryption, fresh 12-byte IVs, key fingerprints, PBKDF2 password hashing, encrypted private-key cloud backup, and cross-platform compatibility. |
| **[Chapter 3](./03-The-Backend-Engine.md)** | **The FastAPI & SQLite Backend** | Database schema (`users`, `sessions`, `messages`, `client_logs`), authentication, real-time WebSockets, store-and-forward media deletion (`is_media`), 5 GB / 10 GB storage caps, and OTA update APIs. |
| **[Chapter 4](./04-The-Web-App.md)** | **The Web App (Pure HTML, CSS & JS)** | Framework-free Claymorphism UI, browser `Web Crypto API`, `IndexedDB` v2 (`keypairs` + `media_cache`), client-side photo compression, and live diagnostic logging. |
| **[Chapter 5](./05-The-Android-App.md)** | **The Native Android App (Kotlin & Compose)** | Jetpack Compose MVVM architecture, Material You + Telegram-style UI (`ChatsScreen`, `ChatScreen`, `DrawerAndDialogs`), `E2eeCryptoManager`, `OkHttp` WebSockets, foreground notification service, edge-to-edge/IME insets, local `chat_cache` + `media_cache`, and self-updating OTA APKs. |
| **[Chapter 6](./06-Networking-DevAdmin-and-Deployment.md)** | **Tunneling, Dev Admin & Supabase Fallback** | Permanent HTTPS via Cloudflare Named Tunnel (`https://safemess.d1vy.in`), Supabase Realtime zero-knowledge fallback when `instabox.sh` suspends, `dev-admin` (`127.0.0.1:8001`), and `systemd` service setup. |
| **[Appendix](./07-Appendix-Glossary-and-Methods-Reference.md)** | **Glossary, API & Methods Reference** | Complete cheat-sheet of all REST endpoints, WebSocket frames, core functions/classes, and every real-world bug solved along the way. |

---

## Repository Map at a Glance

```text
safeMess/
├── backend/
│   ├── main.py              # FastAPI REST + WebSocket server, auth, SQLite, storage caps, OTA APIs
│   ├── requirements.txt     # fastapi, uvicorn[standard], websockets
│   └── chat.db              # SQLite database (users, sessions, encrypted messages, client logs)
├── frontend/
│   ├── index.html           # Web app structure (Auth, Drawer, People List, Chat, Diagnostics)
│   ├── style.css            # Claymorphism styles & Dark/Light theme tokens
│   └── app.js               # Web Crypto ECDH+AES-GCM, IndexedDB cache, WebSocket chat client
├── android/
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       ├── res/xml/file_paths.xml
│       └── kotlin/com/safemess/app/
│           ├── MainActivity.kt                      # Edge-to-edge entry point
│           ├── crypto/E2eeCryptoManager.kt          # ECDH P-256, AES-GCM, PBKDF2 key wrapping
│           ├── network/SafeMessApi.kt               # OkHttp REST + WebSocket + OTA APK downloader
│           ├── service/SafeMessNotificationService.kt # Persistent foreground service for notifications
│           └── ui/
│               ├── theme/                           # Material You Dynamic Color, MessengerColors & Type
│               ├── components/MessengerComponents.kt # AvatarCircle, DeliveryTickIcon, security/image sheets
│               ├── screens/                         # AuthScreen, ChatsScreen, ChatScreen, DrawerAndDialogs
│               ├── SafeMessViewModel.kt             # App state, chat/media cache, previews, delivery acks, OTA
│               ├── SafeMessApp.kt                   # Root Compose coordinator, Scaffold, Drawer, SnackbarHost
│               └── SafeMessIcons.kt                 # Crisp Material vector icons
├── dev-admin/
│   ├── main.py              # Local-only admin server (127.0.0.1:8001)
│   └── index.html           # Storage bars, per-user consumption, DB vacuum, error log viewer
├── docs/                    # You are reading this book!
├── start.sh                 # `safemess` / `safemess --tunnel` launcher
└── dev-safemess.sh          # Local admin dashboard launcher
```
