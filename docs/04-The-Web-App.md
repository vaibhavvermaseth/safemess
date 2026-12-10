# Chapter 4: The Web App (Pure HTML, CSS & JS)

The Web Client ([frontend/index.html](../frontend/index.html), [frontend/style.css](../frontend/style.css), modular ES modules [app.js](../frontend/app.js), [crypto.js](../frontend/crypto.js), [storage.js](../frontend/storage.js), [utils.js](../frontend/utils.js), plus [privacy.html](../frontend/privacy.html), [delete-account.html](../frontend/delete-account.html), and [delete-account.js](../frontend/delete-account.js)) deliberately uses **zero build steps and zero frameworks** (no React/Webpack/node_modules). FastAPI serves these files directly from disk with GZip compression under a strict `script-src 'self'` Content Security Policy.

---

## 4.1 Claymorphism Design & Responsive Layout (`index.html` + `style.css`)

Instead of flat boxes, the Web UI uses soft **Claymorphism**:
- Layered outer shadows + subtle inner white highlights (`--clay-shadow`, `--clay-inset`) defined via CSS custom properties (`:root` and `body.dark`).
- Supports automatic dark-mode detection via `window.matchMedia("(prefers-color-scheme: dark)")`, persisted in `localStorage("safemess_theme")`.
- On mobile screens, responsive CSS media queries switch cleanly between the **People Directory** sidebar and the **Active Chat** panel.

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

---

## 4.3 Multi-Store `IndexedDB` (`safeMessKeysDB`, `DB_VERSION = 4`) in [storage.js](../frontend/storage.js)

Why `IndexedDB` instead of `localStorage`?
1. `CryptoKey` objects can be stored cleanly alongside binary-heavy media data.
2. `localStorage` is capped around 5 MB and blocks the UI thread synchronously; `IndexedDB` is asynchronous and holds hundreds of megabytes of cached photos/files smoothly.

Three object stores live inside `safeMessKeysDB`:
- **`keypairs`** (keyPath: `username`): persists your ECDH `privateKey`, `publicKey`, and `publicKeyBase64`.
- **`media_cache`** (keyPath: `cacheKey`, indexed by `pair`): stores decrypted images and documents keyed by conversation pair (`[userA, userB].sort().join("::")`) and `iv` / message `id`.
- **`users_cache`** (keyPath: `owner`): caches the authenticated user's directory/contact list (`saveUsersCache` / `loadUsersCache`) so `restoreSavedSession()` hydrates contacts and user identity instantaneously on startup before `/api/auth/me` or `/api/users/search` responds (updated when `searchUsers()` runs with `q === ""`).

Because the server deletes `is_media = 1` rows as soon as your peer downloads them (`ackMediaDelivered`), loading a chat merges server history (`GET /api/messages/{me}/{peer}`) with `loadCachedMediaForPair(me, peer)`, deduplicating by `id` / `iv` so your shared photos and files stay visible in your browser forever!

---

## 4.4 Client-Side Image Compression & Media Envelopes

When a user selects an attachment in the paperclip picker (`handleAttachmentSelected`):
- **Images**: Loaded into an off-screen HTML5 `<canvas>`, scaled down so the longest edge is at most `1280px`, and compressed as JPEG (`0.82` quality). This turns a 6 MB phone photo into ~150 KB before encryption!
- **Documents (PDF, ZIP, TXT, etc.)**: Checked against size limits (raw bytes <= 5.2 MB so Base64 + JSON + AES-GCM stays comfortably under the server's 8 MB `MAX_CIPHERTEXT_CHARS` cap) and encoded as Base64.
- Wrapped in the `__safemess__` media JSON envelope, encrypted with `encryptPlaintext`, and sent over WebSocket with `is_media: true`.

---

## 4.5 Privacy, Key Verification, XSS Hardening & Account Deletion

- **Fingerprint Verification**: The info drawer displays your SHA-256 public key fingerprint (`myFingerprintEl`), peer fingerprint (`peerFingerprintEl`), and ECDH shared-secret status.
- **XSS & Attachment Safety**: Message date dividers and message info rows are built using safe DOM `createElement` + `.textContent` (no `.innerHTML` string interpolation), and attachment `data:` URLs enforce strict MIME allowlists (`safeImageDataUrl` / `safeAttachmentDataUrl`) + sanitized download filenames (`safeDownloadName`).
- **Self-Service Identity, Moderation & Account Deletion**:
  - Sign-up and Settings validate `@username` availability live against `GET /api/users/check-username`.
  - Settings supports editing `@username` handles + Display Names (`PUT /api/profile/handle`), unblocking previously blocked users (`#blockedUsersList`), signing out of every device (`POST /api/auth/logout-all`), and permanently deleting the account + IndexedDB keypair (`POST /api/profile/delete-account` or via the standalone `/delete-account` portal).
  - Active chats expose **Block user** and **Report user** controls in the right info drawer (`#blockPeerBtn`, `#reportPeerBtn`).
  - `logout()` and `stopSupabaseFallback()` explicitly clear all ping, reconnect, banner, typing, and search timers cleanly.

Next up: **[Chapter 5: The Native Android App](./05-The-Android-App.md)**.
