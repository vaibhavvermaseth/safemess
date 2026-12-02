# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Friends, family, and close private circles using safeMess on their Android phones for everyday 1-on-1 conversations without relying on phone numbers or third-party cloud messaging servers.

## Product Purpose

safeMess is a private, self-hosted, zero-knowledge end-to-end encrypted (E2EE) 1-on-1 messenger. Users authenticate with a username and password, receive a memorable human-readable UID (for example, `vaibhav-4829`) for private contact discovery, and exchange encrypted text, media attachments, replies, emoji reactions, edits, pinned messages, delivery/read receipts, and typing indicators over WebSockets and HTTPS.

## Positioning

A self-hosted messenger where the server stores only ciphertext, public keys, and password-wrapped private key backups (`ECDH P-256` + `AES-GCM-256`), and contacts connect via shareable human-readable UIDs instead of phone numbers—delivered in a fast, authentic native Android messaging experience rather than a novelty crypto wrapper.

## Operating Context

- **Primary daily flow:** Opening the app straight to active conversations (`People` / Chats), scanning unread/online presence, tapping into a 1-on-1 thread (`Chat`), and sending/reacting/replying with low-latency local caching and real-time WebSocket updates.
- **Contact discovery:** Adding a friend by entering their memorable UID via a dedicated "New Chat / Add UID" flow; once connected or messaged, peers appear automatically in the chat list without needing manual re-search.
- **Account & security hygiene (secondary):** Viewing and copying one's own UID, changing profile photo, changing password (re-wrapping private keys), inspecting message encryption/delivery/seen info, managing notification & theme preferences, and checking/installing server-hosted APK updates live inside the navigation drawer, profile, or chat info surfaces rather than cluttering the main conversation list.

## Capabilities and Constraints

- **Platform stack:** Native Kotlin + Jetpack Compose + Material 3 (`compileSdk 37`, `minSdk 26`, edge-to-edge enabled).
- **Real-time & offline capabilities:** On-device encrypted/local message and key caching (`SharedPreferences` / local cache), OkHttp REST + WebSocket client, foreground notification service, media/file upload & download to Downloads, full-screen media inspection or saving, thread search, reactions, reply preview, edit, delete, pin, and message info (`Delivered`, `Seen`, `AES-256-GCM`).
- **In-app updates:** Checks `/api/app/version` and downloads/installs signed APK releases directly inside the app.
- **Navigation & hardware constraints:** Must support Android phones in both portrait and landscape, System Light & Dark modes (plus manual theme toggle), system font scaling (`sp`), edge-to-edge system bar & IME keyboard insets, and the system Back button / predictive Back gesture.
- **Technical boundary:** UI redesign must preserve all existing `SafeMessViewModel`, cryptographic (`E2eeCryptoManager`), and networking (`SafeMessApi`) behavior and wire contracts.

## Brand Commitments

- **Name:** safeMess
- **Native Android & Telegram craft bar (Canon):** Match the craft level of **Telegram, Google Messages, and Signal** on Android—embodying Material Design 3 + Dynamic Color (Material You on Android 12+ with calm sapphire fallback `#0B57D0`), native TopAppBars, Navigation Drawer, FAB, Bottom Sheets, grouped incoming/outgoing chat bubbles with corner-tucked timestamps and ✓/✓✓ delivery states, edge-to-edge system/IME insets, and predictive/system Back gestures without boxed cards or vibe-coded chrome.

## Evidence on Hand

- Existing Android app codebase under `android/app/src/main/kotlin/com/safemess/app/`.
- FastAPI backend (`backend/main.py`) and web client (`frontend/`) implementing identical UID, E2EE, reaction, reply, and receipt protocols.

## Product Principles

1. **Conversations first, cryptography silent:** Daily chat reading and writing take top priority; encryption proofs, fingerprints, and server controls sit one gesture away in Drawer, Profile, or Message Info.
2. **Native Android muscle memory:** Use true Android Material 3 navigation, drawers, top app bars, FABs, bottom sheets, system Back, edge-to-edge insets, and platform typography/spacing rather than custom card-boxed chrome.
3. **Speed and clarity under motion:** Cache-backed instant thread entry, cohesive shared-axis transitions, responsive keyboard/IME behavior, and subtle reaction/message feedback.
4. **Legibility across light, dark, and scale:** Dark and light themes are both first-class, and all type scales cleanly with system font-size preferences without truncation or overlap.

## Accessibility & Inclusion

- Minimum 48×48 dp touch targets on interactive controls with ≥ 8 dp spacing.
- System font scaling (`sp` units throughout) and responsive portrait/landscape layouts.
- Full light and dark theme contrast parity; screen-reader `contentDescription` on icon controls.
