# safeMess — Main PC Migration & Antigravity Handoff Guide

Use this document on your **main PC** to restore the full `safeMess` development, server deployment, and Google Play Store publishing environment, and paste the **Prompt for Antigravity** section at the bottom into Antigravity on your new PC.

---

## 1. Repository & Branch State
- **GitHub Repo:** `https://github.com/vaibhavvermaseth/safeMess.git` (redirects to `https://github.com/vaibhavvermaseth/safemess.git`)
- **Production / Play Store Branch:** `main` (latest pushed commit: `e056c4f`, `versionName = "1.0.0"`, `versionCode = 38`)
- **Testing Branch:** `divyansh` (always develop/test on `divyansh` if doing experimental work, then merge to `main` to deploy)

Clone on your main PC:
```powershell
git clone https://github.com/vaibhavvermaseth/safeMess.git
cd safeMess
git checkout main
```

---

## 2. Local-Only Files to Copy Manually (NOT in Git)
These files are gitignored for security and **must** be copied from your old PC (e.g., via USB drive or encrypted transfer) into the exact same paths on your main PC:

1. **Android Signing Keystores & Config:**
   - `android/keystore.properties`
   - `android/app/safemess-release.jks` (sideload signing key)
   - `android/app/play-upload-keystore.jks` (Google Play 4096-bit upload key)
2. **Backend Environment Secrets:**
   - `backend/.env` (contains `JWT_SECRET`, `SUPABASE_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, etc.)
3. **Built Release Artifacts (optional, can also be rebuilt):**
   - `android/app/build/outputs/bundle/playRelease/app-play-release.aab` (`versionCode = 38`, `4,848,645` bytes)
   - `android/app/build/outputs/apk/play/release/app-play-release.apk`
   - `android/app/build/outputs/apk/sideload/release/app-sideload-release.apk`
4. **Play Store Graphics:**
   - `playstore-assets/app_icon_512x512.png`
   - `playstore-assets/feature_graphic_1024x500.png`
5. **SSH Key for `instabox.sh`:**
   - Your `~/.ssh/` key used to connect to `ibssh_qdkul6qr2tougwwdfrtuj63sm4@ssh.instabox.sh` (port `2222`).

---

## 3. Required Tools on the Main PC
- **Git**
- **Python 3.12+** (`pip install -r backend/requirements.txt`)
- **Node.js** (for frontend JS syntax checks)
- **Java JDK 17+** & **Android SDK** (with `compileSdk 36` / `build-tools 36.0.0`)
- **OpenSSH** (for `scripts/deploy-from-main.ps1` and `scripts/backup-instabox-db.ps1`)

---

## 4. Server & Deployment (`instabox.sh`)
- **Live Domain:** `https://safemess.d1vy.in`
- **SSH Target:** `ibssh_qdkul6qr2tougwwdfrtuj63sm4@ssh.instabox.sh` (port `2222`)
- **Remote Path:** `/data/safemess-release-4ac3d8e896ea`
- **Services:** `safemess.service` and `safemess-tunnel.service`
- **Deploy from `main`:**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\deploy-from-main.ps1
  ```
- **Privacy & Deletion URLs:**
  - `https://safemess.d1vy.in/privacy`
  - `https://safemess.d1vy.in/delete-account`

---

## 5. Current Google Play Console Status (`com.safemess.app`)
- **Developer Account:** Veni Vidi Vici Studios (`divyanshlabs@gmail.com`)
- **Completed:**
  - App created (`safeMess`, `com.safemess.app`)
  - App access, Ads, Content rating, Target audience, Data safety, Government apps, Financial features, Advertising ID, Health apps, Trader status
  - Store settings (`Communication`, contact email) & Default store listing (descriptions, icon, feature graphic, screenshots)
  - Closed testing (`Alpha`) track: `178 countries/regions`, `safeMess Testers` (`12` emails), and `app-play-release.aab` (`versionCode = 38`, `1.0.0`) uploaded
- **Remaining Step on Main PC:**
  1. Complete **App content → Foreground service permissions** (`FOREGROUND_SERVICE_DATA_SYNC` → **Network processing → Other** + upload a 10–20s Unlisted YouTube/Drive video showing `SafeMessNotificationService` in the notification shade).
  2. Go to **Closed testing → Preview and confirm → Save → Send changes for review**.
  3. After 14 continuous days with 12+ opted-in testers, click **Apply for production**.

---

## 6. Prompt to Paste into Antigravity on Your Main PC
> I just migrated the `safeMess` project to this PC. Please read `docs/PC_MIGRATION_HANDOFF.md` and `docs/CONTEXT.md` first, verify that `android/keystore.properties`, `android/app/play-upload-keystore.jks`, `android/app/safemess-release.jks`, `backend/.env`, and SSH access to `instabox.sh` are all in place, and help me finish the remaining Play Store submission steps.
