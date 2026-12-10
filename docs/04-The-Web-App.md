# Chapter 4: The Web App (Pure HTML, CSS & JS)

The Web Client ([frontend/index.html](../frontend/index.html), [frontend/style.css](../frontend/style.css), modular ES modules [app.js](../frontend/app.js), [crypto.js](../frontend/crypto.js), [storage.js](../frontend/storage.js), [utils.js](../frontend/utils.js), plus [privacy.html](../frontend/privacy.html), [delete-account.html](../frontend/delete-account.html), and [delete-account.js](../frontend/delete-account.js)) deliberately uses **zero build steps and zero frameworks** (no React/Webpack/node_modules). FastAPI serves these files directly from disk with GZip compression under a strict `script-src 'self'` Content Security Policy.

---

## 4.1 Unified Material You Theme & WhatsApp Web-Style Layout (`index.html` + `style.css`)

The Web UI mirrors the native Android palette and ergonomics documented in [DESIGN.md](../DESIGN.md):
- **Unified Tokens:** Light mode Sapphire (`#0b57d0` accent, `#d3e3fd` outgoing bubble, `#ebf0f6` chat canvas, `#ffffff` sidebar/incoming bubble) and Dark mode Obsidian Slate (`#090f17` canvas, `#0e1621` sidebar, `#1f4e82` outgoing bubble, `#17212b` incoming bubble), detected via `window.matchMedia("(prefers-color-scheme: dark)")` and persisted in `localStorage("safemess_theme")`.
- **Bubble & Avatar Craft:** Circular avatars using the deterministic 8-color `avatarColorFor` palette, asymmetric grouped speech bubbles with corner-tucked timestamps and `✓`/`✓✓` delivery ticks, pill search/composer bars, smooth entrance/selection animations, clickable own profile avatars (`#authAvatarPickBtn`, `#sidebarMyAvatarBtn`, `#railAvatarBtn`, `#settingsAvatarBtn`), interactive HTML5 Canvas crop/rotate/adjust editor (`#avatarEditorBackdrop`), multi-select bar (1 item -> Info/Edit/Delete; 2+ -> Delete & Select All), and an in-app photo/video viewer modal (`#mediaViewerBackdrop`).

---

## 4.2 Browser Cryptography with `window.crypto.subtle` ([crypto.js](../frontend/crypto.js) + [app.js](../frontend/app.js))

The Web Cryptography API runs natively inside C++ in your browser (fast and hardware-accelerated):
- `generateAndStoreKeyPair(username)`:
  Calls `window.crypto.subtle.generateKey({ name: "ECDH", namedCurve: "P-256" }, true, ["deriveKey"])` and exports the public key in `spki` format.
- `deriveWrappingKey` / `wrapPrivateKey` / `unwrapKeyPairFromBackup`:
  Exports PKCS#8 private bytes, derives a 256-bit `AES-GCM` wrapping key using `PBKDF2` (100,000 SHA-256 iterations), and encrypts/decrypts the key backup.
- `deriveSharedAesKey` + `getOrDerivePeerCrypto(publicKeyB64)`:
  Imports the peer's SPKI Base64 public key, runs ECDH to derive a 256-bit `AES-GCM` conversation key, and caches `{ fingerprint, sharedSecretKey }` inside session-scoped `sharedKeyCache` (cleared on `logout()`) so thread switches do not repeat ECDH/SHA-256 derivation.
- `encryptPlaintext` / `decryptCiphertext`:
  Encrypts/decrypts UTF-8 strings with a fresh 12-byte random IV per message.
- `generateGroupAesKey` / `wrapGroupKeyForPeer` / `unwrapGroupKeyFromPeer` (`v2.8.0`):
  Generates a random 256-bit `AES-GCM` group key on group creation and wraps/unwraps it per member using the creator/adder's ECDH `P-256` shared secret, so neither the server nor non-members can read group messages.

---

## 4.3 Multi-Store `IndexedDB` (`safeMessKeysDB`, `DB_VERSION = 5`) in [storage.js](../frontend/storage.js)

Why `IndexedDB` instead of `localStorage`?
1. `CryptoKey` objects can be stored cleanly alongside binary-heavy media data.
2. `localStorage` is capped around 5 MB and blocks the UI thread synchronously; `IndexedDB` is asynchronous and holds hundreds of megabytes of cached photos/files smoothly.

Four object stores live inside `safeMessKeysDB`:
- **`keypairs`** (keyPath: `username`): persists your ECDH `privateKey`, `publicKey`, and `publicKeyBase64`.
- **`media_cache`** (keyPath: `cacheKey`, indexed by `pair`): stores decrypted images, videos, and documents keyed by conversation pair (`[userA, userB].sort().join("::")`) and `iv` / message `id`.
- **`users_cache`** (keyPath: `owner`): caches the authenticated user's directory/contact list (`saveUsersCache` / `loadUsersCache`) so `restoreSavedSession()` hydrates contacts and user identity instantaneously on startup before `/api/auth/me` or `/api/users/search` responds (updated when `searchUsers()` runs with `q === ""`).
- **`hidden_messages`** (keyPath: `pair`): stores `id:`/`iv:` keys of received messages removed locally during single/multi-select deletion (`addHiddenMessageKeys`, `loadHiddenMessageKeys`, `removeCachedMediaByIdsOrIvs`) so server refreshes never resurrect locally dismissed messages.

Because the server deletes `is_media = 1` rows as soon as your peer downloads them (`ackMediaDelivered`), loading a chat merges server history (`GET /api/messages/{me}/{peer}`) with `loadCachedMediaForPair(me, peer)`, deduplicating by `id` / `iv` so your shared photos and files stay visible in your browser forever!

---

## 4.4 Client-Side Image Compression & Media Envelopes

When a user selects an attachment in the paperclip picker (`handleAttachmentSelected`):
- **Images**: Loaded into an off-screen HTML5 `<canvas>`, scaled down so the longest edge is at most `1280px`, and compressed as JPEG (`0.82` quality). This turns a 6 MB phone photo into ~150 KB before encryption!
- **Documents (PDF, ZIP, TXT, etc.)**: Checked against size limits (raw bytes <= 5.2 MB so Base64 + JSON + AES-GCM stays comfortably under the server's 8 MB `MAX_CIPHERTEXT_CHARS` cap) and encoded as Base64.
- Wrapped in the `__safemess__` media JSON envelope, encrypted with `encryptPlaintext`, and sent over WebSocket with `is_media: true`.

---

## 4.5 Privacy, Key Verification, XSS Hardening & Account Deletion

- **Fingerprint Verification & Privacy Controls**: The info drawer displays your SHA-256 public key fingerprint (`myFingerprintEl`), peer fingerprint (`peerFingerprintEl`), ECDH shared-secret status, and per-conversation **Disappearing Messages** timer (`Off` / `1m` / `1h` / `24h` / `7d`, persisted in `localStorage("safemess_disappear::<pair>")` with a 10s local expiry sweep).
- **App Lock & Online Status Privacy**: Settings includes the **Show online status** toggle (`GET/PUT /api/profile/privacy`), plus **App Lock** (`safemess_applock::<user>`, salted SHA-256 PIN + HTTPS WebAuthn platform biometric/passkey unlock via `#appLockOverlay` and rail lock button `#lockAppNowBtn`).
- **Local Timezone Display & Schedule Messages**: `utils.js` parses server UTC timestamps (`parseUtcDate`) and formats all bubbles, date dividers, pinned cards, viewer metadata, and Message Info rows in the browser's local timezone (e.g., IST `+05:30`); `#scheduleMsgBtn` + `#scheduleBackdrop` encrypts and schedules delivery via `/api/messages/schedule*`. Delivered media deletion (`404` on server when already purged) cleanly persists local `hidden_messages` and removes `media_cache` entries.
- **XSS & Attachment Safety**: Message date dividers and message info rows are built using safe DOM `createElement` + `.textContent` (no `.innerHTML` string interpolation), and attachment `data:` URLs enforce strict MIME allowlists (`safeImageDataUrl` / `safeAttachmentDataUrl`) + sanitized download filenames (`safeDownloadName`).
- **Self-Service Identity, Moderation & Account Deletion**:
  - Sign-up and Settings validate `@username` availability live against `GET /api/users/check-username`.
  - Settings supports editing `@username` handles + Display Names (`PUT /api/profile/handle`), unblocking previously blocked users (`#blockedUsersList`), signing out of every device (`POST /api/auth/logout-all`), and permanently deleting the account + IndexedDB keypair (`POST /api/profile/delete-account` or via the standalone `/delete-account` portal).
  - Active chats expose **Block user** and **Report user** controls in the right info drawer (`#blockPeerBtn`, `#reportPeerBtn`).
  - `logout()` and `stopSupabaseFallback()` explicitly clear all ping, reconnect, banner, typing, and search timers cleanly.

Next up: **[Chapter 5: The Native Android App](./05-The-Android-App.md)**.
