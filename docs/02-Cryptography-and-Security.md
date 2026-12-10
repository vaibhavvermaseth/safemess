# Chapter 2: How Messages Are Secured (Zero-Knowledge E2EE)

Even though cryptography sounds intimidating, **safeMess** relies on **four simple, battle-tested building blocks**. Both the Web Browser (`window.crypto.subtle` in [crypto.js](../frontend/crypto.js) + [app.js](../frontend/app.js)) and the Android App (`javax.crypto` / `java.security` in [E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt)) implement the **exact same algorithms and byte formats**, so an Android user and a Web user can chat seamlessly (and both clients cache derived peer AES keys in memory per session via `sharedKeyCache` / `peerCryptoCache`, clearing them on logout).

---

## 2.1 Layer 1: Transport Security (HTTPS & WSS)

Before our app encryption even starts, **Cloudflare Named Tunnel (`https://safemess.d1vy.in`)** wraps all traffic between phones/browsers and the server inside **TLS (`https://` and `wss://`)**.
- Why it matters for security: Without HTTPS, browsers **disable `window.crypto.subtle`** (WebCrypto refuses to run on insecure `http://` sites outside `localhost`), and Wi-Fi sniffers could tamper with web assets or observe metadata.
- With TLS + our E2EE, your traffic is encrypted **twice**: once on the wire (TLS), and once inside the payload (AES-256-GCM) so neither Cloudflare, Supabase fallback tables, nor the SQLite database can read messages.

---

## 2.2 Layer 2: Key Exchange — ECDH (`P-256` / `secp256r1`)

### The Paint-Mixing Analogy
How do **Vaibhav** and **Ayush** agree on a secret password while an eavesdropper (and the server) is watching everything they send?

1. **Public Starting Color (`P-256` Curve)**: Everyone agrees on the mathematical elliptic curve `secp256r1` (called `P-256` in WebCrypto).
2. **Private Key (Secret Paint)**:
   - Vaibhav creates a random secret number $d_A$.
   - Ayush creates a random secret number $d_B$.
   - Neither ever leaves its owner's device unencrypted.
3. **Public Key (Mixed Paint)**:
   - Each person mixes the starting curve point with their private secret to produce a **Public Key** ($Q_A$ and $Q_B$).
   - Like mixed paint, given $Q_A$, it is practically impossible for a computer to figure out $d_A$.
   - Public keys are exported in standard **X.509 SPKI** Base64 format (`public_key` column in SQLite). Private keys use **PKCS#8** format.
4. **Deriving the Shared Secret**:
   - Vaibhav computes: $\text{SharedKey} = \text{ECDH}(d_A, Q_B)$
   - Ayush computes: $\text{SharedKey} = \text{ECDH}(d_B, Q_A)$
   - By elliptic-curve math, $d_A \cdot (d_B \cdot G) = d_B \cdot (d_A \cdot G)$, so **both arrive at the exact same 256-bit (32-byte) secret key**, without the secret ever touching the internet!

### Cross-Platform Byte Compatibility Fix (Critical Detail)
- On Android ([E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt)):
  `KeyAgreement.getInstance("ECDH").generateSecret()` returns the raw 32-byte X-coordinate on `secp256r1`, wrapped directly in `SecretKeySpec(sharedSecret, "AES")` (and cached per peer public key during the active session by `SafeMessViewModel.derivePeerCryptoCached`).
- On Web ([crypto.js](../frontend/crypto.js) + `getOrDerivePeerCrypto` in [app.js](../frontend/app.js)):
  `window.crypto.subtle.deriveKey({ name: "ECDH", public }, myPrivateKey, { name: "AES-GCM", length: 256 }, ...)` extracts the exact same 256 bits from the raw ECDH shared secret!

---

## 2.3 Layer 3: Message & Media Encryption — `AES-256-GCM`

Once both sides hold the shared 256-bit AES key, every message, photo, and document is encrypted with **AES-GCM** (Galois/Counter Mode):

| Field Sent to Server | Size / Format | Why It Exists |
| :--- | :--- | :--- |
| `ciphertext` | Base64 bytes (message + 16-byte GCM auth tag) | Encrypted payload. Impossible to read without the AES key. Also **tamper-proof**: changing even 1 bit causes decryption to fail immediately! |
| `iv` | 12 random bytes (96 bits), Base64 encoded | Ensures that encrypting `"hello"` twice produces two **completely different** ciphertexts, preventing pattern leaks. |

> [!WARNING]
> **Golden Rule of AES-GCM**: Never reuse the same `(Key, IV)` pair. Both `encrypt()` in Android and `encryptPlaintext()` on Web generate a fresh cryptographically random 12-byte IV (`SecureRandom` / `crypto.getRandomValues`) for **every single message and edit**.

### What About Photos & Documents?
Instead of sending unencrypted filenames or MIME types separately to the server, **safeMess** puts all file metadata *inside* the encrypted payload as a JSON envelope:
```json
{
  "__safemess__": "media",
  "kind": "image",
  "name": "photo.jpg",
  "mime": "image/jpeg",
  "size": 142310,
  "data": "<base64 file bytes>"
}
```
The server doesn't even know the filename or whether an attachment is a JPEG photo or a PDF document — it only sees an encrypted `ciphertext` blob (and an `is_media = 1` flag so it knows to delete the ciphertext after delivery!).

---

## 2.4 Key Fingerprints (Spotting Impersonators)

Every user's header displays a short colon-separated code like `7b56:780b:1e25:...`.
How is it made?
1. Decode the peer's SPKI `public_key` from Base64 into raw bytes.
2. Hash those bytes with **SHA-256**.
3. Take the first 16 bytes (32 hex characters) and group them into 4-character blocks separated by `:` (`computeFingerprint`).

If two users compare their fingerprints in person and they match, they have mathematical proof that no attacker swapped their public keys on the server.

---

## 2.5 Multi-Device Login Without Breaking E2EE (Encrypted Key Backup)

Normally, pure E2EE keys live on one phone — if you buy a new phone or open Chrome on another computer, your old messages would show `[Unable to decrypt — key mismatch]`.

**safeMess** solves this cleanly **without letting the server know your private key**:
1. When you register (or upgrade a legacy account), your device derives a **256-bit AES Wrapping Key** from your password using **PBKDF2-HMAC-SHA256** (`100,000` iterations + random 16-byte `key_salt`).
2. Your device encrypts (**wraps**) your PKCS#8 ECDH Private Key using **AES-256-GCM** (with a fresh 12-byte `key_iv`).
3. It uploads `{encrypted_private_key, key_salt, key_iv}` to the server.
4. Notice: the server receives the wrapped blob, **not** your wrapping key or plaintext private key. When you log in from a new device and type your password, your new device re-derives the wrapping key locally and unwraps your exact identity!
5. When you change your password (`POST /api/profile/change-password`), your client re-wraps your private key under the new password and uploads the updated backup in the same request.

---

## 2.6 Server Authentication Security (Argon2id, Rate Limits & Sessions)

On the server ([backend/security.py](../backend/security.py) & [backend/main.py](../backend/main.py)):
- **Argon2id Password Hashing**: `hash_password()` hashes passwords with **Argon2id** (`time_cost=3`, `memory_cost=65536` [64 MiB], `parallelism=2`, `hash_len=32`, `salt_len=16`). Legacy PBKDF2-HMAC-SHA256 hashes are automatically verified in constant time and upgraded transparently to Argon2id on login (`verify_password_and_needs_rehash`).
- **Minimum Password Strength**: New registrations, Google backup passwords, and password changes enforce **8–128 characters**.
- **Brute-Force Lockouts & Rate Limiting**: Sliding-window per-IP and per-account rate limiters guard auth, handle lookups, contacts, messaging, and OAuth routes. Failed logins trigger progressive `auth_failures` lockouts (`5`/`8`/`12` failures -> `5`/`15`/`60` min `HTTP 429` with `Retry-After`) and log events to `security_audit_logs`.
- **Expiring & Revocable Sessions**:
  - Primary bearer tokens (`secrets.token_urlsafe(32)`) are stored **SHA-256 hashed** (`sha256:<hex>`) in SQLite `sessions` with a bounded **14-day sliding TTL** (`expires_at`).
  - Both primary tokens and **7-day ES256 fallback tokens** carry a per-user `token_version` (`tv`), allowing instant global revocation across every device via `POST /api/auth/logout-all` or password change.
- **On-Device Keystore Protection (Android)**: [SecurePrefs.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/SecurePrefs.kt) encrypts stored E2EE keypairs, session tokens, and fallback config at rest using **AndroidKeyStore** (`AES/GCM/NoPadding`, 256-bit key) with `android:allowBackup="false"`.

Next up: **[Chapter 3: The FastAPI & SQLite Backend](./03-The-Backend-Engine.md)**.
