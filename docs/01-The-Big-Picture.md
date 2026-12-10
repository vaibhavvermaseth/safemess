# Chapter 1: The Big Picture & Architecture

## 1.1 What Problem Does **safeMess** Solve?

Most popular chat apps run on giant company servers that sit in the middle of your conversations. Even if you trust them today, you don't own the server, you can't inspect the live database, and your photos sit on someone else's cloud drives.

**safeMess** is a self-hosted, **Zero-Knowledge End-to-End Encrypted (E2EE)** messenger deployed over HTTPS (`https://safemess.d1vy.in`) that talks directly to:
1. A **Web App** (works in Chrome, Firefox, mobile browsers — no install required).
2. A **Native Android App** (Kotlin + Jetpack Compose, with `play` and `sideload` flavors, AndroidKeyStore key protection, and background notifications).
3. A **Local Developer Admin Dashboard (`dev safeMess`)** that only listens on `127.0.0.1:8001` so *only you* sitting locally can monitor storage, user stats, and `security_audit_logs`.

---

## 1.2 What Does "Zero-Knowledge" Mean?

Imagine mailing a locked metal briefcase through a post office:
- You write your letter, lock it inside the briefcase, and hand the locked briefcase to the postal worker (the **safeMess server**).
- The postal worker carries the briefcase to your friend and stores it in a locker if your friend is offline.
- Even if someone steals the entire post office (`backend/chat.db`), **all they get is locked briefcases** (`ciphertext` + `iv`). The server **never receives your private key** in readable form and **never sees your password or shared chat key**.

```mermaid
flowchart LR
    A["Phone A / Browser A<br/>(Encrypts with Shared AES Key)"] -->|"Locked Box: {ciphertext, iv}"| S["instabox.sh / Server<br/>FastAPI + SQLite<br/>(Zero Knowledge Primary)"]
    S -->|"Locked Box: {ciphertext, iv}"| B["Phone B / Browser B<br/>(Decrypts with Same AES Key)"]
    T["Cloudflare Named Tunnel<br/>https://safemess.d1vy.in"] -.->|"Permanent HTTPS / WSS"| S
    R["Supabase Realtime Relay<br/>(Zero-Knowledge Fallback)"] -.->|"Sync & Drain on Recovery"| S
    D["dev safeMess<br/>http://127.0.0.1:8001"] -.->|"Local-Only Admin"| S
```

---

## 1.3 Life of a Single Message (Step-by-Step)

Suppose **Vaibhav** sends `"Hey, meet at 5!"` to **Ayush**:

1. **Add Mutual Contact & Lookup Public Key**: Vaibhav adds Ayush by `@username` handle (`POST /api/contacts/add`) and fetches Ayush's **Public Key** via `GET /api/users/ayush/public-key` (protected by Bearer authentication and mutual contact/participant IDOR checks).
2. **Derive Shared Secret Locally**: Using Vaibhav's **Private Key** (kept strictly on Vaibhav's device) + Ayush's **Public Key**, the device computes a secret 256-bit AES key using **ECDH (`P-256`)**. Neither key nor secret ever travels over the network.
3. **Encrypt Locally**: Vaibhav's device generates a brand-new random 12-byte **IV (Initialization Vector)** and locks `"Hey, meet at 5!"` using **AES-256-GCM**. Output: Base64 `ciphertext` + Base64 `iv`.
4. **Send Over WebSocket**: Vaibhav's app sends `{sender: "vaibhav", recipient: "Ayush", ciphertext: "...", iv: "...", is_media: false}` over an encrypted `wss://` WebSocket to `backend/main.py`.
5. **Relay & Store**: The server checks size/storage caps, saves `{ciphertext, iv}` into SQLite `messages`, sends an `ack` back to Vaibhav with the new message `id`, and immediately pushes the encrypted `message` frame to Ayush if Ayush is online.
6. **Decrypt on Receiver**: Ayush's device combines Ayush's **Private Key** + Vaibhav's **Public Key** to derive the **exact same 256-bit AES key**, decrypts `ciphertext` with `iv`, verifies GCM integrity, and renders `"Hey, meet at 5!"`.

---

## 1.4 Why Store-and-Forward for Photos & Documents?

Text messages take only ~100 bytes each — 1 million text messages barely fill 150 MB. Photos and PDFs, however, can be several megabytes each and would quickly fill your laptop's SSD.

Rather than trying peer-to-peer phone-to-phone transfers (which fail whenever phones sit behind mobile carrier NAT/firewalls or go to sleep), **safeMess** uses **Store-and-Forward with Automatic Deletion**:
1. When you attach a photo or document (`is_media = true`), the server temporarily stores the encrypted blob in `chat.db`.
2. As soon as the recipient downloads and decrypts it (either live over WebSocket or when opening the chat later), their client caches the decrypted copy **locally on their own device** (`IndexedDB` on Web, `filesDir/media_cache/` on Android) and sends a **`delivered_ack`** signal back to the server.
3. The server immediately **deletes the row from `chat.db`** and reclaims disk pages with `PRAGMA incremental_vacuum`.
4. As a safety net, `chat.db` also enforces a **5 GB soft cap** (pruning old/expired items automatically, including any undelivered media older than 14 days) and a **10 GB hard cap**.

Next up: **[Chapter 2: How Messages Are Secured](./02-Cryptography-and-Security.md)** — the math made simple!
