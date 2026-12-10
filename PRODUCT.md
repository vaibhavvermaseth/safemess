# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Friends, family, and close private circles using safeMess on their Android phones for everyday 1-on-1 conversations without relying on phone numbers or third-party cloud messaging servers.

## Product Purpose

safeMess is a private, self-hosted, zero-knowledge end-to-end encrypted (E2EE) 1-on-1 messenger (*"Your Conversations belong to you."*). Users authenticate with a normalized `@username` handle and password (or Google OAuth PKCE), connect privately via `@username` discovery, and exchange encrypted text, media attachments, replies, emoji reactions, edits, pinned messages, delivery/read receipts, and typing indicators over WebSockets, HTTPS, and zero-knowledge Supabase Realtime fallback.

## Positioning

A self-hosted messenger where the server stores only ciphertext, public keys, and password-wrapped private key backups (`ECDH P-256` + `AES-GCM-256`), and contacts connect via shareable `@username` handles instead of phone numbers—delivered in a fast, authentic native Android messaging experience rather than a novelty crypto wrapper.

## Operating Context

- **Primary daily flow:** Opening the app straight to active conversations (`People` / Chats), scanning unread/online presence, tapping into a 1-on-1 thread (`Chat`), and sending/reacting/replying with low-latency local caching and real-time WebSocket updates.
- **Contact discovery & moderation:** Adding a friend by entering their `@username` handle via a dedicated "New Chat / Add by @username" flow (with live availability validation on sign-up/profile edits) plus built-in **Block & Report** controls inside `PeerSecuritySheet` and `AccountSecuritySheet`; once connected or messaged, peers appear automatically in the chat list without needing manual re-search.
- **Account & security hygiene (secondary):** Viewing and copying one's own `@username` handle, editing display name/handle, changing profile photo, configuring **App Lock (PIN + Biometric/Passkey)** and **Online Status Privacy**, changing password (re-wrapping private keys), linking/unlinking Google sign-in, inspecting message encryption/delivery/seen/expiry info, managing blocked users, notifications, and theme preferences, signing out of all devices, permanently deleting account/keys, and checking/installing server-hosted APK updates (`sideload` flavor only) live inside the navigation drawer, profile, or chat info surfaces rather than cluttering the main conversation list.
- **Capabilities and Constraints:**
- **Real-time & offline capabilities:** On-device encrypted storage (`SecurePrefs` via AndroidKeyStore AES-256-GCM), App Lock (`AppLockHelper` salted SHA-256 PIN + `BiometricPrompt`), **Nested Tree Groups** (`parent_group_id` recursive hierarchy with `1200×400` group banners, `owner`/`admin`/`member` roles, `everyone`/`admins_only` posting, slowmode, mute/kick, moderator message deletion & owner/admin monitoring audit logs), per-thread **Disappearing Messages** (`Off`/`1m`/`1h`/`24h`/`7d` with expiry purge), **Online Status Privacy** toggle, E2EE **Schedule Messages** (`ScheduleMessageDialog` + server 5s dispatcher), automatic **Local Timezone Display (UTC -> IST / device location)**, persistent local chat/media/directory/hidden-message caches (`LocalCacheStore`), bounded 12 MiB `ImageBitmapCache`, cached ECDH session derivation (`peerCryptoCache`), shared `OkHttpClient` connection pool + WebSocket client + zero-knowledge Supabase Realtime fallback, foreground notification service, photo/video/file upload & download to Downloads, in-app `MediaViewerDialog` photo & video gallery viewer, clickable profile picture `AvatarEditorDialog` (crop/rotate/adjust on signup or update), multi-select deletion (1-item Edit/Info -> 2+ Delete & Select All) with selection/send animations, thread search, reactions, reply preview, edit, delete, pin, block/report moderation, and message info (`Delivered`, `Seen`, `AES-256-GCM`).
- **In-app updates:** Isolated to the `sideload` flavor (`ENABLE_IN_APP_OTA = true`), checking `/api/app/version` and downloading/installing signed APK releases cleanly while omitting `REQUEST_INSTALL_PACKAGES` from `play` builds.
- **Navigation & hardware constraints:** Must support Android phones in both portrait and landscape, System Light & Dark modes (plus manual theme toggle), system font scaling (`sp`), edge-to-edge system bar & IME keyboard insets, and the system Back button / predictive Back gesture.
- **Technical boundary:** UI redesign must preserve all existing `SafeMessViewModel`, cryptographic (`E2eeCryptoManager`), and networking (`SafeMessApi`) behavior and wire contracts.

## Brand Commitments

- **Name:** safeMess
- **Native Android & Telegram craft bar (Canon):** Match the craft level of **Telegram, Google Messages, and Signal** on Android—embodying Material Design 3 + Dynamic Color (Material You on Android 12+ with calm sapphire fallback `#0B57D0`), native TopAppBars, Navigation Drawer, FAB, Bottom Sheets, grouped incoming/outgoing chat bubbles with corner-tucked timestamps and ✓/✓✓ delivery states, edge-to-edge system/IME insets, and predictive/system Back gestures without boxed cards or vibe-coded chrome.

## Evidence on Hand

- Existing Android app codebase under `android/app/src/main/kotlin/com/safemess/app/`.
- FastAPI backend (`backend/main.py` + `backend/routers/`) and web client (`frontend/`) implementing identical `@username`, E2EE, reaction, reply, and receipt protocols.

## Product Principles

1. **Conversations first, cryptography silent:** Daily chat reading and writing take top priority; encryption proofs, fingerprints, and server controls sit one gesture away in Drawer, Profile, or Message Info.
2. **Native Android muscle memory:** Use true Android Material 3 navigation, drawers, top app bars, FABs, bottom sheets, system Back, edge-to-edge insets, and platform typography/spacing rather than custom card-boxed chrome.
3. **Speed and clarity under motion:** Cache-backed instant thread entry, cohesive shared-axis transitions, responsive keyboard/IME behavior, and subtle reaction/message feedback.
4. **Legibility across light, dark, and scale:** Dark and light themes are both first-class, and all type scales cleanly with system font-size preferences without truncation or overlap.

## Accessibility & Inclusion

- Minimum 48×48 dp touch targets on interactive controls with ≥ 8 dp spacing.
- System font scaling (`sp` units throughout) and responsive portrait/landscape layouts.
- Full light and dark theme contrast parity; screen-reader `contentDescription` on icon controls.
