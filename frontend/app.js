(() => {
  "use strict";

  const DB_NAME = "safeMessKeysDB";
  const DB_VERSION = 2;
  const STORE_NAME = "keypairs";
  const MEDIA_STORE = "media_cache";

  function detectBackendUrl() {
    if (window.location.port === "5500") {
      return `${window.location.protocol}//${window.location.hostname}:8000`;
    }
    return window.location.origin;
  }

  const state = {
    username: "",
    avatar: "",
    token: "",
    recipient: "",
    recipientAvatar: "",
    backendUrl: detectBackendUrl(),
    keyPair: null,
    publicKeyBase64: "",
    publicKeyFingerprint: "",
    recipientFingerprint: "",
    sharedSecretKey: null,
    ws: null,
    searchTimer: null,
    editingMessageId: null,
    notificationsEnabled: localStorage.getItem("safemess_notifications") === "true",
    debugEntries: [],
  };

  // DOM
  const authView = document.getElementById("authView");
  const workspaceView = document.getElementById("workspaceView");
  const authForm = document.getElementById("authForm");
  const usernameInput = document.getElementById("usernameInput");
  const passwordInput = document.getElementById("passwordInput");
  const registerBtn = document.getElementById("registerBtn");
  const userSearchInput = document.getElementById("userSearchInput");
  const refreshUsersBtn = document.getElementById("refreshUsersBtn");
  const userResultsList = document.getElementById("userResultsList");
  const wsStatusBadge = document.getElementById("wsStatusBadge");
  const statusBanner = document.getElementById("statusBanner");
  const activePeerLabel = document.getElementById("activePeerLabel");
  const peerSubStatus = document.getElementById("peerSubStatus");
  const peerHeaderAvatar = document.getElementById("peerHeaderAvatar");
  const sharedSecretPill = document.getElementById("sharedSecretPill");
  const messagesList = document.getElementById("messagesList");
  const messageForm = document.getElementById("messageForm");
  const attachmentInput = document.getElementById("attachmentInput");
  const attachBtn = document.getElementById("attachBtn");
  const messageInput = document.getElementById("messageInput");
  const sendBtn = document.getElementById("sendBtn");
  const editingBar = document.getElementById("editingBar");
  const cancelEditBtn = document.getElementById("cancelEditBtn");
  const themeToggleBtn = document.getElementById("themeToggleBtn");

  // Drawer DOM
  const openDrawerBtn = document.getElementById("openDrawerBtn");
  const closeDrawerBtn = document.getElementById("closeDrawerBtn");
  const sideDrawer = document.getElementById("sideDrawer");
  const drawerBackdrop = document.getElementById("drawerBackdrop");
  const drawerAvatar = document.getElementById("drawerAvatar");
  const drawerUsername = document.getElementById("drawerUsername");
  const avatarFileInput = document.getElementById("avatarFileInput");
  const changeAvatarBtn = document.getElementById("changeAvatarBtn");
  const drawerFindPeopleBtn = document.getElementById("drawerFindPeopleBtn");
  const shareLinkBtn = document.getElementById("shareLinkBtn");
  const notificationsToggle = document.getElementById("notificationsToggle");
  const darkModeToggle = document.getElementById("darkModeToggle");
  const toggleDiagnosticsBtn = document.getElementById("toggleDiagnosticsBtn");
  const changePasswordForm = document.getElementById("changePasswordForm");
  const currentPwInput = document.getElementById("currentPwInput");
  const newPwInput = document.getElementById("newPwInput");
  const logoutBtn = document.getElementById("logoutBtn");

  // Diagnostics DOM
  const debugPanelSection = document.getElementById("debugPanelSection");
  const logSyncStatus = document.getElementById("logSyncStatus");
  const myFingerprintEl = document.getElementById("myFingerprintEl");
  const peerFingerprintEl = document.getElementById("peerFingerprintEl");
  const derivedSecretStatusEl = document.getElementById("derivedSecretStatusEl");
  const debugPayloadLog = document.getElementById("debugPayloadLog");
  const copyGeminiLogsBtn = document.getElementById("copyGeminiLogsBtn");
  const clearDebugLogBtn = document.getElementById("clearDebugLogBtn");

  // ---------- Helpers ----------

  function showBanner(message, type = "info") {
    statusBanner.textContent = message;
    statusBanner.className = `status-banner ${type}`;
  }

  function hideBanner() {
    statusBanner.className = "status-banner hidden";
    statusBanner.textContent = "";
  }

  function setAvatarElement(el, username, avatarDataUrl) {
    el.innerHTML = "";
    if (avatarDataUrl) {
      const img = document.createElement("img");
      img.src = avatarDataUrl;
      img.alt = username || "avatar";
      el.appendChild(img);
    } else {
      el.textContent = (username || "?").slice(0, 1).toUpperCase();
    }
  }

  function openDrawer() {
    sideDrawer.classList.add("open");
    drawerBackdrop.classList.remove("hidden");
  }

  function closeDrawer() {
    sideDrawer.classList.remove("open");
    drawerBackdrop.classList.add("hidden");
  }

  function applyTheme(dark) {
    document.body.classList.toggle("dark", dark);
    themeToggleBtn.textContent = dark ? "☀️ Light" : "🌙 Dark";
    darkModeToggle.checked = dark;
    localStorage.setItem("safemess_theme", dark ? "dark" : "light");
  }

  const savedTheme = localStorage.getItem("safemess_theme");
  const prefersDark = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
  applyTheme(savedTheme ? savedTheme === "dark" : prefersDark);
  notificationsToggle.checked = state.notificationsEnabled;

  async function syncDiagnosticLog(level, event, details) {
    try {
      const detailStr = typeof details === "string" ? details : JSON.stringify(details);
      const res = await fetch(`${state.backendUrl}/api/logs`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          username: state.username || null,
          level,
          event,
          details: detailStr,
          user_agent: navigator.userAgent,
        }),
      });
      if (res.ok) {
        logSyncStatus.textContent = `Server Log Sync: OK (${new Date().toLocaleTimeString()})`;
      }
    } catch {
      logSyncStatus.textContent = "Server Log Sync: Offline";
    }
  }

  function appendDebugLog(label, payload, { sync = true, level = "info" } = {}) {
    const timestamp = new Date().toLocaleTimeString();
    const formatted = typeof payload === "string" ? payload : JSON.stringify(payload, null, 2);
    state.debugEntries.unshift(`[${timestamp}] ${label}\n${formatted}`);
    if (state.debugEntries.length > 40) state.debugEntries.pop();
    debugPayloadLog.textContent = state.debugEntries.join("\n\n");
    if (sync) syncDiagnosticLog(level, label, payload);
  }

  function maybeNotify(sender, text) {
    if (!state.notificationsEnabled) return;
    if ("Notification" in window && Notification.permission === "granted" && document.hidden) {
      new Notification(`safeMess: ${sender}`, { body: text });
    }
  }

  function arrayBufferToBase64(buffer) {
    const bytes = new Uint8Array(buffer);
    let binary = "";
    for (let i = 0; i < bytes.byteLength; i += 1) {
      binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary);
  }

  function base64ToUint8Array(base64) {
    const binary = atob(base64);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i += 1) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes;
  }

  async function computeFingerprint(spkiBase64) {
    const raw = base64ToUint8Array(spkiBase64);
    const digest = await window.crypto.subtle.digest("SHA-256", raw);
    const hex = Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, "0"))
      .join("");
    return hex.slice(0, 32).match(/.{1,4}/g).join(":");
  }

  function buildWsUrl(httpUrl, username, token) {
    const url = new URL(httpUrl);
    const wsProtocol = url.protocol === "https:" ? "wss:" : "ws:";
    return `${wsProtocol}//${url.host}/ws/${encodeURIComponent(username)}?token=${encodeURIComponent(token)}`;
  }

  // ---------- IndexedDB & Web Crypto ----------

  function openKeyDb() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          db.createObjectStore(STORE_NAME, { keyPath: "username" });
        }
        if (!db.objectStoreNames.contains(MEDIA_STORE)) {
          const mediaStore = db.createObjectStore(MEDIA_STORE, { keyPath: "cacheKey" });
          mediaStore.createIndex("pair", "pair", { unique: false });
        }
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  async function saveCachedMedia(pair, msgId, sender, envelopeJson, timestamp) {
    const db = await openKeyDb();
    return new Promise((resolve) => {
      const tx = db.transaction(MEDIA_STORE, "readwrite");
      tx.objectStore(MEDIA_STORE).put({
        cacheKey: `${pair}_${msgId}`,
        pair,
        id: msgId,
        sender,
        text: envelopeJson,
        timestamp,
      });
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    });
  }

  async function loadCachedMediaForPair(pair) {
    const db = await openKeyDb();
    return new Promise((resolve) => {
      const tx = db.transaction(MEDIA_STORE, "readonly");
      const req = tx.objectStore(MEDIA_STORE).index("pair").getAll(pair);
      req.onsuccess = () => resolve(req.result || []);
      req.onerror = () => resolve([]);
    });
  }

  function ackMediaDelivered(msgId) {
    if (!msgId || msgId <= 0) return;
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      state.ws.send(JSON.stringify({ type: "delivered_ack", id: msgId }));
    } else if (state.token) {
      fetch(`${state.backendUrl}/api/messages/${msgId}/ack-delivered`, {
        method: "POST",
        headers: { Authorization: `Bearer ${state.token}` },
      }).catch(() => {});
    }
  }

  async function loadStoredKeyPair(username) {
    const db = await openKeyDb();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, "readonly");
      const req = tx.objectStore(STORE_NAME).get(username);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => reject(req.error);
    });
  }

  async function saveStoredKeyPair(username, keyPair, publicKeyBase64) {
    const db = await openKeyDb();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, "readwrite");
      const req = tx.objectStore(STORE_NAME).put({
        username,
        privateKey: keyPair.privateKey,
        publicKey: keyPair.publicKey,
        publicKeyBase64,
        updatedAt: new Date().toISOString(),
      });
      req.onsuccess = () => resolve();
      req.onerror = () => reject(req.error);
    });
  }

  async function generateAndStoreKeyPair(username) {
    const keyPair = await window.crypto.subtle.generateKey(
      { name: "ECDH", namedCurve: "P-256" },
      true,
      ["deriveKey"]
    );
    const spkiBuffer = await window.crypto.subtle.exportKey("spki", keyPair.publicKey);
    const publicKeyBase64 = arrayBufferToBase64(spkiBuffer);
    await saveStoredKeyPair(username, keyPair, publicKeyBase64);
    return { keyPair, publicKeyBase64 };
  }

  async function ensureUserKeyPair(username) {
    const existing = await loadStoredKeyPair(username);
    if (existing && existing.privateKey && existing.publicKey && existing.publicKeyBase64) {
      return {
        keyPair: { privateKey: existing.privateKey, publicKey: existing.publicKey },
        publicKeyBase64: existing.publicKeyBase64,
      };
    }
    return generateAndStoreKeyPair(username);
  }

  async function deriveWrappingKey(password, saltBytes) {
    const baseKey = await window.crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(password),
      "PBKDF2",
      false,
      ["deriveKey"]
    );
    return window.crypto.subtle.deriveKey(
      { name: "PBKDF2", salt: saltBytes, iterations: 100000, hash: "SHA-256" },
      baseKey,
      { name: "AES-GCM", length: 256 },
      false,
      ["encrypt", "decrypt"]
    );
  }

  async function wrapPrivateKey(privateKey, password) {
    const pkcs8Bytes = await window.crypto.subtle.exportKey("pkcs8", privateKey);
    const salt = window.crypto.getRandomValues(new Uint8Array(16));
    const iv = window.crypto.getRandomValues(new Uint8Array(12));
    const wrappingKey = await deriveWrappingKey(password, salt);
    const encrypted = await window.crypto.subtle.encrypt(
      { name: "AES-GCM", iv },
      wrappingKey,
      pkcs8Bytes
    );
    return {
      encrypted_private_key: arrayBufferToBase64(encrypted),
      key_salt: arrayBufferToBase64(salt.buffer),
      key_iv: arrayBufferToBase64(iv.buffer),
    };
  }

  async function unwrapKeyPairFromBackup(encryptedB64, saltB64, ivB64, publicKeyB64, password) {
    const wrappingKey = await deriveWrappingKey(password, base64ToUint8Array(saltB64));
    const pkcs8Buffer = await window.crypto.subtle.decrypt(
      { name: "AES-GCM", iv: base64ToUint8Array(ivB64) },
      wrappingKey,
      base64ToUint8Array(encryptedB64)
    );
    const privateKey = await window.crypto.subtle.importKey(
      "pkcs8",
      pkcs8Buffer,
      { name: "ECDH", namedCurve: "P-256" },
      true,
      ["deriveKey"]
    );
    const publicKey = await window.crypto.subtle.importKey(
      "spki",
      base64ToUint8Array(publicKeyB64),
      { name: "ECDH", namedCurve: "P-256" },
      true,
      []
    );
    return { privateKey, publicKey };
  }

  async function deriveSharedAesKey(myPrivateKey, recipientSpkiBase64) {
    const recipientPublicKey = await window.crypto.subtle.importKey(
      "spki",
      base64ToUint8Array(recipientSpkiBase64),
      { name: "ECDH", namedCurve: "P-256" },
      false,
      []
    );
    return window.crypto.subtle.deriveKey(
      { name: "ECDH", public: recipientPublicKey },
      myPrivateKey,
      { name: "AES-GCM", length: 256 },
      false,
      ["encrypt", "decrypt"]
    );
  }

  async function encryptPlaintext(sharedKey, plaintext) {
    const iv = window.crypto.getRandomValues(new Uint8Array(12));
    const cipherBuffer = await window.crypto.subtle.encrypt(
      { name: "AES-GCM", iv },
      sharedKey,
      new TextEncoder().encode(plaintext)
    );
    return {
      ciphertext: arrayBufferToBase64(cipherBuffer),
      iv: arrayBufferToBase64(iv.buffer),
    };
  }

  async function decryptCiphertext(sharedKey, ciphertextBase64, ivBase64) {
    const plainBuffer = await window.crypto.subtle.decrypt(
      { name: "AES-GCM", iv: base64ToUint8Array(ivBase64) },
      sharedKey,
      base64ToUint8Array(ciphertextBase64)
    );
    return new TextDecoder().decode(plainBuffer);
  }

  // ---------- UI Rendering ----------

  function setAuthenticatedUI(authenticated) {
    if (authenticated) {
      authView.classList.add("hidden");
      workspaceView.classList.remove("hidden");
      openDrawerBtn.classList.remove("hidden");
      wsStatusBadge.textContent = `Online: ${state.username}`;
      wsStatusBadge.className = "clay-pill pill-online";
      drawerUsername.textContent = state.username;
      setAvatarElement(drawerAvatar, state.username, state.avatar);
    } else {
      authView.classList.remove("hidden");
      workspaceView.classList.add("hidden");
      openDrawerBtn.classList.add("hidden");
      debugPanelSection.classList.add("hidden");
      closeDrawer();
      wsStatusBadge.textContent = "Offline";
      wsStatusBadge.className = "clay-pill pill-offline";
    }
  }

  function updateDebugCryptoPanel() {
    myFingerprintEl.textContent = state.publicKeyFingerprint || "—";
    peerFingerprintEl.textContent = state.recipientFingerprint || "—";
    if (state.sharedSecretKey) {
      derivedSecretStatusEl.textContent = `Active (ECDH P-256 -> AES-GCM-256 with ${state.recipient})`;
      sharedSecretPill.textContent = "E2EE Verified";
      sharedSecretPill.className = "clay-pill pill-online";
    } else {
      derivedSecretStatusEl.textContent = "Not derived";
      sharedSecretPill.textContent = "No Shared Secret";
      sharedSecretPill.className = "clay-pill pill-muted";
    }
  }

  function clearMessages(emptyText) {
    messagesList.innerHTML = "";
    if (emptyText) {
      const div = document.createElement("div");
      div.className = "empty-state";
      div.textContent = emptyText;
      messagesList.appendChild(div);
    }
  }

  function formatBytes(bytes) {
    if (!bytes || bytes < 1024) return `${bytes || 0} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function parseMediaPayload(rawText) {
    if (!rawText || !rawText.startsWith("{")) return null;
    try {
      const obj = JSON.parse(rawText);
      if (obj && obj.__safemess__ === "media" && obj.data) return obj;
    } catch {}
    return null;
  }

  function appendMessageBubble({ id, sender, text, timestamp, edited = false, isError = false }) {
    const empty = messagesList.querySelector(".empty-state");
    if (empty) empty.remove();

    const isSent = sender === state.username;
    const media = !isError ? parseMediaPayload(text) : null;
    const row = document.createElement("div");
    row.className = `msg-row ${isSent ? "sent" : "received"}`;
    if (id) row.dataset.msgId = String(id);

    const wrap = document.createElement("div");
    wrap.className = "msg-bubble-wrap";

    const bubble = document.createElement("div");
    bubble.className = `msg-bubble${isError ? " decrypt-error" : ""}`;

    if (media && media.kind === "image") {
      const dataUrl = `data:${media.mime || "image/jpeg"};base64,${media.data}`;
      const img = document.createElement("img");
      img.src = dataUrl;
      img.alt = media.name || "Photo";
      img.className = "chat-media-img";
      img.title = "Click to open/download";
      img.addEventListener("click", () => {
        const a = document.createElement("a");
        a.href = dataUrl;
        a.download = media.name || "safemess-photo.jpg";
        a.click();
      });
      bubble.appendChild(img);
    } else if (media && media.kind === "file") {
      const dataUrl = `data:${media.mime || "application/octet-stream"};base64,${media.data}`;
      const card = document.createElement("div");
      card.className = "doc-card";
      const icon = document.createElement("span");
      icon.textContent = "📄";
      const info = document.createElement("div");
      info.className = "doc-info";
      const nameEl = document.createElement("span");
      nameEl.className = "doc-name";
      nameEl.textContent = media.name || "Document";
      const sizeEl = document.createElement("span");
      sizeEl.className = "doc-size";
      sizeEl.textContent = formatBytes(media.size || 0);
      info.appendChild(nameEl);
      info.appendChild(sizeEl);
      const dl = document.createElement("a");
      dl.className = "doc-dl";
      dl.href = dataUrl;
      dl.download = media.name || "document";
      dl.textContent = "Save";
      card.appendChild(icon);
      card.appendChild(info);
      card.appendChild(dl);
      bubble.appendChild(card);
    } else {
      bubble.textContent = text;
    }

    if (isSent && id && !isError) {
      const actions = document.createElement("div");
      actions.className = "msg-actions";

      if (!media) {
        const editBtn = document.createElement("button");
        editBtn.type = "button";
        editBtn.className = "msg-action-btn";
        editBtn.title = "Edit message";
        editBtn.textContent = "✎";
        editBtn.addEventListener("click", () => startEditingMessage(id, bubble.textContent));
        actions.appendChild(editBtn);
      }

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "msg-action-btn";
      delBtn.title = "Delete message";
      delBtn.textContent = "🗑";
      delBtn.addEventListener("click", () => deleteMessageById(id));

      actions.appendChild(delBtn);
      wrap.appendChild(actions);
    }

    wrap.appendChild(bubble);

    const meta = document.createElement("div");
    meta.className = "msg-meta";
    const timeStr = timestamp ? timestamp.replace("T", " ").slice(0, 19) : new Date().toLocaleTimeString();
    meta.textContent = `${isSent ? "You" : sender} · ${timeStr}${edited ? " · edited" : ""}`;

    row.appendChild(wrap);
    row.appendChild(meta);
    messagesList.appendChild(row);
    messagesList.scrollTop = messagesList.scrollHeight;
  }

  function startEditingMessage(id, currentText) {
    state.editingMessageId = id;
    messageInput.value = currentText;
    editingBar.classList.remove("hidden");
    sendBtn.textContent = "Save";
    messageInput.focus();
  }

  function cancelEditing() {
    state.editingMessageId = null;
    messageInput.value = "";
    editingBar.classList.add("hidden");
    sendBtn.textContent = "Send";
  }

  async function deleteMessageById(id) {
    try {
      const res = await fetch(`${state.backendUrl}/api/messages/${id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) throw new Error("Failed to delete message");
      const row = messagesList.querySelector(`[data-msg-id="${id}"]`);
      if (row) row.remove();
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  function renderUserResults(users) {
    userResultsList.innerHTML = "";
    if (!users.length) {
      const empty = document.createElement("div");
      empty.className = "empty-users";
      empty.textContent = userSearchInput.value.trim() ? "No matching users." : "No other users yet.";
      userResultsList.appendChild(empty);
      return;
    }

    for (const user of users) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `user-item${user.username === state.recipient ? " active" : ""}`;

      const left = document.createElement("div");
      left.className = "user-left";
      const av = document.createElement("div");
      av.className = "avatar avatar-sm";
      setAvatarElement(av, user.username, user.avatar);
      const nameSpan = document.createElement("span");
      nameSpan.textContent = user.username;
      left.appendChild(av);
      left.appendChild(nameSpan);

      const statusSpan = document.createElement("span");
      statusSpan.className = `user-dot${user.online ? " online" : ""}`;
      statusSpan.textContent = user.online ? "●" : "○";

      btn.appendChild(left);
      btn.appendChild(statusSpan);
      btn.addEventListener("click", () => selectRecipientAndLoadChat(user.username));
      userResultsList.appendChild(btn);
    }
  }

  // ---------- Auth & Profile ----------

  async function authenticate(mode) {
    if (!window.crypto || !window.crypto.subtle) {
      showBanner("Web Crypto API requires HTTPS or localhost.", "error");
      return;
    }
    const username = usernameInput.value.trim();
    const password = passwordInput.value;
    if (!username) return showBanner("Please enter a username.", "error");
    if (!password || password.length < 4) return showBanner("Password must be at least 4 characters.", "error");
    hideBanner();

    try {
      let keyPair;
      let publicKeyBase64;
      let requestBody;

      if (mode === "register") {
        const created = await generateAndStoreKeyPair(username);
        keyPair = created.keyPair;
        publicKeyBase64 = created.publicKeyBase64;
        const wrapped = await wrapPrivateKey(keyPair.privateKey, password);
        requestBody = { username, password, public_key: publicKeyBase64, ...wrapped };
      } else {
        requestBody = { username, password };
      }

      const endpoint = mode === "register" ? "/api/register" : "/api/login";
      const res = await fetch(`${state.backendUrl}${endpoint}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(requestBody),
      });

      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.detail || `${mode} failed (${res.status})`);
      }

      const data = await res.json();
      if (mode === "login") {
        if (data.encrypted_private_key && data.key_salt && data.key_iv) {
          keyPair = await unwrapKeyPairFromBackup(
            data.encrypted_private_key,
            data.key_salt,
            data.key_iv,
            data.public_key,
            password
          );
          publicKeyBase64 = data.public_key;
          await saveStoredKeyPair(data.username, keyPair, publicKeyBase64);
        } else {
          const ensured = await ensureUserKeyPair(data.username);
          keyPair = ensured.keyPair;
          publicKeyBase64 = ensured.publicKeyBase64;
          const wrapped = await wrapPrivateKey(keyPair.privateKey, password);
          await fetch(`${state.backendUrl}/api/keys/backup`, {
            method: "POST",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${data.token}` },
            body: JSON.stringify({ public_key: publicKeyBase64, ...wrapped }),
          });
        }
      }

      state.username = data.username;
      state.avatar = data.avatar || "";
      state.token = data.token;
      state.keyPair = keyPair;
      state.publicKeyBase64 = publicKeyBase64;
      state.publicKeyFingerprint = await computeFingerprint(publicKeyBase64);
      state.recipient = "";
      state.sharedSecretKey = null;

      localStorage.setItem(
        "safemess_session",
        JSON.stringify({ username: data.username, token: data.token })
      );

      appendDebugLog(`Auth ${mode} OK`, { username: data.username, fingerprint: state.publicKeyFingerprint });
      setAuthenticatedUI(true);
      updateDebugCryptoPanel();
      connectWebSocket(state.backendUrl, state.username, state.token);
      await searchUsers();
      showBanner(mode === "register" ? `Welcome, ${state.username}!` : `Signed in as ${state.username}.`, "success");
    } catch (err) {
      appendDebugLog(`Auth ${mode} Error`, { error: err.message }, { level: "error" });
      showBanner(err.message || "Authentication failed.", "error");
    }
  }

  function logout() {
    const oldToken = state.token;
    localStorage.removeItem("safemess_session");
    if (oldToken) {
      fetch(`${state.backendUrl}/api/logout`, {
        method: "POST",
        headers: { Authorization: `Bearer ${oldToken}` },
      }).catch(() => {});
    }
    if (state.ws) {
      state.ws.onclose = null;
      state.ws.close();
      state.ws = null;
    }
    state.username = "";
    state.avatar = "";
    state.token = "";
    state.recipient = "";
    state.keyPair = null;
    state.sharedSecretKey = null;
    cancelEditing();
    passwordInput.value = "";
    activePeerLabel.textContent = "Select a conversation";
    peerSubStatus.textContent = "Choose someone from People to chat";
    setAvatarElement(peerHeaderAvatar, "?", "");
    clearMessages("Select a person on the left to start an end-to-end encrypted chat.");
    setAuthenticatedUI(false);
    updateDebugCryptoPanel();
    hideBanner();
  }

  async function handleAvatarUpload(file) {
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = async () => {
        const canvas = document.createElement("canvas");
        canvas.width = 128;
        canvas.height = 128;
        const ctx = canvas.getContext("2d");
        const size = Math.min(img.width, img.height);
        const sx = (img.width - size) / 2;
        const sy = (img.height - size) / 2;
        ctx.drawImage(img, sx, sy, size, size, 0, 0, 128, 128);
        const dataUrl = canvas.toDataURL("image/jpeg", 0.8);
        try {
          const res = await fetch(`${state.backendUrl}/api/profile/avatar`, {
            method: "PUT",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
            body: JSON.stringify({ avatar: dataUrl }),
          });
          if (!res.ok) throw new Error("Failed to save profile picture");
          state.avatar = dataUrl;
          setAvatarElement(drawerAvatar, state.username, dataUrl);
          showBanner("Profile picture updated!", "success");
        } catch (err) {
          showBanner(err.message, "error");
        }
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  }

  async function handleChangePassword(e) {
    e.preventDefault();
    const currentPassword = currentPwInput.value;
    const newPassword = newPwInput.value;
    if (!currentPassword || newPassword.length < 4) {
      return showBanner("Enter current password and a new password (min 4 chars).", "error");
    }
    try {
      const wrapped = await wrapPrivateKey(state.keyPair.privateKey, newPassword);
      const res = await fetch(`${state.backendUrl}/api/profile/change-password`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({
          current_password: currentPassword,
          new_password: newPassword,
          ...wrapped,
        }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.detail || "Password change failed");
      }
      currentPwInput.value = "";
      newPwInput.value = "";
      closeDrawer();
      showBanner("Password updated and encrypted key backup re-wrapped!", "success");
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  // ---------- Search & Messaging ----------

  async function searchUsers() {
    if (!state.token) return;
    const q = userSearchInput.value.trim();
    try {
      const res = await fetch(`${state.backendUrl}/api/users/search?q=${encodeURIComponent(q)}`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) throw new Error(`Search failed (${res.status})`);
      const data = await res.json();
      renderUserResults(data.users || []);
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  let wsPingTimer = null;
  let wsReconnectTimer = null;
  let wsReconnectDelay = 2000;

  function connectWebSocket(backendUrl, username, token) {
    clearInterval(wsPingTimer);
    clearTimeout(wsReconnectTimer);
    if (state.ws) {
      state.ws.onclose = null;
      state.ws.close();
    }
    const ws = new WebSocket(buildWsUrl(backendUrl, username, token));
    state.ws = ws;

    ws.onopen = () => {
      wsReconnectDelay = 2000;
      wsStatusBadge.textContent = `Online: ${state.username}`;
      wsStatusBadge.className = "clay-pill pill-online";
      wsPingTimer = setInterval(() => {
        if (ws.readyState === WebSocket.OPEN) {
          ws.send(JSON.stringify({ type: "ping" }));
        }
      }, 25000);
    };

    ws.onmessage = async (event) => {
      let msg;
      try { msg = JSON.parse(event.data); } catch { return; }
      if (msg.type === "pong") return;

      if (msg.type === "ack") {
        // Update local temporary message id with real SQLite id
        const pending = messagesList.querySelector('[data-msg-id^="local_"]');
        if (pending && msg.id) {
          pending.dataset.msgId = String(msg.id);
          const btns = pending.querySelectorAll(".msg-action-btn");
          if (btns.length === 2) {
            const bubble = pending.querySelector(".msg-bubble");
            btns[0].onclick = () => startEditingMessage(msg.id, bubble.textContent);
            btns[1].onclick = () => deleteMessageById(msg.id);
          }
        }
        appendDebugLog("WS Ack", { id: msg.id, iv: msg.iv });
        return;
      }

      if (msg.type === "message_deleted") {
        const row = messagesList.querySelector(`[data-msg-id="${msg.id}"]`);
        if (row) row.remove();
        return;
      }

      if (msg.type === "message_edited") {
        if (msg.sender === state.recipient && state.sharedSecretKey) {
          const row = messagesList.querySelector(`[data-msg-id="${msg.id}"]`);
          if (row) {
            try {
              const plain = await decryptCiphertext(state.sharedSecretKey, msg.ciphertext, msg.iv);
              row.querySelector(".msg-bubble").textContent = plain;
              const meta = row.querySelector(".msg-meta");
              if (!meta.textContent.includes("edited")) meta.textContent += " · edited";
            } catch {}
          }
        }
        return;
      }

      if (msg.type === "message") {
        appendDebugLog("WS Received", msg);
        if (msg.sender !== state.recipient) {
          maybeNotify(msg.sender, "Sent you an encrypted message");
          showBanner(`New message from '${msg.sender}'.`, "info");
          return;
        }
        if (!state.sharedSecretKey) return;
        try {
          const plaintext = await decryptCiphertext(state.sharedSecretKey, msg.ciphertext, msg.iv);
          maybeNotify(msg.sender, parseMediaPayload(plaintext) ? "Sent an attachment" : plaintext);
          if (msg.is_media || parseMediaPayload(plaintext)) {
            const pair = [state.username, state.recipient].sort().join("::");
            await saveCachedMedia(pair, msg.id, msg.sender, plaintext, msg.timestamp);
            ackMediaDelivered(msg.id);
          }
          appendMessageBubble({
            id: msg.id,
            sender: msg.sender,
            text: plaintext,
            timestamp: msg.timestamp,
            edited: msg.edited,
          });
        } catch {
          appendMessageBubble({
            id: msg.id,
            sender: msg.sender,
            text: "[Unable to decrypt — key mismatch]",
            timestamp: msg.timestamp,
            isError: true,
          });
        }
      }
    };

    ws.onclose = () => {
      clearInterval(wsPingTimer);
      if (state.ws === ws && state.token) {
        wsStatusBadge.textContent = "Reconnecting...";
        wsStatusBadge.className = "clay-pill pill-offline";
        const delay = wsReconnectDelay;
        wsReconnectDelay = Math.min(wsReconnectDelay * 2, 10000);
        wsReconnectTimer = setTimeout(() => {
          if (state.token && state.username) {
            connectWebSocket(state.backendUrl, state.username, state.token);
          }
        }, delay);
      }
    };
  }

  async function selectRecipientAndLoadChat(recipient) {
    hideBanner();
    cancelEditing();
    try {
      const keyRes = await fetch(`${state.backendUrl}/api/users/${encodeURIComponent(recipient)}/public-key`);
      if (!keyRes.ok) throw new Error(`Could not find user '${recipient}'`);
      const keyData = await keyRes.json();

      state.recipient = keyData.username;
      state.recipientAvatar = keyData.avatar || "";
      state.recipientFingerprint = await computeFingerprint(keyData.public_key);
      state.sharedSecretKey = await deriveSharedAesKey(state.keyPair.privateKey, keyData.public_key);

      activePeerLabel.textContent = state.recipient;
      peerSubStatus.textContent = `Key: ${state.recipientFingerprint.slice(0, 19)}...`;
      setAvatarElement(peerHeaderAvatar, state.recipient, state.recipientAvatar);
      attachBtn.disabled = false;
      messageInput.disabled = false;
      sendBtn.disabled = false;
      updateDebugCryptoPanel();
      await searchUsers();

      const histRes = await fetch(
        `${state.backendUrl}/api/messages/${encodeURIComponent(state.username)}/${encodeURIComponent(state.recipient)}`,
        { headers: { Authorization: `Bearer ${state.token}` } }
      );
      const histData = await histRes.json();
      const serverMessages = histData.messages || [];
      const pair = [state.username, state.recipient].sort().join("::");
      const cachedMedia = await loadCachedMediaForPair(pair);
      const seenIds = new Set(serverMessages.map((m) => String(m.id)));
      const mergedItems = [];

      for (const item of serverMessages) {
        try {
          const plaintext = await decryptCiphertext(state.sharedSecretKey, item.ciphertext, item.iv);
          if ((item.is_media || parseMediaPayload(plaintext)) && item.sender !== state.username) {
            await saveCachedMedia(pair, item.id, item.sender, plaintext, item.timestamp);
            ackMediaDelivered(item.id);
          }
          mergedItems.push({
            id: item.id,
            sender: item.sender,
            text: plaintext,
            timestamp: item.timestamp,
            edited: item.edited,
          });
        } catch {
          mergedItems.push({
            id: item.id,
            sender: item.sender,
            text: "[Unable to decrypt — key mismatch]",
            timestamp: item.timestamp,
            isError: true,
          });
        }
      }

      for (const cached of cachedMedia) {
        if (!seenIds.has(String(cached.id))) {
          mergedItems.push({
            id: cached.id,
            sender: cached.sender,
            text: cached.text,
            timestamp: cached.timestamp,
          });
        }
      }

      mergedItems.sort((a, b) => (a.timestamp || "").localeCompare(b.timestamp || ""));
      clearMessages(mergedItems.length === 0 ? `No messages with ${state.recipient} yet. Say hello!` : "");
      for (const m of mergedItems) {
        appendMessageBubble(m);
      }
      messageInput.focus();
    } catch (err) {
      showBanner(err.message || "Failed to load conversation.", "error");
    }
  }

  async function handleSendMessage(event) {
    event.preventDefault();
    const plaintext = messageInput.value.trim();
    if (!plaintext || !state.sharedSecretKey || !state.recipient) return;

    if (state.editingMessageId) {
      const editId = state.editingMessageId;
      try {
        const { ciphertext, iv } = await encryptPlaintext(state.sharedSecretKey, plaintext);
        const res = await fetch(`${state.backendUrl}/api/messages/${editId}`, {
          method: "PUT",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ ciphertext, iv }),
        });
        if (!res.ok) throw new Error("Failed to edit message");
        const row = messagesList.querySelector(`[data-msg-id="${editId}"]`);
        if (row) {
          row.querySelector(".msg-bubble").textContent = plaintext;
          const meta = row.querySelector(".msg-meta");
          if (!meta.textContent.includes("edited")) meta.textContent += " · edited";
        }
        cancelEditing();
      } catch (err) {
        showBanner(err.message, "error");
      }
      return;
    }

    if (!state.ws || state.ws.readyState !== WebSocket.OPEN) {
      return showBanner("WebSocket is not connected.", "error");
    }
    try {
      const { ciphertext, iv } = await encryptPlaintext(state.sharedSecretKey, plaintext);
      const wirePayload = { sender: state.username, recipient: state.recipient, ciphertext, iv };
      state.ws.send(JSON.stringify(wirePayload));
      appendDebugLog("WS Sent", wirePayload);

      appendMessageBubble({
        id: `local_${Date.now()}`,
        sender: state.username,
        text: plaintext,
        timestamp: new Date().toISOString().slice(0, 19),
      });
      messageInput.value = "";
      messageInput.focus();
    } catch (err) {
      showBanner(`Encryption failed: ${err.message}`, "error");
    }
  }

  // ---------- Events ----------

  authForm.addEventListener("submit", (e) => { e.preventDefault(); authenticate("login"); });
  registerBtn.addEventListener("click", () => authenticate("register"));
  logoutBtn.addEventListener("click", logout);
  userSearchInput.addEventListener("input", () => {
    clearTimeout(state.searchTimer);
    state.searchTimer = setTimeout(searchUsers, 200);
  });
  refreshUsersBtn.addEventListener("click", searchUsers);
  async function readAndCompressImage(file) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onerror = () => reject(new Error("Failed to read image"));
      reader.onload = () => {
        const img = new Image();
        img.onerror = () => reject(new Error("Invalid image"));
        img.onload = () => {
          const maxDim = 1280;
          let w = img.width;
          let h = img.height;
          if (w > maxDim || h > maxDim) {
            if (w > h) { h = Math.round((h * maxDim) / w); w = maxDim; }
            else { w = Math.round((w * maxDim) / h); h = maxDim; }
          }
          const canvas = document.createElement("canvas");
          canvas.width = w;
          canvas.height = h;
          canvas.getContext("2d").drawImage(img, 0, 0, w, h);
          const dataUrl = canvas.toDataURL("image/jpeg", 0.82);
          resolve(dataUrl.split(",")[1]);
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });
  }

  async function handleAttachmentSelected(file) {
    if (!file || !state.sharedSecretKey || !state.recipient) return;
    if (!state.ws || state.ws.readyState !== WebSocket.OPEN) {
      return showBanner("WebSocket is not connected.", "error");
    }
    const maxBytes = 5 * 1024 * 1024;
    if (file.size > maxBytes) {
      return showBanner("File too large (max 5 MB).", "error");
    }

    try {
      const isImage = file.type.startsWith("image/");
      let base64Data;
      let mime = file.type || "application/octet-stream";

      if (isImage) {
        base64Data = await readAndCompressImage(file);
        mime = "image/jpeg";
      } else {
        const buf = await file.arrayBuffer();
        base64Data = arrayBufferToBase64(buf);
      }

      const envelope = JSON.stringify({
        __safemess__: "media",
        kind: isImage ? "image" : "file",
        name: file.name,
        mime,
        size: file.size,
        data: base64Data,
      });

      const { ciphertext, iv } = await encryptPlaintext(state.sharedSecretKey, envelope);
      const wirePayload = { sender: state.username, recipient: state.recipient, ciphertext, iv, is_media: true };
      state.ws.send(JSON.stringify(wirePayload));
      const pair = [state.username, state.recipient].sort().join("::");
      const localTs = new Date().toISOString().slice(0, 19);
      await saveCachedMedia(pair, `local_${Date.now()}`, state.username, envelope, localTs);
      appendDebugLog(`WS Sent Encrypted ${isImage ? "Photo" : "Document"}`, {
        name: file.name,
        iv,
        ciphertextBytes: ciphertext.length,
      });

      appendMessageBubble({
        id: `local_${Date.now()}`,
        sender: state.username,
        text: envelope,
        timestamp: new Date().toISOString().slice(0, 19),
      });
    } catch (err) {
      showBanner(`Failed to send attachment: ${err.message}`, "error");
    } finally {
      attachmentInput.value = "";
    }
  }

  messageForm.addEventListener("submit", handleSendMessage);
  attachBtn.addEventListener("click", () => attachmentInput.click());
  attachmentInput.addEventListener("change", (e) => handleAttachmentSelected(e.target.files[0]));
  cancelEditBtn.addEventListener("click", cancelEditing);

  openDrawerBtn.addEventListener("click", openDrawer);
  closeDrawerBtn.addEventListener("click", closeDrawer);
  drawerBackdrop.addEventListener("click", closeDrawer);
  drawerFindPeopleBtn.addEventListener("click", () => { closeDrawer(); userSearchInput.focus(); });
  changeAvatarBtn.addEventListener("click", () => avatarFileInput.click());
  avatarFileInput.addEventListener("change", (e) => handleAvatarUpload(e.target.files[0]));
  changePasswordForm.addEventListener("submit", handleChangePassword);

  notificationsToggle.addEventListener("change", async () => {
    if (notificationsToggle.checked && "Notification" in window && Notification.permission === "default") {
      await Notification.requestPermission();
    }
    state.notificationsEnabled = notificationsToggle.checked;
    localStorage.setItem("safemess_notifications", String(state.notificationsEnabled));
  });

  themeToggleBtn.addEventListener("click", () => applyTheme(!document.body.classList.contains("dark")));
  darkModeToggle.addEventListener("change", () => applyTheme(darkModeToggle.checked));
  toggleDiagnosticsBtn.addEventListener("click", () => {
    debugPanelSection.classList.toggle("hidden");
    closeDrawer();
  });

  shareLinkBtn.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(window.location.origin);
      showBanner(`Invite link copied: ${window.location.origin}`, "success");
    } catch {
      showBanner(`Share this link: ${window.location.origin}`, "info");
    }
    closeDrawer();
  });

  copyGeminiLogsBtn.addEventListener("click", async () => {
    const bundle = { origin: window.location.origin, username: state.username, recentEvents: state.debugEntries.slice(0, 20) };
    await navigator.clipboard.writeText(JSON.stringify(bundle, null, 2)).catch(() => {});
    showBanner("Diagnostic logs copied for Gemini.", "success");
  });
  clearDebugLogBtn.addEventListener("click", () => {
    state.debugEntries = [];
    debugPayloadLog.textContent = "Log cleared.";
  });

  async function restoreSavedSession() {
    const raw = localStorage.getItem("safemess_session");
    if (!raw) return;
    let saved;
    try { saved = JSON.parse(raw); } catch { return; }
    if (!saved || !saved.username || !saved.token) return;

    try {
      const storedKeys = await loadStoredKeyPair(saved.username);
      if (!storedKeys || !storedKeys.privateKey || !storedKeys.publicKey) {
        localStorage.removeItem("safemess_session");
        return;
      }
      const res = await fetch(`${state.backendUrl}/api/auth/me`, {
        headers: { Authorization: `Bearer ${saved.token}` },
      });
      if (!res.ok) {
        localStorage.removeItem("safemess_session");
        return;
      }
      const me = await res.json();
      state.username = me.username;
      state.avatar = me.avatar || "";
      state.token = saved.token;
      state.keyPair = { privateKey: storedKeys.privateKey, publicKey: storedKeys.publicKey };
      state.publicKeyBase64 = storedKeys.publicKeyBase64;
      state.publicKeyFingerprint = await computeFingerprint(storedKeys.publicKeyBase64);

      setAuthenticatedUI(true);
      updateDebugCryptoPanel();
      connectWebSocket(state.backendUrl, state.username, state.token);
      await searchUsers();
    } catch {
      // Keep session if offline/network error; user can retry
    }
  }

  restoreSavedSession();
})();
