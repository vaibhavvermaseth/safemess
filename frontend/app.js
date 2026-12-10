(() => {
  "use strict";

  const DB_NAME = "safeMessKeysDB";
  const DB_VERSION = 3;
  const STORE_NAME = "keypairs";
  const MEDIA_STORE = "media_cache";
  const CHAT_STORE = "chat_cache";
  const QUICK_REACTIONS = ["👍", "🎯", "👀", "✓", "⚡"];

  function detectBackendUrl() {
    if (window.location.port === "5500") {
      return `${window.location.protocol}//${window.location.hostname}:8000`;
    }
    return window.location.origin;
  }

  const state = {
    username: "",
    handle: "",
    displayName: "",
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
    replyingTo: null,
    messages: [],
    allUsers: [],
    sidebarFilter: "all",
    threadSearchQuery: "",
    typingTimer: null,
    peerTypingTimer: null,
    notificationsEnabled: localStorage.getItem("safemess_notifications") === "true",
    transportMode: "primary",
    fallbackConfig: null,
    supabaseWs: null,
    supabaseHeartbeatTimer: null,
    supabaseReconnectTimer: null,
    instaboxProbeTimer: null,
    pendingGoogleFlow: null,
  };

  // DOM
  const authView = document.getElementById("authView");
  const authBanner = document.getElementById("authBanner");
  const workspaceView = document.getElementById("workspaceView");
  const authForm = document.getElementById("authForm");
  const usernameInput = document.getElementById("usernameInput");
  const usernameAvailHint = document.getElementById("usernameAvailHint");
  const passwordInput = document.getElementById("passwordInput");
  const registerBtn = document.getElementById("registerBtn");

  const railAvatarBtn = document.getElementById("railAvatarBtn");
  const railAvatarText = document.getElementById("railAvatarText");
  const openPaletteBtn = document.getElementById("openPaletteBtn");
  const openSettingsBtn = document.getElementById("openSettingsBtn");
  const themeToggleBtn = document.getElementById("themeToggleBtn");

  const sidebarPane = document.getElementById("sidebarPane");
  const myHandleChip = document.getElementById("myHandleChip");
  const addHandleInput = document.getElementById("addHandleInput");
  const addHandleBtn = document.getElementById("addHandleBtn");
  const userSearchInput = document.getElementById("userSearchInput");
  const refreshUsersBtn = document.getElementById("refreshUsersBtn");
  const userResultsList = document.getElementById("userResultsList");
  const wsDot = document.getElementById("wsDot");
  const wsStatusBadge = document.getElementById("wsStatusBadge");

  const mobileBackBtn = document.getElementById("mobileBackBtn");
  const peerStatusDot = document.getElementById("peerStatusDot");
  const activePeerLabel = document.getElementById("activePeerLabel");
  const peerSubStatus = document.getElementById("peerSubStatus");
  const sharedSecretPill = document.getElementById("sharedSecretPill");
  const toggleThreadSearchBtn = document.getElementById("toggleThreadSearchBtn");
  const toggleDrawerBtn = document.getElementById("toggleDrawerBtn");
  const statusBanner = document.getElementById("statusBanner");
  const threadSearchBar = document.getElementById("threadSearchBar");
  const threadSearchInput = document.getElementById("threadSearchInput");
  const threadMatchCount = document.getElementById("threadMatchCount");
  const closeThreadSearchBtn = document.getElementById("closeThreadSearchBtn");
  const messagesList = document.getElementById("messagesList");

  const replyBar = document.getElementById("replyBar");
  const replyBarAuthor = document.getElementById("replyBarAuthor");
  const replyBarText = document.getElementById("replyBarText");
  const cancelReplyBtn = document.getElementById("cancelReplyBtn");
  const editingBar = document.getElementById("editingBar");
  const cancelEditBtn = document.getElementById("cancelEditBtn");
  const formattingBar = document.getElementById("formattingBar");
  const toggleFormatBtn = document.getElementById("toggleFormatBtn");
  const insertCodeBlockBtn = document.getElementById("insertCodeBlockBtn");
  const messageForm = document.getElementById("messageForm");
  const attachmentInput = document.getElementById("attachmentInput");
  const attachBtn = document.getElementById("attachBtn");
  const messageInput = document.getElementById("messageInput");
  const sendBtn = document.getElementById("sendBtn");

  const rightDrawer = document.getElementById("rightDrawer");
  const closeRightDrawerBtn = document.getElementById("closeRightDrawerBtn");
  const drawerPeerAvatar = document.getElementById("drawerPeerAvatar");
  const drawerPeerName = document.getElementById("drawerPeerName");
  const drawerPeerFp = document.getElementById("drawerPeerFp");
  const pinnedCountEl = document.getElementById("pinnedCountEl");
  const pinnedListEl = document.getElementById("pinnedListEl");
  const sharedFilesCountEl = document.getElementById("sharedFilesCountEl");
  const sharedFilesListEl = document.getElementById("sharedFilesListEl");
  const myFingerprintEl = document.getElementById("myFingerprintEl");
  const peerFingerprintEl = document.getElementById("peerFingerprintEl");
  const derivedSecretStatusEl = document.getElementById("derivedSecretStatusEl");
  const notificationsToggle = document.getElementById("notificationsToggle");
  const darkModeToggle = document.getElementById("darkModeToggle");
  const blockPeerBtn = document.getElementById("blockPeerBtn");
  const reportPeerBtn = document.getElementById("reportPeerBtn");

  const settingsBackdrop = document.getElementById("settingsBackdrop");
  const closeSettingsBtn = document.getElementById("closeSettingsBtn");
  const settingsUsername = document.getElementById("settingsUsername");
  const avatarFileInput = document.getElementById("avatarFileInput");
  const changeAvatarBtn = document.getElementById("changeAvatarBtn");
  const shareLinkBtn = document.getElementById("shareLinkBtn");
  const handleProfileForm = document.getElementById("handleProfileForm");
  const handleEditInput = document.getElementById("handleEditInput");
  const handleEditHint = document.getElementById("handleEditHint");
  const blockedUsersList = document.getElementById("blockedUsersList");
  const displayNameEditInput = document.getElementById("displayNameEditInput");
  const changePasswordForm = document.getElementById("changePasswordForm");
  const currentPwInput = document.getElementById("currentPwInput");
  const newPwInput = document.getElementById("newPwInput");
  const logoutAllBtn = document.getElementById("logoutAllBtn");
  const logoutBtn = document.getElementById("logoutBtn");
  const deleteAccountForm = document.getElementById("deleteAccountForm");
  const deletePwInput = document.getElementById("deletePwInput");
  const googleLinkSection = document.getElementById("googleLinkSection");
  const googleLinkStatus = document.getElementById("googleLinkStatus");
  const googleLinkActionBtn = document.getElementById("googleLinkActionBtn");
  const googleFlowBackdrop = document.getElementById("googleFlowBackdrop");
  const closeGoogleFlowBtn = document.getElementById("closeGoogleFlowBtn");
  const googleFlowTitle = document.getElementById("googleFlowTitle");
  const googleFlowHint = document.getElementById("googleFlowHint");
  const googleFlowForm = document.getElementById("googleFlowForm");
  const googleFlowUsernameWrap = document.getElementById("googleFlowUsernameWrap");
  const googleFlowUsername = document.getElementById("googleFlowUsername");
  const googleUsernameHint = document.getElementById("googleUsernameHint");
  const googleFlowPassword = document.getElementById("googleFlowPassword");
  const googleFlowSubmitBtn = document.getElementById("googleFlowSubmitBtn");

  const paletteBackdrop = document.getElementById("paletteBackdrop");
  const paletteInput = document.getElementById("paletteInput");
  const paletteResults = document.getElementById("paletteResults");

  const msgInfoBackdrop = document.getElementById("msgInfoBackdrop");
  const closeMsgInfoBtn = document.getElementById("closeMsgInfoBtn");
  const msgInfoBody = document.getElementById("msgInfoBody");

  const msgSheetBackdrop = document.getElementById("msgSheetBackdrop");
  const msgSheetReactions = document.getElementById("msgSheetReactions");
  const msgSheetActions = document.getElementById("msgSheetActions");

  const toastEl = document.getElementById("toastEl");
  const toastText = document.getElementById("toastText");

  let toastTimer = null;
  function showToast(msg) {
    toastText.textContent = msg;
    toastEl.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toastEl.classList.add("hidden"), 2400);
  }

  let bannerSwipeBound = new WeakSet();
  function attachBannerGestures(banner) {
    if (!banner || bannerSwipeBound.has(banner)) return;
    bannerSwipeBound.add(banner);
    let startX = null;
    let deltaX = 0;
    banner.addEventListener("pointerdown", (e) => {
      if (e.target && e.target.closest(".inline-banner-close")) return;
      startX = e.clientX;
      deltaX = 0;
      banner.style.transition = "none";
      try { banner.setPointerCapture(e.pointerId); } catch {}
    });
    banner.addEventListener("pointermove", (e) => {
      if (startX === null) return;
      deltaX = e.clientX - startX;
      banner.style.transform = `translateX(${deltaX}px)`;
      banner.style.opacity = String(Math.max(0.15, 1 - Math.abs(deltaX) / 180));
    });
    const finishSwipe = () => {
      if (startX === null) return;
      startX = null;
      banner.style.transition = "";
      if (Math.abs(deltaX) > 70) {
        const dir = deltaX >= 0 ? 1 : -1;
        banner.style.transform = `translateX(${dir * 260}px)`;
        banner.style.opacity = "0";
        setTimeout(() => {
          banner.className = "inline-banner hidden";
          banner.style.transform = "";
          banner.style.opacity = "";
        }, 140);
      } else {
        banner.style.transform = "";
        banner.style.opacity = "";
      }
      deltaX = 0;
    };
    banner.addEventListener("pointerup", finishSwipe);
    banner.addEventListener("pointercancel", finishSwipe);
  }

  let bannerAutoTimer = null;
  function showBanner(message, type = "info") {
    const target = workspaceView.classList.contains("hidden") ? authBanner : statusBanner;
    attachBannerGestures(target);
    clearTimeout(bannerAutoTimer);
    target.innerHTML = "";
    target.style.transform = "";
    target.style.opacity = "";

    const msgSpan = document.createElement("span");
    msgSpan.className = "inline-banner-text";
    msgSpan.textContent = message;

    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.className = "inline-banner-close";
    closeBtn.setAttribute("aria-label", "Dismiss message");
    closeBtn.title = "Dismiss";
    closeBtn.textContent = "✕";
    closeBtn.addEventListener("click", () => hideBanner());

    target.append(msgSpan, closeBtn);
    target.className = `inline-banner ${type}`;
    if (type === "success") {
      bannerAutoTimer = setTimeout(() => hideBanner(), 3000);
    }
  }

  function hideBanner() {
    clearTimeout(bannerAutoTimer);
    for (const el of [statusBanner, authBanner]) {
      el.className = "inline-banner hidden";
      el.style.transform = "";
      el.style.opacity = "";
    }
  }

  function setSqAvatar(el, username, avatarDataUrl) {
    el.innerHTML = "";
    if (avatarDataUrl) {
      const img = document.createElement("img");
      img.src = avatarDataUrl;
      img.alt = username || "avatar";
      el.appendChild(img);
    } else {
      el.textContent = (username || "?").slice(0, 2).toUpperCase();
    }
  }

  function applyTheme(dark) {
    document.body.classList.toggle("dark", dark);
    themeToggleBtn.textContent = dark ? "☀️" : "🌙";
    darkModeToggle.checked = dark;
    localStorage.setItem("safemess_theme", dark ? "dark" : "light");
  }

  const savedTheme = localStorage.getItem("safemess_theme");
  const prefersDark = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
  applyTheme(savedTheme ? savedTheme === "dark" : prefersDark);
  notificationsToggle.checked = state.notificationsEnabled;

  function normalizeHandle(raw) {
    return String(raw || "").trim().replace(/^@+/, "").toLowerCase();
  }

  function isValidHandle(handle) {
    return /^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$/.test(handle) && !handle.includes("..");
  }

  function sanitizeBase64Payload(b64) {
    const clean = String(b64 || "").replace(/\s+/g, "");
    return /^[A-Za-z0-9+/=]+$/.test(clean) ? clean : "";
  }

  function safeImageDataUrl(mime, b64) {
    const allowed = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif"]);
    const safeMime = allowed.has(String(mime || "").toLowerCase()) ? String(mime).toLowerCase() : "image/jpeg";
    const cleanB64 = sanitizeBase64Payload(b64);
    return cleanB64 ? `data:${safeMime};base64,${cleanB64}` : "";
  }

  function safeAttachmentDataUrl(mime, b64) {
    const m = String(mime || "").toLowerCase().trim();
    const unsafe = m.includes("html") || m.includes("svg") || m.includes("javascript") || m.includes("xml");
    const safeMime = (!m || unsafe) ? "application/octet-stream" : (/^[a-z0-9.+-]+\/[a-z0-9.+-]+$/.test(m) ? m : "application/octet-stream");
    const cleanB64 = sanitizeBase64Payload(b64);
    return cleanB64 ? `data:${safeMime};base64,${cleanB64}` : "";
  }

  function safeDownloadName(name, fallback = "download") {
    const base = String(name || "").split(/[\\/]/).pop() || fallback;
    const cleaned = base.replace(/[^A-Za-z0-9._-]/g, "_").replace(/^\.+/, "");
    return cleaned || fallback;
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
    for (let i = 0; i < bytes.byteLength; i += 1) binary += String.fromCharCode(bytes[i]);
    return btoa(binary);
  }

  function base64ToUint8Array(base64) {
    const binary = atob(base64);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
    return bytes;
  }

  async function computeFingerprint(spkiBase64) {
    const raw = base64ToUint8Array(spkiBase64);
    const digest = await window.crypto.subtle.digest("SHA-256", raw);
    const hex = Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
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
        if (!db.objectStoreNames.contains(CHAT_STORE)) {
          db.createObjectStore(CHAT_STORE, { keyPath: "pair" });
        }
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  async function saveChatCache(pair, payload) {
    const db = await openKeyDb();
    return new Promise((resolve) => {
      const tx = db.transaction(CHAT_STORE, "readwrite");
      tx.objectStore(CHAT_STORE).put({ pair, ...payload, updatedAt: Date.now() });
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    });
  }

  async function loadChatCache(pair) {
    const db = await openKeyDb();
    return new Promise((resolve) => {
      const tx = db.transaction(CHAT_STORE, "readonly");
      const req = tx.objectStore(CHAT_STORE).get(pair);
      req.onsuccess = () => resolve(req.result || null);
      req.onerror = () => resolve(null);
    });
  }

  async function saveCachedMedia(pair, msgId, sender, text, timestamp) {
    const db = await openKeyDb();
    return new Promise((resolve) => {
      const tx = db.transaction(MEDIA_STORE, "readwrite");
      tx.objectStore(MEDIA_STORE).put({
        cacheKey: `${pair}::${msgId || timestamp}`,
        pair,
        id: msgId,
        sender,
        text,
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
      const index = tx.objectStore(MEDIA_STORE).index("pair");
      const req = index.getAll(pair);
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

  async function deleteStoredKeyPair(username) {
    try {
      const db = await openKeyDb();
      return await new Promise((resolve) => {
        const tx = db.transaction(STORE_NAME, "readwrite");
        tx.objectStore(STORE_NAME).delete(username);
        tx.oncomplete = () => resolve();
        tx.onerror = () => resolve();
      });
    } catch {}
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
    const encrypted = await window.crypto.subtle.encrypt({ name: "AES-GCM", iv }, wrappingKey, pkcs8Bytes);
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
      settingsUsername.textContent = state.handle ? `@${state.handle}` : `@${state.username}`;
      myHandleChip.textContent = state.handle ? `@${state.handle}` : `@${state.username}`;
      if (handleEditInput) handleEditInput.value = state.handle || state.username || "";
      if (displayNameEditInput) displayNameEditInput.value = state.displayName || "";
      setSqAvatar(railAvatarText, state.username, state.avatar);
      wsStatusBadge.textContent = state.handle ? `@${state.handle}` : state.username;
      wsDot.style.background = "var(--accent)";
    } else {
      authView.classList.remove("hidden");
      workspaceView.classList.add("hidden");
      settingsBackdrop.classList.add("hidden");
      myHandleChip.textContent = "@—";
      if (handleEditInput) handleEditInput.value = "";
      if (displayNameEditInput) displayNameEditInput.value = "";
      wsStatusBadge.textContent = "Offline";
      wsDot.style.background = "var(--danger)";
    }
  }

  function updateDebugCryptoPanel() {
    myFingerprintEl.textContent = state.publicKeyFingerprint || "—";
    peerFingerprintEl.textContent = state.recipientFingerprint || "—";
    if (state.sharedSecretKey) {
      derivedSecretStatusEl.textContent = `Active (${state.recipient})`;
      sharedSecretPill.classList.add("verified");
    } else {
      derivedSecretStatusEl.textContent = "Not derived";
      sharedSecretPill.classList.remove("verified");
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

  function previewTextFor(msg) {
    if (!msg) return "";
    if (msg.isError) return msg.text;
    const media = parseMediaPayload(msg.text);
    if (media) return media.kind === "image" ? "📷 Photo" : `📄 ${media.name || "Document"}`;
    return msg.text;
  }

  function formatDateHeading(ts) {
    if (!ts) return "Today";
    const dayStr = ts.slice(0, 10);
    const today = new Date().toISOString().slice(0, 10);
    if (dayStr === today) return "Today";
    const yest = new Date(Date.now() - 86400000).toISOString().slice(0, 10);
    if (dayStr === yest) return "Yesterday";
    return dayStr;
  }

  function renderFormattedBody(container, rawText, msgId) {
    const fenceRegex = /```(\w+)?\n([\s\S]*?)```/g;
    let lastIndex = 0;
    let match;
    const appendInline = (segment) => {
      const parts = segment.split(/(`[^`]+`)/g);
      for (const part of parts) {
        if (part.startsWith("`") && part.endsWith("`") && part.length > 2) {
          const code = document.createElement("code");
          code.className = "inline-code";
          code.textContent = part.slice(1, -1);
          container.appendChild(code);
        } else if (part) {
          container.appendChild(document.createTextNode(part));
        }
      }
    };

    while ((match = fenceRegex.exec(rawText)) !== null) {
      if (match.index > lastIndex) appendInline(rawText.slice(lastIndex, match.index));
      const lang = match[1] || "code";
      const codeStr = match[2].trim();
      const card = document.createElement("div");
      card.className = "code-block-card";
      const head = document.createElement("div");
      head.className = "code-block-head";
      const langSpan = document.createElement("span");
      langSpan.textContent = lang;
      const copyBtn = document.createElement("button");
      copyBtn.type = "button";
      copyBtn.className = "fmt-btn";
      copyBtn.textContent = "Copy";
      copyBtn.addEventListener("click", () => copyMessageText(codeStr));
      head.appendChild(langSpan);
      head.appendChild(copyBtn);
      const pre = document.createElement("pre");
      pre.className = "code-block-pre";
      const codeEl = document.createElement("code");
      codeEl.textContent = codeStr;
      pre.appendChild(codeEl);
      card.appendChild(head);
      card.appendChild(pre);
      container.appendChild(card);
      lastIndex = fenceRegex.lastIndex;
    }
    if (lastIndex < rawText.length) appendInline(rawText.slice(lastIndex));
  }

  function updateRightDrawerLists() {
    const pinnedMsgs = state.messages.filter((m) => m.pinned);
    pinnedCountEl.textContent = String(pinnedMsgs.length);
    pinnedListEl.innerHTML = "";
    if (!pinnedMsgs.length) {
      pinnedListEl.innerHTML = '<p class="muted-small">No pinned messages yet.</p>';
    } else {
      for (const pm of pinnedMsgs) {
        const card = document.createElement("div");
        card.className = "pinned-card";
        card.innerHTML = `
          <div style="display:flex;justify-content:space-between;margin-bottom:2px;">
            <strong></strong>
            <span class="mono-muted"></span>
          </div>
          <div class="truncate-text" style="color:var(--text-sec);"></div>
        `;
        card.querySelector("strong").textContent = pm.sender === state.username ? "You" : pm.sender;
        card.querySelector(".mono-muted").textContent = (pm.timestamp || "").slice(11, 16);
        card.querySelector(".truncate-text").textContent = previewTextFor(pm);
        card.addEventListener("click", () => {
          const el = messagesList.querySelector(`[data-msg-id="${pm.id}"]`);
          if (el) el.scrollIntoView({ behavior: "smooth", block: "center" });
        });
        pinnedListEl.appendChild(card);
      }
    }

    const mediaMsgs = state.messages.filter((m) => !m.isError && parseMediaPayload(m.text));
    sharedFilesCountEl.textContent = String(mediaMsgs.length);
    sharedFilesListEl.innerHTML = "";
    if (!mediaMsgs.length) {
      sharedFilesListEl.innerHTML = '<p class="muted-small">No shared files cached.</p>';
    } else {
      for (const mm of mediaMsgs) {
        const media = parseMediaPayload(mm.text);
        const card = document.createElement("div");
        card.className = "shared-file-card";
        card.innerHTML = `
          <div class="mono-label truncate-text"></div>
          <div class="mono-muted"></div>
        `;
        card.querySelector(".mono-label").textContent = media.name || (media.kind === "image" ? "Photo" : "File");
        card.querySelector(".mono-muted").textContent = formatBytes(media.size || 0);
        card.addEventListener("click", () => {
          const el = messagesList.querySelector(`[data-msg-id="${mm.id}"]`);
          if (el) el.scrollIntoView({ behavior: "smooth", block: "center" });
        });
        sharedFilesListEl.appendChild(card);
      }
    }
  }

  function renderMessages() {
    const q = state.threadSearchQuery.trim().toLowerCase();
    const list = q
      ? state.messages.filter((m) => previewTextFor(m).toLowerCase().includes(q))
      : state.messages;

    threadMatchCount.textContent = `${list.length} match${list.length === 1 ? "" : "es"}`;
    updateRightDrawerLists();

    messagesList.innerHTML = "";
    if (list.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent = q
        ? `No messages matching "${state.threadSearchQuery}".`
        : `No messages with ${state.recipient || "this user"} yet. Say hello!`;
      messagesList.appendChild(empty);
      return;
    }

    const streamInner = document.createElement("div");
    streamInner.className = "stream-inner";

    let lastDate = "";
    let prevMsg = null;
    for (const msg of list) {
      const dateHeading = formatDateHeading(msg.timestamp);
      const showDivider = dateHeading !== lastDate;
      if (showDivider) {
        lastDate = dateHeading;
        const div = document.createElement("div");
        div.className = "date-divider";
        const l1 = document.createElement("div");
        l1.className = "date-divider-line";
        const pill = document.createElement("span");
        pill.className = "date-divider-pill";
        pill.textContent = dateHeading;
        const l2 = document.createElement("div");
        l2.className = "date-divider-line";
        div.append(l1, pill, l2);
        streamInner.appendChild(div);
      }

      const isGrouped = !showDivider && prevMsg && prevMsg.sender === msg.sender && !msg.reply_to_id;
      streamInner.appendChild(buildMessageElement(msg, isGrouped));
      prevMsg = msg;
    }

    messagesList.appendChild(streamInner);
    messagesList.scrollTop = messagesList.scrollHeight;
  }

  function buildMessageElement(msg, isGrouped) {
    const isSent = msg.sender === state.username;
    const media = !msg.isError ? parseMediaPayload(msg.text) : null;
    const numericId = Number(msg.id) > 0 ? Number(msg.id) : null;
    const shortTs = msg.timestamp ? msg.timestamp.replace("T", " ").slice(11, 16) : new Date().toTimeString().slice(0, 5);

    const item = document.createElement("div");
    item.className = `msg-item${isGrouped ? " grouped" : ""}`;
    item.dataset.msgId = String(msg.id);

    // Hover action toolbar (Relay-style)
    if (!msg.isError && numericId) {
      const bar = document.createElement("div");
      bar.className = "msg-hover-bar";
      for (const emoji of QUICK_REACTIONS.slice(0, 3)) {
        const eb = document.createElement("button");
        eb.type = "button";
        eb.className = "hover-btn";
        eb.textContent = emoji;
        eb.title = `React ${emoji}`;
        eb.addEventListener("click", (e) => { e.stopPropagation(); toggleReaction(numericId, emoji); });
        bar.appendChild(eb);
      }
      const sep = document.createElement("span");
      sep.className = "hover-sep";
      bar.appendChild(sep);

      const addBtn = (label, title, fn) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "hover-btn";
        b.textContent = label;
        b.title = title;
        b.addEventListener("click", (e) => { e.stopPropagation(); fn(); });
        bar.appendChild(b);
      };
      addBtn("↩", "Quote reply", () => startReply(msg));
      if (!media) addBtn("⧉", "Copy", () => copyMessageText(msg.text));
      addBtn("📌", msg.pinned ? "Unpin" : "Pin", () => togglePin(numericId));
      addBtn("ⓘ", "Message Info", () => openMsgInfoModal(msg));
      if (isSent && !media) addBtn("✎", "Edit", () => startEditingMessage(numericId, msg.text));
      if (isSent) addBtn("🗑", "Delete", () => deleteMessageById(numericId));
      item.appendChild(bar);
    }

    // Touch-hold + context menu for mobile/desktop
    if (!msg.isError && numericId) {
      let pressTimer = null;
      item.addEventListener("pointerdown", (e) => {
        if (e.button === 2) return;
        pressTimer = setTimeout(() => openMsgSheet(msg), 420);
      });
      const cancelPress = () => { if (pressTimer) { clearTimeout(pressTimer); pressTimer = null; } };
      item.addEventListener("pointerup", cancelPress);
      item.addEventListener("pointermove", cancelPress);
      item.addEventListener("pointercancel", cancelPress);
      item.addEventListener("contextmenu", (e) => { e.preventDefault(); openMsgSheet(msg); });
    }

    const grid = document.createElement("div");
    grid.className = "msg-grid";

    // Left Gutter (Avatar or hover timestamp)
    const gutter = document.createElement("div");
    gutter.className = "msg-gutter";
    if (!isGrouped) {
      const av = document.createElement("div");
      av.className = `msg-avatar${isSent ? " mine" : ""}`;
      av.textContent = (msg.sender || "?").slice(0, 2).toUpperCase();
      gutter.appendChild(av);
    } else {
      const hts = document.createElement("span");
      hts.className = "msg-hover-ts";
      hts.textContent = shortTs;
      gutter.appendChild(hts);
    }
    grid.appendChild(gutter);

    // Right Body Column
    const bodyCol = document.createElement("div");
    bodyCol.className = "msg-body-col";

    if (!isGrouped) {
      const head = document.createElement("div");
      head.className = "msg-header-line";

      const senderEl = document.createElement("span");
      senderEl.className = "msg-sender";
      senderEl.textContent = isSent ? "You" : msg.sender;
      head.appendChild(senderEl);

      const tsEl = document.createElement("span");
      tsEl.className = "msg-ts";
      tsEl.textContent = `${shortTs}${msg.edited ? " · edited" : ""}`;
      head.appendChild(tsEl);

      if (msg.pinned) {
        const pinEl = document.createElement("span");
        pinEl.className = "msg-pin-tag";
        pinEl.textContent = "📌 Pinned";
        head.appendChild(pinEl);
      }

      if (isSent) {
        const tick = document.createElement("span");
        if (msg.seen_at) {
          tick.className = "msg-tick seen";
          tick.textContent = "✓✓";
          tick.title = `Seen: ${msg.seen_at}`;
        } else if (msg.delivered_at) {
          tick.className = "msg-tick";
          tick.textContent = "✓✓";
          tick.title = `Delivered: ${msg.delivered_at}`;
        } else {
          tick.className = "msg-tick";
          tick.textContent = "✓";
          tick.title = "Sent";
        }
        head.appendChild(tick);
      }
      bodyCol.appendChild(head);
    }

    if (msg.reply_to_id) {
      const target = state.messages.find((m) => Number(m.id) === Number(msg.reply_to_id));
      if (target) {
        const quote = document.createElement("div");
        quote.className = "msg-quote";
        const qa = document.createElement("span");
        qa.className = "msg-quote-author";
        qa.textContent = target.sender === state.username ? "You" : target.sender;
        const qt = document.createElement("div");
        qt.className = "msg-quote-text";
        qt.textContent = previewTextFor(target);
        quote.appendChild(qa);
        quote.appendChild(qt);
        bodyCol.appendChild(quote);
      }
    }

    if (media && media.kind === "image") {
      const dataUrl = safeImageDataUrl(media.mime, media.data);
      const img = document.createElement("img");
      if (dataUrl) img.src = dataUrl;
      img.alt = safeDownloadName(media.name, "Photo");
      img.className = "chat-media-img";
      img.addEventListener("click", () => {
        if (!dataUrl) return;
        const a = document.createElement("a");
        a.href = dataUrl;
        a.download = safeDownloadName(media.name, "safemess-photo.jpg");
        a.click();
      });
      bodyCol.appendChild(img);
    } else if (media && media.kind === "file") {
      const dataUrl = safeAttachmentDataUrl(media.mime, media.data);
      const card = document.createElement("div");
      card.className = "attach-card";
      const metaWrap = document.createElement("div");
      metaWrap.className = "min-w-0";
      const titleEl = document.createElement("div");
      titleEl.className = "mono-label truncate-text";
      titleEl.textContent = "📄 " + safeDownloadName(media.name, "Document");
      const sizeEl = document.createElement("div");
      sizeEl.className = "mono-muted";
      sizeEl.textContent = formatBytes(media.size || 0);
      metaWrap.append(titleEl, sizeEl);
      card.appendChild(metaWrap);
      const dl = document.createElement("a");
      dl.className = "btn-secondary";
      dl.style.textDecoration = "none";
      if (dataUrl) dl.href = dataUrl;
      dl.download = safeDownloadName(media.name, "document");
      dl.textContent = "Save";
      card.appendChild(dl);
      bodyCol.appendChild(card);
    } else {
      const txtEl = document.createElement("div");
      txtEl.className = `msg-text${msg.isError ? " decrypt-error" : ""}`;
      if (msg.isError) txtEl.textContent = msg.text;
      else renderFormattedBody(txtEl, msg.text, numericId);
      bodyCol.appendChild(txtEl);
    }

    const reactions = msg.reactions || {};
    const reactionEntries = Object.entries(reactions).filter(([, users]) => Array.isArray(users) && users.length > 0);
    if (reactionEntries.length > 0 && numericId) {
      const reactBar = document.createElement("div");
      reactBar.className = "msg-reactions";
      for (const [emoji, users] of reactionEntries) {
        const pill = document.createElement("button");
        pill.type = "button";
        pill.className = `reaction-pill${users.includes(state.username) ? " active" : ""}`;
        pill.textContent = `${emoji} ${users.length}`;
        pill.addEventListener("click", () => toggleReaction(numericId, emoji));
        reactBar.appendChild(pill);
      }
      bodyCol.appendChild(reactBar);
    }

    grid.appendChild(bodyCol);
    item.appendChild(grid);
    return item;
  }

  function appendMessageBubble(msg) {
    state.messages.push(msg);
    renderMessages();
  }

  function copyMessageText(text) {
    navigator.clipboard.writeText(text).then(() => showToast("Copied to clipboard")).catch(() => {});
  }

  function startReply(msg) {
    cancelEditing();
    state.replyingTo = msg;
    replyBarAuthor.textContent = msg.sender === state.username ? "You" : msg.sender;
    replyBarText.textContent = previewTextFor(msg);
    replyBar.classList.remove("hidden");
    messageInput.focus();
  }

  function cancelReply() {
    state.replyingTo = null;
    replyBar.classList.add("hidden");
  }

  async function toggleReaction(msgId, emoji) {
    if (!msgId) return;
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      state.ws.send(JSON.stringify({ type: "react", id: msgId, emoji }));
      return;
    }
    const res = await fetch(`${state.backendUrl}/api/messages/${msgId}/react`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
      body: JSON.stringify({ emoji }),
    });
    if (res.ok) {
      const data = await res.json();
      state.messages = state.messages.map((m) => (Number(m.id) === msgId ? { ...m, reactions: data.reactions } : m));
      renderMessages();
    }
  }

  async function togglePin(msgId) {
    if (!msgId) return;
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      state.ws.send(JSON.stringify({ type: "pin", id: msgId }));
      showToast("Updated pinned messages");
      return;
    }
    const res = await fetch(`${state.backendUrl}/api/messages/${msgId}/pin`, {
      method: "POST",
      headers: { Authorization: `Bearer ${state.token}` },
    });
    if (res.ok) {
      const data = await res.json();
      state.messages = state.messages.map((m) => (Number(m.id) === msgId ? { ...m, pinned: data.pinned } : m));
      renderMessages();
      showToast("Updated pinned messages");
    }
  }

  async function openMsgInfoModal(msg) {
    let info = {
      sent_at: msg.timestamp || "Just now",
      delivered_at: msg.delivered_at || null,
      seen_at: msg.seen_at || null,
      edited: msg.edited,
      pinned: msg.pinned,
    };
    if (Number(msg.id) > 0) {
      try {
        const res = await fetch(`${state.backendUrl}/api/messages/${msg.id}/info`, {
          headers: { Authorization: `Bearer ${state.token}` },
        });
        if (res.ok) info = await res.json();
      } catch {}
    }
    msgInfoBody.innerHTML = "";
    const rows = [
      ["Encryption", "AES-256-GCM (E2EE)"],
      ["Sent", info.sent_at || "—"],
      ["Delivered (✓✓)", info.delivered_at || "Pending"],
      ["Seen (✓✓)", info.seen_at || "Not seen yet"],
      ["Edited", info.edited ? "Yes" : "No"],
      ["Pinned", info.pinned ? "Yes" : "No"],
    ];
    for (const [k, v] of rows) {
      const row = document.createElement("div");
      row.className = "info-row";
      const kSpan = document.createElement("span");
      kSpan.textContent = k;
      const vSpan = document.createElement("span");
      vSpan.textContent = String(v);
      row.append(kSpan, vSpan);
      msgInfoBody.appendChild(row);
    }
    msgInfoBackdrop.classList.remove("hidden");
  }

  function openMsgSheet(msg) {
    const numericId = Number(msg.id);
    if (!numericId) return;
    const isSent = msg.sender === state.username;
    const media = parseMediaPayload(msg.text);

    msgSheetReactions.innerHTML = "";
    for (const emoji of QUICK_REACTIONS) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "sheet-emoji-btn";
      btn.textContent = emoji;
      btn.addEventListener("click", () => {
        msgSheetBackdrop.classList.add("hidden");
        toggleReaction(numericId, emoji);
      });
      msgSheetReactions.appendChild(btn);
    }

    msgSheetActions.innerHTML = "";
    const addAction = (label, fn, danger = false) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = `sheet-action-btn${danger ? " danger" : ""}`;
      b.textContent = label;
      b.addEventListener("click", () => {
        msgSheetBackdrop.classList.add("hidden");
        fn();
      });
      msgSheetActions.appendChild(b);
    };

    addAction("↩ Quote Reply", () => startReply(msg));
    if (!media) addAction("⧉ Copy Text", () => copyMessageText(msg.text));
    addAction("ⓘ Message Info (Sent / Delivered / Seen)", () => openMsgInfoModal(msg));
    addAction(msg.pinned ? "📌 Unpin Message" : "📌 Pin Message", () => togglePin(numericId));
    if (isSent && !media) addAction("✎ Edit Message", () => startEditingMessage(numericId, msg.text));
    if (isSent) addAction("🗑 Delete Message", () => deleteMessageById(numericId), true);

    msgSheetBackdrop.classList.remove("hidden");
  }

  function startEditingMessage(id, currentText) {
    cancelReply();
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
    sendBtn.textContent = "Send ↑";
  }

  async function deleteMessageById(id) {
    try {
      const res = await fetch(`${state.backendUrl}/api/messages/${id}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) throw new Error("Failed to delete message");
      state.messages = state.messages.filter((m) => Number(m.id) !== Number(id));
      renderMessages();
      showToast("Message deleted");
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  function renderUserResults(users) {
    state.allUsers = users;
    const filtered = state.sidebarFilter === "online" ? users.filter((u) => u.online) : users;
    userResultsList.innerHTML = "";
    if (!filtered.length) {
      const empty = document.createElement("div");
      empty.className = "empty-list";
      empty.textContent = userSearchInput.value.trim() ? "No matching people." : "No other users yet.";
      userResultsList.appendChild(empty);
      return;
    }

    for (const user of filtered) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `user-item${user.username === state.recipient ? " active" : ""}`;

      const left = document.createElement("div");
      left.className = "user-left";
      const av = document.createElement("div");
      av.className = "sq-avatar-sm";
      setSqAvatar(av, user.username, user.avatar);
      const nameSpan = document.createElement("span");
      nameSpan.className = "user-name-txt";
      const h = user.handle || user.username;
      nameSpan.textContent = user.display_name ? `${user.display_name} (@${h})` : `@${h}`;
      left.appendChild(av);
      left.appendChild(nameSpan);

      const dot = document.createElement("span");
      dot.className = `status-dot${user.online ? " online" : ""}`;
      btn.appendChild(left);
      btn.appendChild(dot);
      btn.addEventListener("click", () => selectRecipientAndLoadChat(user.username));
      userResultsList.appendChild(btn);
    }
  }

  // ---------- Auth ----------

  function persistFallbackConfig(cfg) {
    if (cfg && cfg.enabled && cfg.relay_url && cfg.fallback_token) {
      state.fallbackConfig = cfg;
      localStorage.setItem("safemess_fallback", JSON.stringify(cfg));
    }
  }

  function loadStoredFallbackConfig() {
    try {
      const raw = localStorage.getItem("safemess_fallback");
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      return parsed && parsed.enabled && parsed.relay_url && parsed.fallback_token ? parsed : null;
    } catch {
      return null;
    }
  }

  async function finalizeLoginSuccess(data, resolvedKeys, statusLabel) {
    state.username = data.username;
    state.handle = data.handle || data.username;
    state.displayName = data.display_name || "";
    state.avatar = data.avatar || "";
    state.token = data.token;
    state.keyPair = resolvedKeys.keyPair;
    state.publicKeyBase64 = resolvedKeys.publicKeyBase64;
    state.publicKeyFingerprint = await computeFingerprint(resolvedKeys.publicKeyBase64);
    persistFallbackConfig(data.fallback);

    localStorage.setItem("safemess_session", JSON.stringify({
      username: state.username,
      handle: state.handle,
      display_name: state.displayName,
      token: state.token,
    }));
    setAuthenticatedUI(true);
    updateDebugCryptoPanel();
    refreshGoogleLinkStatus();
    connectWebSocket(state.backendUrl, state.username, state.token);
    await searchUsers();
    showToast(statusLabel || `Signed in as ${state.username}`);
  }

  async function refreshGoogleLinkStatus() {
    if (!state.token || !googleLinkSection) return;
    try {
      const res = await fetch(`${state.backendUrl}/api/oauth/google/status`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) {
        googleLinkSection.classList.add("hidden");
        return;
      }
      const data = await res.json();
      if (!data.enabled) {
        googleLinkSection.classList.add("hidden");
        return;
      }
      googleLinkSection.classList.remove("hidden");
      googleLinkSection.dataset.linked = String(Boolean(data.linked));
      googleLinkStatus.textContent = data.linked
        ? "Your Google account is linked for quick sign-in."
        : "Not linked yet. Link your Google account for one-click sign-in.";
      googleLinkActionBtn.textContent = data.linked ? "Unlink Google Account" : "Link Google Account";
    } catch {
      googleLinkSection.classList.add("hidden");
    }
  }

  function openGoogleFlowModal(flowState) {
    state.pendingGoogleFlow = flowState;
    googleFlowPassword.value = "";
    if (flowState.mode === "signup") {
      googleFlowTitle.textContent = "Complete Google Sign-Up";
      googleFlowHint.textContent = "Pick your SafeMess username and an encryption backup password (used to wrap your E2EE private key).";
      googleFlowUsernameWrap.classList.remove("hidden");
      googleFlowUsername.value = flowState.suggestedUsername || "";
      googleFlowSubmitBtn.textContent = "Create Encrypted Account";
    } else {
      googleFlowTitle.textContent = "Unlock Your Encrypted Keys";
      googleFlowHint.textContent = `Signed in via Google as @${flowState.data.username}. Enter your SafeMess encryption backup password to unlock your chats on this device.`;
      googleFlowUsernameWrap.classList.add("hidden");
      googleFlowSubmitBtn.textContent = "Unlock Keys";
    }
    googleFlowBackdrop.classList.remove("hidden");
    (flowState.mode === "signup" ? googleFlowUsername : googleFlowPassword).focus();
  }

  async function googleSignIn(popup) {
    const post = (path, payload) => fetch(state.backendUrl + "/api/oauth/google/" + path, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    const start = await post("start", {});
    const flow = await start.json();
    if (!start.ok) throw new Error(flow.detail || "Could not start Google sign-in.");
    popup.opener = null;
    popup.location.replace(flow.url);

    const expires = Date.now() + 300_000;
    while (Date.now() < expires && !state.token) {
      const result = await post("finish", { ticket: flow.ticket });
      if (result.status === 202) {
        await new Promise((resolve) => setTimeout(resolve, 1500));
        continue;
      }
      const data = await result.json();
      if (result.status === 428 && data.status === "signup_required") {
        return { signupRequired: true, ticket: flow.ticket, suggestedUsername: data.suggested_username || "" };
      }
      if (!result.ok) throw new Error(data.detail || "Google sign-in failed.");
      return { signupRequired: false, data };
    }
    throw new Error("Google sign-in expired or was canceled.");
  }

  async function linkGoogleAuthenticated() {
    if (!state.token) return;
    if (googleLinkSection.dataset.linked === "true") {
      try {
        const res = await fetch(`${state.backendUrl}/api/oauth/google/link`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${state.token}` },
        });
        if (!res.ok) throw new Error("Could not unlink Google");
        showToast("Google account unlinked");
        await refreshGoogleLinkStatus();
      } catch (err) {
        showBanner(err.message, "error");
      }
      return;
    }

    const popup = window.open("about:blank", "_blank");
    if (!popup) return showBanner("Allow pop-ups to link your Google account.", "error");
    googleLinkActionBtn.disabled = true;
    try {
      const startRes = await fetch(`${state.backendUrl}/api/oauth/google/link/start`, {
        method: "POST",
        headers: { Authorization: `Bearer ${state.token}` },
      });
      const flow = await startRes.json();
      if (!startRes.ok) throw new Error(flow.detail || "Could not start Google link");
      popup.opener = null;
      popup.location.replace(flow.url);

      const expires = Date.now() + 300_000;
      while (Date.now() < expires && state.token) {
        const finRes = await fetch(`${state.backendUrl}/api/oauth/google/link/finish`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ ticket: flow.ticket }),
        });
        if (finRes.status === 202) {
          await new Promise((r) => setTimeout(r, 1500));
          continue;
        }
        const finData = await finRes.json();
        if (!finRes.ok) throw new Error(finData.detail || "Could not link Google account");
        showToast("Google account linked");
        await refreshGoogleLinkStatus();
        return;
      }
      throw new Error("Google link session expired.");
    } catch (err) {
      showBanner(err.message || "Failed to link Google account", "error");
    } finally {
      popup.close();
      googleLinkActionBtn.disabled = false;
    }
  }

  async function authenticate(mode) {
    hideBanner();
    const username = normalizeHandle(usernameInput.value);
    const password = passwordInput.value;
    if (mode !== "google") {
      if (!isValidHandle(username)) {
        return showBanner("Username must be 3-30 chars (lowercase letters, numbers, . or _).", "error");
      }
      if (password.length < 8) return showBanner("Password must be at least 8 characters.", "error");
    }

    const googleButton = document.getElementById("googleLoginBtn");
    const popup = mode === "google" ? window.open("about:blank", "_blank") : null;
    if (mode === "google" && !popup) return showBanner("Allow pop-ups to continue with Google.", "error");
    if (popup) googleButton.disabled = true;
    try {
      const endpoint = mode === "register" ? "/api/register" : "/api/login";
      let payload;
      let resolvedKeys;

      if (mode === "register") {
        resolvedKeys = await ensureUserKeyPair(username);
        const wrapped = await wrapPrivateKey(resolvedKeys.keyPair.privateKey, password);
        payload = { username, password, public_key: resolvedKeys.publicKeyBase64, ...wrapped };
      } else if (mode === "login") {
        payload = { username, password };
      }

      let data;
      if (popup) {
        const gRes = await googleSignIn(popup);
        popup.close();
        if (gRes.signupRequired) {
          openGoogleFlowModal({ mode: "signup", ticket: gRes.ticket, suggestedUsername: gRes.suggestedUsername });
          return;
        }
        data = gRes.data;
        const localStored = await loadStoredKeyPair(data.username);
        if (localStored && localStored.privateKey && localStored.publicKeyBase64 === data.public_key) {
          resolvedKeys = { keyPair: { privateKey: localStored.privateKey, publicKey: localStored.publicKey }, publicKeyBase64: localStored.publicKeyBase64 };
        } else if (data.encrypted_private_key && data.key_salt && data.key_iv) {
          openGoogleFlowModal({ mode: "unlock", data });
          return;
        } else {
          throw new Error("Sign in with your SafeMess password once to set up your key backup.");
        }
      } else {
        const res = await fetch(`${state.backendUrl}${endpoint}`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        });
        data = await res.json();
        if (!res.ok) throw new Error(data.detail || `Authentication failed (${res.status})`);
      }

      if (mode === "login") {
        if (data.encrypted_private_key && data.key_salt && data.key_iv) {
          const kp = await unwrapKeyPairFromBackup(
            data.encrypted_private_key,
            data.key_salt,
            data.key_iv,
            data.public_key,
            password
          );
          await saveStoredKeyPair(data.username, kp, data.public_key);
          resolvedKeys = { keyPair: kp, publicKeyBase64: data.public_key };
        } else {
          resolvedKeys = await ensureUserKeyPair(data.username);
          const wrapped = await wrapPrivateKey(resolvedKeys.keyPair.privateKey, password);
          await fetch(`${state.backendUrl}/api/keys/backup`, {
            method: "POST",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${data.token}` },
            body: JSON.stringify({ public_key: resolvedKeys.publicKeyBase64, ...wrapped }),
          });
        }
      }

      await finalizeLoginSuccess(data, resolvedKeys);
    } catch (err) {
      showBanner(err.message || "Authentication failed.", "error");
    } finally {
      if (popup) {
        popup.close();
        googleButton.disabled = false;
      }
    }
  }

  async function logout() {
    const oldToken = state.token;
    localStorage.removeItem("safemess_session");
    localStorage.removeItem("safemess_fallback");
    stopSupabaseFallback();
    if (oldToken) {
      fetch(`${state.backendUrl}/api/logout`, {
        method: "POST",
        headers: { Authorization: `Bearer ${oldToken}` },
      }).catch(() => {});
    }
    clearInterval(wsPingTimer);
    wsPingTimer = null;
    clearTimeout(wsReconnectTimer);
    wsReconnectTimer = null;
    clearTimeout(wsUnreachableTimer);
    wsUnreachableTimer = null;
    clearTimeout(state.typingTimer);
    clearTimeout(state.peerTypingTimer);
    clearTimeout(state.searchTimer);
    stopSupabaseFallback();
    if (state.ws) {
      state.ws.onclose = null;
      state.ws.close(1000, "Logout");
      state.ws = null;
    }
    state.username = "";
    state.handle = "";
    state.displayName = "";
    state.avatar = "";
    state.token = "";
    state.fallbackConfig = null;
    state.transportMode = "primary";
    state.recipient = "";
    state.messages = [];
    state.keyPair = null;
    state.sharedSecretKey = null;
    if (blockPeerBtn) blockPeerBtn.classList.add("hidden");
    if (reportPeerBtn) reportPeerBtn.classList.add("hidden");
    if (blockedUsersList) {
      blockedUsersList.innerHTML = "";
      const p = document.createElement("p");
      p.className = "muted-small";
      p.textContent = "No blocked users.";
      blockedUsersList.appendChild(p);
    }
    cancelEditing();
    cancelReply();
    passwordInput.value = "";
    activePeerLabel.textContent = "Select a conversation";
    peerSubStatus.textContent = "Choose someone from the sidebar";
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
        ctx.drawImage(img, (img.width - size) / 2, (img.height - size) / 2, size, size, 0, 0, 128, 128);
        const dataUrl = canvas.toDataURL("image/jpeg", 0.8);
        try {
          const res = await fetch(`${state.backendUrl}/api/profile/avatar`, {
            method: "PUT",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
            body: JSON.stringify({ avatar: dataUrl }),
          });
          if (!res.ok) throw new Error("Failed to save profile picture");
          state.avatar = dataUrl;
          setSqAvatar(railAvatarText, state.username, dataUrl);
          showToast("Profile picture updated");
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
    if (!currentPassword || newPassword.length < 8) {
      return showBanner("Enter current password and a new password (min 8 chars).", "error");
    }
    try {
      const wrapped = await wrapPrivateKey(state.keyPair.privateKey, newPassword);
      const res = await fetch(`${state.backendUrl}/api/profile/change-password`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({ current_password: currentPassword, new_password: newPassword, ...wrapped }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.detail || "Password change failed");
      }
      const data = await res.json().catch(() => ({}));
      if (data.token) {
        state.token = data.token;
        localStorage.setItem("safemess_session", JSON.stringify({
          username: state.username,
          handle: state.handle,
          display_name: state.displayName,
          token: state.token,
        }));
      }
      if (data.fallback) persistFallbackConfig(data.fallback);
      currentPwInput.value = "";
      newPwInput.value = "";
      settingsBackdrop.classList.add("hidden");
      showToast("Password updated");
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  // ---------- Search, Fallback & Messaging ----------

  async function isInstaboxHealthy() {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 4500);
    try {
      const res = await fetch(`${state.backendUrl}/api/health`, { signal: ctrl.signal, cache: "no-store" });
      return res.ok;
    } catch {
      return false;
    } finally {
      clearTimeout(timer);
    }
  }

  async function callSupabaseRelay(action, payload = {}) {
    const cfg = state.fallbackConfig || loadStoredFallbackConfig();
    if (!cfg || !cfg.enabled) throw new Error("Backup relay is not configured.");
    state.fallbackConfig = cfg;
    const res = await fetch(cfg.relay_url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        apikey: cfg.supabase_key,
        Authorization: `Bearer ${cfg.supabase_key}`,
        "x-safemess-token": cfg.fallback_token,
      },
      body: JSON.stringify({ action, ...payload }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.detail || `Relay request failed (${res.status})`);
    return data;
  }

  function stopSupabaseFallback() {
    clearInterval(state.supabaseHeartbeatTimer);
    state.supabaseHeartbeatTimer = null;
    clearTimeout(state.supabaseReconnectTimer);
    state.supabaseReconnectTimer = null;
    clearInterval(state.instaboxProbeTimer);
    state.instaboxProbeTimer = null;
    if (state.supabaseWs) {
      state.supabaseWs.onclose = null;
      state.supabaseWs.close(1000, "Returned to primary");
      state.supabaseWs = null;
    }
  }

  async function handleIncomingRelayMessage(msg) {
    if (!msg || !msg.sender || !msg.ciphertext || !msg.iv) return;
    if (msg.sender !== state.recipient) {
      maybeNotify(msg.sender, "Sent you an encrypted message");
      showToast(`New message from ${msg.sender}`);
      searchUsers();
      return;
    }
    if (!state.sharedSecretKey) return;
    const exists = state.messages.some((m) => m.iv === msg.iv && m.sender === msg.sender);
    if (exists) return;
    try {
      const plaintext = await decryptCiphertext(state.sharedSecretKey, msg.ciphertext, msg.iv);
      maybeNotify(msg.sender, parseMediaPayload(plaintext) ? "Sent an attachment" : plaintext);
      if (msg.is_media || parseMediaPayload(plaintext)) {
        const pair = [state.username, state.recipient].sort().join("::");
        await saveCachedMedia(pair, msg.id, msg.sender, plaintext, msg.timestamp);
      }
      appendMessageBubble({
        id: msg.id,
        sender: msg.sender,
        text: plaintext,
        timestamp: msg.timestamp,
        edited: Boolean(msg.edited),
        reactions: msg.reactions || {},
        pinned: Boolean(msg.pinned),
        reply_to_id: msg.reply_to_id || null,
        iv: msg.iv,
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

  function startSupabaseFallback() {
    const cfg = state.fallbackConfig || loadStoredFallbackConfig();
    if (!cfg || !cfg.enabled || !state.token) return false;
    state.fallbackConfig = cfg;
    if (state.transportMode === "supabase" && state.supabaseWs && state.supabaseWs.readyState === WebSocket.OPEN) {
      return true;
    }
    state.transportMode = "supabase";
    clearTimeout(wsUnreachableTimer);
    wsUnreachableTimer = null;
    wsStatusBadge.textContent = `${state.handle ? "@" + state.handle : state.username} · Relay`;
    wsDot.style.background = "#f59e0b";

    if (state.supabaseWs) {
      state.supabaseWs.onclose = null;
      state.supabaseWs.close();
    }
    const rtHost = new URL(cfg.supabase_url).host;
    const rtUrl = `wss://${rtHost}/realtime/v1/websocket?apikey=${encodeURIComponent(cfg.supabase_key)}&vsn=1.0.0`;
    const rws = new WebSocket(rtUrl);
    state.supabaseWs = rws;
    let refCounter = 1;

    rws.onopen = () => {
      if (state.supabaseWs !== rws) return;
      const ref = String(refCounter++);
      rws.send(JSON.stringify({
        topic: `realtime:inbox:${cfg.inbox_key}`,
        event: "phx_join",
        payload: { config: { broadcast: { ack: false, self: false }, presence: { enabled: false }, private: false } },
        ref,
        join_ref: ref,
      }));
      clearInterval(state.supabaseHeartbeatTimer);
      state.supabaseHeartbeatTimer = setInterval(() => {
        if (rws.readyState === WebSocket.OPEN) {
          rws.send(JSON.stringify({ topic: "phoenix", event: "heartbeat", payload: {}, ref: String(refCounter++) }));
        }
      }, 25000);
    };

    rws.onmessage = async (event) => {
      let frame;
      try { frame = JSON.parse(event.data); } catch { return; }
      if (frame.event === "broadcast" && frame.payload) {
        const innerEvent = frame.payload.event;
        const innerPayload = frame.payload.payload;
        if (innerEvent === "message") {
          await handleIncomingRelayMessage(innerPayload);
        } else if (innerEvent === "typing" && innerPayload?.sender === state.recipient) {
          clearTimeout(state.peerTypingTimer);
          if (innerPayload.is_typing) {
            peerSubStatus.textContent = "typing...";
            state.peerTypingTimer = setTimeout(() => { peerSubStatus.textContent = "End-to-end encrypted"; }, 3000);
          } else {
            peerSubStatus.textContent = "End-to-end encrypted";
          }
        }
      }
    };

    rws.onclose = () => {
      clearInterval(state.supabaseHeartbeatTimer);
      state.supabaseHeartbeatTimer = null;
      if (state.supabaseWs === rws && state.transportMode === "supabase" && state.token) {
        clearTimeout(state.supabaseReconnectTimer);
        state.supabaseReconnectTimer = setTimeout(() => {
          state.supabaseReconnectTimer = null;
          if (state.transportMode === "supabase" && state.token) startSupabaseFallback();
        }, 3000);
      }
    };

    clearInterval(state.instaboxProbeTimer);
    state.instaboxProbeTimer = setInterval(async () => {
      if (!state.token || state.transportMode !== "supabase") return;
      if (await isInstaboxHealthy()) {
        await recoverToPrimaryInstabox();
      }
    }, 15000);

    return true;
  }

  async function recoverToPrimaryInstabox() {
    if (!state.token) return;
    if (state.transportMode !== "supabase") return;
    await fetch(`${state.backendUrl}/api/fallback/sync`, {
      method: "POST",
      headers: { Authorization: `Bearer ${state.token}` },
    }).catch(() => {});
    stopSupabaseFallback();
    state.transportMode = "primary";
    wsReconnectDelay = 1500;
    connectWebSocket(state.backendUrl, state.username, state.token);
    await searchUsers();
    if (state.recipient) {
      await selectRecipientAndLoadChat(state.recipient);
    }
    showToast("Reconnected to primary server");
  }

  async function searchUsers() {
    if (!state.token) return;
    const q = userSearchInput.value.trim();
    if (state.transportMode === "supabase") {
      try {
        const data = await callSupabaseRelay("search_users", { query: q });
        renderUserResults(data.users || []);
      } catch (err) {
        showBanner(err.message, "error");
      }
      return;
    }
    try {
      const res = await fetch(`${state.backendUrl}/api/users/search?q=${encodeURIComponent(q)}`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) {
        if (res.status >= 500 && startSupabaseFallback()) return searchUsers();
        throw new Error(`Search failed (${res.status})`);
      }
      const data = await res.json();
      renderUserResults(data.users || []);
    } catch (err) {
      if (!(await isInstaboxHealthy()) && startSupabaseFallback()) return searchUsers();
      showBanner(err.message, "error");
    }
  }

  let wsPingTimer = null;
  let wsReconnectTimer = null;
  let wsUnreachableTimer = null;
  let wsReconnectDelay = 1500;

  function connectWebSocket(backendUrl, username, token) {
    clearInterval(wsPingTimer);
    clearTimeout(wsReconnectTimer);
    if (state.ws) {
      state.ws.onclose = null;
      state.ws.close();
    }
    const ws = new WebSocket(buildWsUrl(backendUrl, username, token));
    state.ws = ws;

    if (!wsUnreachableTimer && state.transportMode !== "supabase") {
      wsUnreachableTimer = setTimeout(async () => {
        wsUnreachableTimer = null;
        if (state.token && (!state.ws || state.ws.readyState !== WebSocket.OPEN)) {
          if (!(await isInstaboxHealthy()) && startSupabaseFallback()) return;
          wsStatusBadge.textContent = "Reconnecting...";
          wsDot.style.background = "var(--danger)";
        }
      }, 15000);
    }

    ws.onopen = () => {
      if (state.ws !== ws) return;
      wsReconnectDelay = 1500;
      clearTimeout(wsUnreachableTimer);
      wsUnreachableTimer = null;
      if (state.transportMode === "supabase") {
        recoverToPrimaryInstabox();
        return;
      }
      state.transportMode = "primary";
      wsStatusBadge.textContent = state.handle ? `@${state.handle}` : state.username;
      wsDot.style.background = "var(--accent)";
      wsPingTimer = setInterval(() => {
        if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "ping" }));
      }, 20000);
    };

    ws.onmessage = async (event) => {
      let msg;
      try { msg = JSON.parse(event.data); } catch { return; }
      if (msg.type === "pong") return;

      if (msg.type === "ack") {
        const pending = state.messages.find((m) => String(m.id).startsWith("local_") && m.iv === msg.iv)
          || state.messages.find((m) => String(m.id).startsWith("local_"));
        if (pending && msg.id) {
          pending.id = msg.id;
          if (msg.timestamp) pending.timestamp = msg.timestamp;
          renderMessages();
        }
        return;
      }

      if (msg.type === "message_status") {
        const target = state.messages.find((m) => Number(m.id) === Number(msg.id));
        if (target) {
          if (msg.delivered_at) target.delivered_at = msg.delivered_at;
          if (msg.seen_at) target.seen_at = msg.seen_at;
          renderMessages();
        }
        return;
      }

      if (msg.type === "messages_seen") {
        if (msg.peer === state.recipient && Array.isArray(msg.ids)) {
          const idSet = new Set(msg.ids.map((x) => Number(x)));
          let changed = false;
          for (const m of state.messages) {
            if (idSet.has(Number(m.id))) {
              m.seen_at = msg.seen_at;
              if (!m.delivered_at) m.delivered_at = msg.seen_at;
              changed = true;
            }
          }
          if (changed) renderMessages();
        }
        return;
      }

      if (msg.type === "message_reaction") {
        const target = state.messages.find((m) => Number(m.id) === Number(msg.id));
        if (target) {
          target.reactions = msg.reactions || {};
          renderMessages();
        }
        return;
      }

      if (msg.type === "message_pinned") {
        const target = state.messages.find((m) => Number(m.id) === Number(msg.id));
        if (target) {
          target.pinned = Boolean(msg.pinned);
          renderMessages();
        }
        return;
      }

      if (msg.type === "typing") {
        if (msg.sender === state.recipient) {
          clearTimeout(state.peerTypingTimer);
          if (msg.is_typing) {
            peerSubStatus.textContent = "typing...";
            state.peerTypingTimer = setTimeout(() => {
              peerSubStatus.textContent = "End-to-end encrypted";
            }, 3000);
          } else {
            peerSubStatus.textContent = "End-to-end encrypted";
          }
        }
        return;
      }

      if (msg.type === "message_deleted") {
        state.messages = state.messages.filter((m) => Number(m.id) !== Number(msg.id));
        renderMessages();
        return;
      }

      if (msg.type === "message_edited") {
        if (msg.sender === state.recipient && state.sharedSecretKey) {
          const target = state.messages.find((m) => Number(m.id) === Number(msg.id));
          if (target) {
            try {
              target.text = await decryptCiphertext(state.sharedSecretKey, msg.ciphertext, msg.iv);
              target.edited = true;
              renderMessages();
            } catch {}
          }
        }
        return;
      }

      if (msg.type === "message") {
        if (msg.sender !== state.recipient) {
          maybeNotify(msg.sender, "Sent you an encrypted message");
          showToast(`New message from ${msg.sender}`);
          searchUsers();
          return;
        }
        if (!state.sharedSecretKey) return;
        try {
          const plaintext = await decryptCiphertext(state.sharedSecretKey, msg.ciphertext, msg.iv);
          maybeNotify(msg.sender, parseMediaPayload(plaintext) ? "Sent an attachment" : plaintext);
          if (msg.is_media || parseMediaPayload(plaintext)) {
            const pair = [state.username, state.recipient].sort().join("::");
            await saveCachedMedia(pair, msg.id, msg.sender, plaintext, msg.timestamp);
          }
          ackMediaDelivered(msg.id);
          if (state.ws && state.ws.readyState === WebSocket.OPEN) {
            state.ws.send(JSON.stringify({ type: "seen_ack", peer: state.recipient }));
          }
          appendMessageBubble({
            id: msg.id,
            sender: msg.sender,
            text: plaintext,
            timestamp: msg.timestamp,
            edited: msg.edited,
            delivered_at: msg.delivered_at,
            seen_at: msg.seen_at,
            reactions: msg.reactions || {},
            pinned: Boolean(msg.pinned),
            reply_to_id: msg.reply_to_id || null,
            iv: msg.iv,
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

    ws.onclose = async () => {
      clearInterval(wsPingTimer);
      if (state.ws === ws && state.token) {
        if (state.transportMode !== "supabase" && !(await isInstaboxHealthy())) {
          startSupabaseFallback();
          return;
        }
        const delay = wsReconnectDelay;
        wsReconnectDelay = Math.min(wsReconnectDelay * 2, 10000);
        wsReconnectTimer = setTimeout(() => {
          if (state.token && state.username && state.transportMode !== "supabase") {
            connectWebSocket(state.backendUrl, state.username, state.token);
          }
        }, delay);
      }
    };
  }

  async function selectRecipientAndLoadChat(recipient) {
    hideBanner();
    cancelEditing();
    cancelReply();
    try {
      const pair = [state.username, recipient].sort().join("::");
      const cached = await loadChatCache(pair);

      // 1. Render instantly from local IndexedDB cache if available
      if (cached && cached.peerPublicKey) {
        state.recipient = recipient;
        state.recipientAvatar = cached.peerAvatar || "";
        state.recipientFingerprint = await computeFingerprint(cached.peerPublicKey);
        state.sharedSecretKey = await deriveSharedAesKey(state.keyPair.privateKey, cached.peerPublicKey);
        state.messages = Array.isArray(cached.messages) ? cached.messages : [];
        activePeerLabel.textContent = state.recipient;
        peerSubStatus.textContent = "End-to-end encrypted";
        peerStatusDot.className = "status-dot online";
        drawerPeerName.textContent = state.recipient;
        drawerPeerFp.textContent = state.recipientFingerprint;
        setSqAvatar(drawerPeerAvatar, state.recipient, state.recipientAvatar);
        toggleThreadSearchBtn.classList.remove("hidden");
        attachBtn.disabled = false;
        messageInput.disabled = false;
        messageInput.placeholder = `Message ${state.recipient}...`;
        sendBtn.disabled = false;
        if (blockPeerBtn) blockPeerBtn.classList.remove("hidden");
        if (reportPeerBtn) reportPeerBtn.classList.remove("hidden");
        sidebarPane.classList.add("mobile-hidden");
        updateDebugCryptoPanel();
        renderMessages();
      }

      // 2. Sync peer profile + only NEW messages (after_id) from server (or Supabase fallback)
      let keyData;
      let serverMessages = [];
      const maxCachedId = (cached?.messages || []).reduce(
        (mx, m) => (Number(m.id) > mx ? Number(m.id) : mx),
        0
      );
      if (state.transportMode === "supabase") {
        keyData = await callSupabaseRelay("peer_profile", { username: recipient });
        const histData = await callSupabaseRelay("history", { peer: keyData.username, after_id: 0 });
        serverMessages = histData.messages || [];
      } else {
        try {
          const keyRes = await fetch(`${state.backendUrl}/api/users/${encodeURIComponent(recipient)}/public-key`, {
            headers: { Authorization: `Bearer ${state.token}` },
          });
          if (!keyRes.ok) {
            if (keyRes.status >= 500 && startSupabaseFallback()) return selectRecipientAndLoadChat(recipient);
            throw new Error(`Could not find user '${recipient}'`);
          }
          keyData = await keyRes.json();
          const histRes = await fetch(
            `${state.backendUrl}/api/messages/${encodeURIComponent(state.username)}/${encodeURIComponent(keyData.username)}?after_id=${maxCachedId}`,
            { headers: { Authorization: `Bearer ${state.token}` } }
          );
          const histData = await histRes.json();
          serverMessages = histData.messages || [];
        } catch (netErr) {
          if (!(await isInstaboxHealthy()) && startSupabaseFallback()) return selectRecipientAndLoadChat(recipient);
          throw netErr;
        }
      }

      state.recipient = keyData.username;
      state.recipientAvatar = keyData.avatar || "";
      state.recipientFingerprint = await computeFingerprint(keyData.public_key);
      state.sharedSecretKey = await deriveSharedAesKey(state.keyPair.privateKey, keyData.public_key);

      activePeerLabel.textContent = state.recipient;
      peerSubStatus.textContent = "End-to-end encrypted";
      peerStatusDot.className = "status-dot online";
      drawerPeerName.textContent = state.recipient;
      drawerPeerFp.textContent = state.recipientFingerprint;
      setSqAvatar(drawerPeerAvatar, state.recipient, state.recipientAvatar);
      toggleThreadSearchBtn.classList.remove("hidden");
      attachBtn.disabled = false;
      messageInput.disabled = false;
      messageInput.placeholder = `Message ${state.recipient}...`;
      sendBtn.disabled = false;
      sidebarPane.classList.add("mobile-hidden");
      updateDebugCryptoPanel();
      searchUsers();

      const cachedMedia = await loadCachedMediaForPair(pair);

      const byId = new Map();
      const seenIvs = new Set();
      for (const m of (cached?.messages || [])) {
        if (m.id) byId.set(String(m.id), m);
        if (m.iv) seenIvs.add(`${m.sender}:${m.iv}`);
      }

      for (const item of serverMessages) {
        if (state.transportMode === "supabase" && item.iv && seenIvs.has(`${item.sender}:${item.iv}`)) {
          continue;
        }
        try {
          const plaintext = await decryptCiphertext(state.sharedSecretKey, item.ciphertext, item.iv);
          if ((item.is_media || parseMediaPayload(plaintext)) && item.sender !== state.username) {
            await saveCachedMedia(pair, item.id, item.sender, plaintext, item.timestamp);
            if (state.transportMode !== "supabase") ackMediaDelivered(item.id);
          }
          if (item.iv) seenIvs.add(`${item.sender}:${item.iv}`);
          byId.set(String(item.id), {
            id: item.id,
            sender: item.sender,
            text: plaintext,
            timestamp: item.timestamp,
            edited: item.edited,
            delivered_at: item.delivered_at,
            seen_at: item.seen_at,
            reactions: item.reactions || {},
            pinned: Boolean(item.pinned),
            reply_to_id: item.reply_to_id || null,
            iv: item.iv,
          });
        } catch {
          byId.set(String(item.id), {
            id: item.id,
            sender: item.sender,
            text: "[Unable to decrypt — key mismatch]",
            timestamp: item.timestamp,
            isError: true,
          });
        }
      }

      for (const cm of cachedMedia) {
        if (!byId.has(String(cm.id))) {
          byId.set(String(cm.id), { id: cm.id, sender: cm.sender, text: cm.text, timestamp: cm.timestamp });
        }
      }

      const mergedItems = Array.from(byId.values()).sort((a, b) => (a.timestamp || "").localeCompare(b.timestamp || ""));
      state.messages = mergedItems;
      renderMessages();

      await saveChatCache(pair, {
        peerPublicKey: keyData.public_key,
        peerAvatar: keyData.avatar || "",
        messages: mergedItems.slice(-250),
      });

      if (state.transportMode !== "supabase") {
        if (state.ws && state.ws.readyState === WebSocket.OPEN) {
          state.ws.send(JSON.stringify({ type: "seen_ack", peer: state.recipient }));
        } else {
          fetch(`${state.backendUrl}/api/messages/mark-seen`, {
            method: "POST",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
            body: JSON.stringify({ peer: state.recipient }),
          }).catch(() => {});
        }
      }
      messageInput.focus();
    } catch (err) {
      showBanner(err.message || "Failed to load conversation.", "error");
    }
  }

  async function sendEncryptedPayload({ recipient, ciphertext, iv, isMedia = false, replyToId = null, clientMsgId }) {
    if (state.transportMode === "supabase") {
      const res = await callSupabaseRelay("send", {
        recipient,
        ciphertext,
        iv,
        is_media: isMedia,
        reply_to_id: replyToId,
        client_msg_id: clientMsgId,
      });
      return {
        id: res?.message?.id || `fb_${Date.now()}`,
        timestamp: res?.message?.timestamp || new Date().toISOString().slice(0, 19),
      };
    }

    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
      const wirePayload = {
        sender: state.username,
        recipient,
        ciphertext,
        iv,
        is_media: isMedia,
        reply_to_id: replyToId,
        client_msg_id: clientMsgId,
      };
      state.ws.send(JSON.stringify(wirePayload));
      return {
        id: `local_${Date.now()}`,
        timestamp: new Date().toISOString().slice(0, 19),
      };
    }

    connectWebSocket(state.backendUrl, state.username, state.token);
    try {
      const res = await fetch(`${state.backendUrl}/api/messages/send`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${state.token}`,
        },
        body: JSON.stringify({
          recipient,
          ciphertext,
          iv,
          is_media: isMedia,
          reply_to_id: replyToId,
          client_msg_id: clientMsgId,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data?.message) {
        return {
          id: data.message.id || `srv_${Date.now()}`,
          timestamp: data.message.timestamp || new Date().toISOString().slice(0, 19),
        };
      }
      if (res.status >= 400 && res.status < 500) {
        throw new Error(data.detail || `Send failed (${res.status})`);
      }
    } catch (err) {
      if (err && /Send failed|Add this user|Payload too large|Missing/i.test(err.message || "")) {
        throw err;
      }
    }

    if (startSupabaseFallback()) {
      const res = await callSupabaseRelay("send", {
        recipient,
        ciphertext,
        iv,
        is_media: isMedia,
        reply_to_id: replyToId,
        client_msg_id: clientMsgId,
      });
      return {
        id: res?.message?.id || `fb_${Date.now()}`,
        timestamp: res?.message?.timestamp || new Date().toISOString().slice(0, 19),
      };
    }
    throw new Error("Server unreachable — reconnecting.");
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
        const target = state.messages.find((m) => Number(m.id) === Number(editId));
        if (target) {
          target.text = plaintext;
          target.edited = true;
          renderMessages();
        }
        cancelEditing();
      } catch (err) {
        showBanner(err.message, "error");
      }
      return;
    }

    try {
      const { ciphertext, iv } = await encryptPlaintext(state.sharedSecretKey, plaintext);
      const replyId = state.replyingTo && Number(state.replyingTo.id) > 0 ? Number(state.replyingTo.id) : null;
      const clientMsgId = `${state.username}:${iv}`;
      const sentMeta = await sendEncryptedPayload({
        recipient: state.recipient,
        ciphertext,
        iv,
        isMedia: false,
        replyToId: replyId,
        clientMsgId,
      });
      appendMessageBubble({
        id: sentMeta.id,
        sender: state.username,
        text: plaintext,
        timestamp: sentMeta.timestamp,
        reply_to_id: replyId,
        iv,
      });
      cancelReply();
      messageInput.value = "";
      messageInput.style.height = "auto";
      messageInput.focus();
    } catch (err) {
      showBanner(err.message || "Failed to send message.", "error");
    }
  }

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
          resolve(canvas.toDataURL("image/jpeg", 0.82).split(",")[1]);
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });
  }

  async function handleAttachmentSelected(file) {
    if (!file || !state.sharedSecretKey || !state.recipient) return;
    if (file.size > 5 * 1024 * 1024) return showBanner("File too large (max 5 MB).", "error");

    try {
      const isImage = file.type.startsWith("image/");
      let base64Data;
      let mime = file.type || "application/octet-stream";
      if (isImage) {
        base64Data = await readAndCompressImage(file);
        mime = "image/jpeg";
      } else {
        base64Data = arrayBufferToBase64(await file.arrayBuffer());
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
      const clientMsgId = `${state.username}:${iv}`;
      const sentMeta = await sendEncryptedPayload({
        recipient: state.recipient,
        ciphertext,
        iv,
        isMedia: true,
        replyToId: null,
        clientMsgId,
      });
      const msgId = sentMeta.id;
      const localTs = sentMeta.timestamp;
      const pair = [state.username, state.recipient].sort().join("::");
      await saveCachedMedia(pair, msgId, state.username, envelope, localTs);

      appendMessageBubble({
        id: msgId,
        sender: state.username,
        text: envelope,
        timestamp: localTs,
        iv,
      });
    } catch (err) {
      showBanner(`Failed to send attachment: ${err.message}`, "error");
    } finally {
      attachmentInput.value = "";
    }
  }

  function renderPalette() {
    const q = paletteInput.value.trim().toLowerCase();
    paletteResults.innerHTML = "";

    const themeBtn = document.createElement("button");
    themeBtn.type = "button";
    themeBtn.className = "palette-item";
    themeBtn.innerHTML = `<span>Switch to ${document.body.classList.contains("dark") ? "Paper (Light)" : "Obsidian (Dark)"}</span><span class="mono-muted">Theme</span>`;
    themeBtn.addEventListener("click", () => {
      applyTheme(!document.body.classList.contains("dark"));
      paletteBackdrop.classList.add("hidden");
    });
    paletteResults.appendChild(themeBtn);

    for (const u of state.allUsers.filter((u) => u.username.toLowerCase().includes(q))) {
      const item = document.createElement("button");
      item.type = "button";
      item.className = "palette-item";
      const name = document.createElement("span");
      name.textContent = u.username;
      const presence = document.createElement("span");
      presence.className = "mono-muted";
      presence.textContent = u.online ? "Online" : "Offline";
      item.append(name, presence);
      item.addEventListener("click", () => {
        paletteBackdrop.classList.add("hidden");
        selectRecipientAndLoadChat(u.username);
      });
      paletteResults.appendChild(item);
    }
  }

  // ---------- Events ----------

  authForm.addEventListener("submit", (e) => { e.preventDefault(); authenticate("login"); });
  const googleLoginButton = document.getElementById("googleLoginBtn");
  googleLoginButton.addEventListener("click", () => authenticate("google"));
  fetch(state.backendUrl + "/api/oauth/google/config")
    .then((response) => response.ok ? response.json() : null)
    .then((config) => { if (config?.enabled) googleLoginButton.classList.remove("hidden"); })
    .catch(() => {});
  registerBtn.addEventListener("click", () => authenticate("register"));
  logoutBtn.addEventListener("click", logout);
  googleLinkActionBtn.addEventListener("click", linkGoogleAuthenticated);
  closeGoogleFlowBtn.addEventListener("click", () => {
    googleFlowBackdrop.classList.add("hidden");
    state.pendingGoogleFlow = null;
  });
  googleFlowForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const pending = state.pendingGoogleFlow;
    if (!pending) return;
    const password = googleFlowPassword.value;
    if (password.length < 8) return showBanner("Password must be at least 8 characters.", "error");
    googleFlowSubmitBtn.disabled = true;
    try {
      if (pending.mode === "signup") {
        const username = normalizeHandle(googleFlowUsername.value);
        if (!isValidHandle(username)) {
          return showBanner("Username must be 3-30 chars (lowercase letters, numbers, . or _).", "error");
        }
        const resolvedKeys = await ensureUserKeyPair(username);
        const wrapped = await wrapPrivateKey(resolvedKeys.keyPair.privateKey, password);
        const res = await fetch(`${state.backendUrl}/api/oauth/google/signup`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            ticket: pending.ticket,
            username,
            password,
            public_key: resolvedKeys.publicKeyBase64,
            ...wrapped,
          }),
        });
        const data = await res.json();
        if (!res.ok) throw new Error(data.detail || "Could not complete Google sign-up.");
        googleFlowBackdrop.classList.add("hidden");
        state.pendingGoogleFlow = null;
        await finalizeLoginSuccess(data, resolvedKeys, "Google account created!");
      } else {
        const data = pending.data;
        const kp = await unwrapKeyPairFromBackup(
          data.encrypted_private_key,
          data.key_salt,
          data.key_iv,
          data.public_key,
          password
        );
        await saveStoredKeyPair(data.username, kp, data.public_key);
        const resolvedKeys = { keyPair: kp, publicKeyBase64: data.public_key };
        googleFlowBackdrop.classList.add("hidden");
        state.pendingGoogleFlow = null;
        await finalizeLoginSuccess(data, resolvedKeys);
      }
    } catch (err) {
      showBanner(err.message || "Could not complete Google auth.", "error");
    } finally {
      googleFlowSubmitBtn.disabled = false;
    }
  });

  myHandleChip.addEventListener("click", async () => {
    const h = state.handle || state.username;
    if (!h) return;
    await navigator.clipboard.writeText(`@${h}`).catch(() => {});
    showToast(`Copied your handle: @${h}`);
  });

  async function handleAddByHandle() {
    const handle = normalizeHandle(addHandleInput.value);
    if (!handle || !state.token) return;
    if (!isValidHandle(handle)) {
      showBanner("Enter a valid @username (3-30 chars, a-z, 0-9, ., _).", "error");
      return;
    }
    try {
      let data;
      if (state.transportMode === "supabase") {
        data = await callSupabaseRelay("add_contact_by_username", { username: handle });
      } else {
        const res = await fetch(`${state.backendUrl}/api/contacts/add`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ username: handle }),
        });
        if (res.status >= 500 && startSupabaseFallback()) {
          data = await callSupabaseRelay("add_contact_by_username", { username: handle });
        } else {
          data = await res.json();
          if (!res.ok) throw new Error(data.detail || "Could not add @username");
        }
      }
      addHandleInput.value = "";
      await searchUsers();
      await selectRecipientAndLoadChat(data.user.username);
      showToast(`Added @${data.user.handle || data.user.username}`);
    } catch (err) {
      showBanner(err.message, "error");
    }
  }
  addHandleBtn.addEventListener("click", handleAddByHandle);
  addHandleInput.addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); handleAddByHandle(); } });

  userSearchInput.addEventListener("input", () => {
    clearTimeout(state.searchTimer);
    state.searchTimer = setTimeout(searchUsers, 200);
  });
  refreshUsersBtn.addEventListener("click", searchUsers);
  document.querySelectorAll(".filter-tab[data-filter]").forEach((tab) => {
    tab.addEventListener("click", () => {
      document.querySelectorAll(".filter-tab[data-filter]").forEach((t) => t.classList.remove("active"));
      tab.classList.add("active");
      state.sidebarFilter = tab.dataset.filter;
      renderUserResults(state.allUsers);
    });
  });

  mobileBackBtn.addEventListener("click", () => sidebarPane.classList.remove("mobile-hidden"));

  messageForm.addEventListener("submit", handleSendMessage);
  messageInput.addEventListener("keydown", (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSendMessage(e);
    }
  });
  messageInput.addEventListener("input", () => {
    messageInput.style.height = "auto";
    messageInput.style.height = `${Math.min(messageInput.scrollHeight, 150)}px`;
    if (state.transportMode === "supabase" && state.recipient) {
      callSupabaseRelay("typing", { recipient: state.recipient, is_typing: true }).catch(() => {});
      clearTimeout(state.typingTimer);
      state.typingTimer = setTimeout(() => {
        if (state.transportMode === "supabase" && state.recipient) {
          callSupabaseRelay("typing", { recipient: state.recipient, is_typing: false }).catch(() => {});
        }
      }, 2000);
    } else if (state.ws && state.ws.readyState === WebSocket.OPEN && state.recipient) {
      state.ws.send(JSON.stringify({ type: "typing", recipient: state.recipient, is_typing: true }));
      clearTimeout(state.typingTimer);
      state.typingTimer = setTimeout(() => {
        if (state.ws && state.ws.readyState === WebSocket.OPEN && state.recipient) {
          state.ws.send(JSON.stringify({ type: "typing", recipient: state.recipient, is_typing: false }));
        }
      }, 2000);
    }
  });

  attachBtn.addEventListener("click", () => attachmentInput.click());
  attachmentInput.addEventListener("change", (e) => handleAttachmentSelected(e.target.files[0]));
  cancelEditBtn.addEventListener("click", cancelEditing);
  cancelReplyBtn.addEventListener("click", cancelReply);

  toggleFormatBtn.addEventListener("click", () => formattingBar.classList.toggle("hidden"));
  document.querySelectorAll(".fmt-btn[data-wrap]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const wrap = btn.dataset.wrap;
      const start = messageInput.selectionStart;
      const end = messageInput.selectionEnd;
      const sel = messageInput.value.slice(start, end) || "text";
      messageInput.value = messageInput.value.slice(0, start) + wrap + sel + wrap + messageInput.value.slice(end);
      messageInput.focus();
    });
  });
  insertCodeBlockBtn.addEventListener("click", () => {
    messageInput.value = (messageInput.value ? `${messageInput.value}\n` : "") + "```ts\n\n```";
    messageInput.focus();
  });

  toggleThreadSearchBtn.addEventListener("click", () => {
    threadSearchBar.classList.toggle("hidden");
    if (!threadSearchBar.classList.contains("hidden")) threadSearchInput.focus();
    else { state.threadSearchQuery = ""; threadSearchInput.value = ""; renderMessages(); }
  });
  closeThreadSearchBtn.addEventListener("click", () => {
    threadSearchBar.classList.add("hidden");
    state.threadSearchQuery = "";
    threadSearchInput.value = "";
    renderMessages();
  });
  threadSearchInput.addEventListener("input", () => {
    state.threadSearchQuery = threadSearchInput.value;
    renderMessages();
  });

  toggleDrawerBtn.addEventListener("click", () => {
    if (window.innerWidth <= 960) rightDrawer.classList.toggle("mobile-open");
    else rightDrawer.classList.toggle("hidden");
  });
  closeRightDrawerBtn.addEventListener("click", () => {
    rightDrawer.classList.remove("mobile-open");
    if (window.innerWidth > 960) rightDrawer.classList.add("hidden");
  });

  async function loadBlockedUsers() {
    if (!state.token || !blockedUsersList) return;
    try {
      const res = await fetch(`${state.backendUrl}/api/contacts/blocked`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) return;
      const data = await res.json();
      const list = data.blocked || [];
      blockedUsersList.innerHTML = "";
      if (!list.length) {
        const p = document.createElement("p");
        p.className = "muted-small";
        p.textContent = "No blocked users.";
        blockedUsersList.appendChild(p);
        return;
      }
      for (const u of list) {
        const row = document.createElement("div");
        row.className = "info-row";
        row.style.display = "flex";
        row.style.justifyContent = "space-between";
        row.style.alignItems = "center";
        const span = document.createElement("span");
        span.textContent = `@${u.handle || u.username}`;
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "btn-secondary";
        btn.style.padding = "4px 10px";
        btn.textContent = "Unblock";
        btn.addEventListener("click", async () => {
          await fetch(`${state.backendUrl}/api/contacts/block/${encodeURIComponent(u.username)}`, {
            method: "DELETE",
            headers: { Authorization: `Bearer ${state.token}` },
          });
          await loadBlockedUsers();
          await searchUsers();
          showToast(`Unblocked @${u.handle || u.username}`);
        });
        row.append(span, btn);
        blockedUsersList.appendChild(row);
      }
    } catch {}
  }

  function bindHandleCheck(inputEl, hintEl, ownGetter) {
    if (!inputEl || !hintEl) return;
    let timer = null;
    inputEl.addEventListener("input", () => {
      clearTimeout(timer);
      const norm = normalizeHandle(inputEl.value);
      if (!norm) {
        hintEl.classList.add("hidden");
        hintEl.textContent = "";
        return;
      }
      if (!isValidHandle(norm)) {
        hintEl.classList.remove("hidden");
        hintEl.style.color = "var(--danger)";
        hintEl.textContent = "Use 3-30 lowercase chars (a-z, 0-9, . or _), no consecutive dots.";
        return;
      }
      if (ownGetter && norm === ownGetter()) {
        hintEl.classList.remove("hidden");
        hintEl.style.color = "var(--accent)";
        hintEl.textContent = `Current handle: @${norm}`;
        return;
      }
      timer = setTimeout(async () => {
        try {
          const res = await fetch(`${state.backendUrl}/api/users/check-username?username=${encodeURIComponent(norm)}`);
          const d = await res.json().catch(() => null);
          if (!d) return;
          hintEl.classList.remove("hidden");
          if (d.valid && d.available) {
            hintEl.style.color = "var(--accent)";
            hintEl.textContent = `@${d.handle} is available for sign-up`;
          } else {
            hintEl.style.color = "var(--muted, #71717a)";
            hintEl.textContent = d.reason || `@${d.handle} is unavailable`;
          }
        } catch {}
      }, 350);
    });
  }

  bindHandleCheck(usernameInput, usernameAvailHint, null);
  bindHandleCheck(googleFlowUsername, googleUsernameHint, null);
  bindHandleCheck(handleEditInput, handleEditHint, () => (state.handle || state.username).toLowerCase());

  if (blockPeerBtn) {
    blockPeerBtn.addEventListener("click", async () => {
      const peer = state.recipient;
      if (!peer || !state.token) return;
      if (!window.confirm(`Block @${peer}? They won't be able to message or contact you.`)) return;
      try {
        const res = await fetch(`${state.backendUrl}/api/contacts/block`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ username: peer }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.detail || "Could not block user");
        state.recipient = "";
        state.messages = [];
        state.sharedSecretKey = null;
        renderMessages();
        blockPeerBtn.classList.add("hidden");
        reportPeerBtn?.classList.add("hidden");
        activePeerLabel.textContent = "Select a conversation";
        peerSubStatus.textContent = "Choose someone from the sidebar";
        await loadBlockedUsers();
        await searchUsers();
        showToast(`Blocked @${peer}`);
      } catch (err) {
        showBanner(err.message, "error");
      }
    });
  }

  if (reportPeerBtn) {
    reportPeerBtn.addEventListener("click", async () => {
      const peer = state.recipient;
      if (!peer || !state.token) return;
      const reasonInput = window.prompt(
        `Report @${peer} — type one reason: spam, harassment, impersonation, or other`,
        "spam"
      );
      if (!reasonInput) return;
      const reason = ["spam", "harassment", "impersonation", "other"].includes(reasonInput.trim().toLowerCase())
        ? reasonInput.trim().toLowerCase()
        : "other";
      const alsoBlock = window.confirm(`Also block @${peer}?`);
      try {
        const res = await fetch(`${state.backendUrl}/api/contacts/report`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ username: peer, reason, also_block: alsoBlock }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.detail || "Could not submit report");
        if (alsoBlock) {
          state.recipient = "";
          state.messages = [];
          state.sharedSecretKey = null;
          renderMessages();
          blockPeerBtn?.classList.add("hidden");
          reportPeerBtn.classList.add("hidden");
          await loadBlockedUsers();
          await searchUsers();
        }
        showToast(`Report submitted for @${peer}`);
      } catch (err) {
        showBanner(err.message, "error");
      }
    });
  }

  openSettingsBtn.addEventListener("click", () => { loadBlockedUsers(); settingsBackdrop.classList.remove("hidden"); });
  railAvatarBtn.addEventListener("click", () => { loadBlockedUsers(); settingsBackdrop.classList.remove("hidden"); });
  closeSettingsBtn.addEventListener("click", () => settingsBackdrop.classList.add("hidden"));
  settingsBackdrop.addEventListener("click", (e) => { if (e.target === settingsBackdrop) settingsBackdrop.classList.add("hidden"); });
  changeAvatarBtn.addEventListener("click", () => avatarFileInput.click());
  avatarFileInput.addEventListener("change", (e) => handleAvatarUpload(e.target.files[0]));
  changePasswordForm.addEventListener("submit", handleChangePassword);
  if (handleProfileForm) {
    handleProfileForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.token) return;
      const newHandle = normalizeHandle(handleEditInput ? handleEditInput.value : "");
      const displayName = displayNameEditInput ? displayNameEditInput.value.trim() : "";
      if (newHandle && !isValidHandle(newHandle)) {
        return showBanner("Handle must be 3-30 chars (lowercase letters, numbers, . or _).", "error");
      }
      try {
        const res = await fetch(`${state.backendUrl}/api/profile/handle`, {
          method: "PUT",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ handle: newHandle || undefined, display_name: displayName }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.detail || "Could not update profile handle");
        state.handle = data.handle || state.handle;
        state.displayName = data.display_name ?? state.displayName;
        localStorage.setItem("safemess_session", JSON.stringify({
          username: state.username,
          handle: state.handle,
          display_name: state.displayName,
          token: state.token,
        }));
        setAuthenticatedUI(true);
        showToast("Profile updated");
      } catch (err) {
        showBanner(err.message, "error");
      }
    });
  }
  if (logoutAllBtn) {
    logoutAllBtn.addEventListener("click", async () => {
      if (!state.token) return;
      try {
        await fetch(`${state.backendUrl}/api/auth/logout-all`, {
          method: "POST",
          headers: { Authorization: `Bearer ${state.token}` },
        });
      } catch {}
      logout();
      showToast("Signed out of all devices");
    });
  }
  if (deleteAccountForm) {
    deleteAccountForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.token) return;
      const pw = deletePwInput ? deletePwInput.value : "";
      if (!pw) return showBanner("Enter your password to confirm account deletion.", "error");
      if (!window.confirm(`Permanently delete @${state.handle || state.username} and all messages?`)) return;
      try {
        const res = await fetch(`${state.backendUrl}/api/profile/delete-account`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ password: pw }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.detail || "Could not delete account");
        const doomed = state.username;
        if (deletePwInput) deletePwInput.value = "";
        await deleteStoredKeyPair(doomed);
        logout();
        showToast("Account permanently deleted");
      } catch (err) {
        showBanner(err.message, "error");
      }
    });
  }

  openPaletteBtn.addEventListener("click", () => {
    paletteBackdrop.classList.remove("hidden");
    paletteInput.value = "";
    renderPalette();
    paletteInput.focus();
  });
  paletteInput.addEventListener("input", renderPalette);
  paletteBackdrop.addEventListener("click", (e) => { if (e.target === paletteBackdrop) paletteBackdrop.classList.add("hidden"); });

  closeMsgInfoBtn.addEventListener("click", () => msgInfoBackdrop.classList.add("hidden"));
  msgInfoBackdrop.addEventListener("click", (e) => { if (e.target === msgInfoBackdrop) msgInfoBackdrop.classList.add("hidden"); });
  msgSheetBackdrop.addEventListener("click", (e) => { if (e.target === msgSheetBackdrop) msgSheetBackdrop.classList.add("hidden"); });

  notificationsToggle.addEventListener("change", async () => {
    if (notificationsToggle.checked && "Notification" in window && Notification.permission === "default") {
      await Notification.requestPermission();
    }
    state.notificationsEnabled = notificationsToggle.checked;
    localStorage.setItem("safemess_notifications", String(state.notificationsEnabled));
  });
  themeToggleBtn.addEventListener("click", () => applyTheme(!document.body.classList.contains("dark")));
  darkModeToggle.addEventListener("change", () => applyTheme(darkModeToggle.checked));

  shareLinkBtn.addEventListener("click", async () => {
    await navigator.clipboard.writeText(window.location.origin).catch(() => {});
    showToast(`Copied invite link: ${window.location.origin}`);
    settingsBackdrop.classList.add("hidden");
  });

  window.addEventListener("keydown", (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
      e.preventDefault();
      paletteBackdrop.classList.toggle("hidden");
      if (!paletteBackdrop.classList.contains("hidden")) {
        paletteInput.value = "";
        renderPalette();
        paletteInput.focus();
      }
    } else if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "i") {
      e.preventDefault();
      toggleDrawerBtn.click();
    } else if (e.key === "/" && !["INPUT", "TEXTAREA"].includes(document.activeElement?.tagName)) {
      e.preventDefault();
      userSearchInput.focus();
    } else if (e.key === "Escape") {
      paletteBackdrop.classList.add("hidden");
      settingsBackdrop.classList.add("hidden");
      msgInfoBackdrop.classList.add("hidden");
      msgSheetBackdrop.classList.add("hidden");
    }
  });

  async function restoreSavedSession() {
    const raw = localStorage.getItem("safemess_session");
    if (!raw) return;
    let saved;
    try { saved = JSON.parse(raw); } catch { return; }
    if (!saved || !saved.username || !saved.token) return;

    const storedKeys = await loadStoredKeyPair(saved.username).catch(() => null);
    if (!storedKeys || !storedKeys.privateKey || !storedKeys.publicKey) {
      localStorage.removeItem("safemess_session");
      return;
    }

    state.fallbackConfig = loadStoredFallbackConfig();

    try {
      const res = await fetch(`${state.backendUrl}/api/auth/me`, {
        headers: { Authorization: `Bearer ${saved.token}` },
      });
      if (res.status === 401 || res.status === 403) {
        localStorage.removeItem("safemess_session");
        localStorage.removeItem("safemess_fallback");
        return;
      }
      if (!res.ok) throw new Error(`Server unavailable (${res.status})`);
      const me = await res.json();
      state.username = me.username;
      state.handle = me.handle || me.username;
      state.displayName = me.display_name || "";
      state.avatar = me.avatar || "";
      state.token = saved.token;
      state.keyPair = { privateKey: storedKeys.privateKey, publicKey: storedKeys.publicKey };
      state.publicKeyBase64 = storedKeys.publicKeyBase64;
      state.publicKeyFingerprint = await computeFingerprint(storedKeys.publicKeyBase64);
      persistFallbackConfig(me.fallback);

      setAuthenticatedUI(true);
      updateDebugCryptoPanel();
      refreshGoogleLinkStatus();
      loadBlockedUsers();
      connectWebSocket(state.backendUrl, state.username, state.token);
      await searchUsers();
    } catch {
      if (state.fallbackConfig?.enabled) {
        state.username = saved.username;
        state.handle = saved.handle || saved.username;
        state.displayName = saved.display_name || "";
        state.token = saved.token;
        state.keyPair = { privateKey: storedKeys.privateKey, publicKey: storedKeys.publicKey };
        state.publicKeyBase64 = storedKeys.publicKeyBase64;
        state.publicKeyFingerprint = await computeFingerprint(storedKeys.publicKeyBase64);
        setAuthenticatedUI(true);
        updateDebugCryptoPanel();
        startSupabaseFallback();
        await searchUsers();
      }
    }
  }

  restoreSavedSession();
})();
