import {
  computeFingerprint,
  decryptCiphertext,
  deriveSharedAesKey,
  encryptPlaintext,
  ensureUserKeyPair,
  generateAndStoreKeyPair,
  generateGroupAesKey,
  unwrapGroupKeyFromPeer,
  unwrapKeyPairFromBackup,
  wrapGroupKeyForPeer,
  wrapPrivateKey,
} from "./crypto.js";
import {
  addHiddenMessageKeys,
  deleteStoredKeyPair,
  loadCachedMediaForPair,
  loadChatCache,
  loadHiddenMessageKeys,
  loadStoredKeyPair,
  loadUsersCache,
  removeCachedMediaByIdsOrIvs,
  saveCachedMedia,
  saveChatCache,
  saveStoredKeyPair,
  saveUsersCache,
} from "./storage.js";
import {
  avatarColorFor,
  base64ToUint8Array,
  buildWsUrl,
  detectBackendUrl,
  formatBytes,
  formatLocalDateKey,
  formatLocalDateTime,
  formatLocalTime,
  isValidHandle,
  normalizeHandle,
  parseMediaPayload,
  previewTextFor,
  safeAttachmentDataUrl,
  safeDownloadName,
  safeImageDataUrl,
  safeVideoMime,
} from "./utils.js";

const QUICK_REACTIONS = ["👍", "🎯", "👀", "✓", "⚡"];
const sharedKeyCache = new Map();

async function getOrDerivePeerCrypto(publicKeyB64) {
  const hit = sharedKeyCache.get(publicKeyB64);
  if (hit) return hit;
  const [fingerprint, sharedSecretKey] = await Promise.all([
    computeFingerprint(publicKeyB64),
    deriveSharedAesKey(state.keyPair.privateKey, publicKeyB64),
  ]);
  const entry = { fingerprint, sharedSecretKey };
  sharedKeyCache.set(publicKeyB64, entry);
  return entry;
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
    fullUsersSnapshot: [],
    groups: [],
    groupInvites: [],
    activeGroup: null,
    activeGroupKey: null,
    activeGroupRawBytes: null,
    activeGroupMembers: [],
    expandedGroupIds: new Set(),
    editingGroupId: null,
    pendingCreateGroupAvatar: "",
    chatSelectMode: false,
    selectedChats: new Set(),
    pinnedChats: new Set(),
    hiddenChats: new Set(),
    hiddenChatPin: "",
    dataSaverEnabled: localStorage.getItem("safemess_data_saver") !== "false",
    activeHubTab: "reminders",
    sidebarFilter: "all",
    threadSearchQuery: "",
    showOnlineStatus: true,
    disappearTimerSecs: 0,
    scheduledMessages: [],
    appLocked: false,
    selectedMsgKeys: new Set(),
    hiddenMsgKeys: new Set(),
    newAnimatedKeys: new Set(),
    pendingSignupAvatar: "",
    avatarPickTarget: "profile",
    mediaGallery: [],
    viewerIndex: 0,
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
  const sidebarMyAvatarBtn = document.getElementById("sidebarMyAvatarBtn");
  const sidebarMyAvatarText = document.getElementById("sidebarMyAvatarText");
  const authAvatarPickBtn = document.getElementById("authAvatarPickBtn");
  const authAvatarPreview = document.getElementById("authAvatarPreview");
  const authAvatarStatus = document.getElementById("authAvatarStatus");
  const openPaletteBtn = document.getElementById("openPaletteBtn");
  const openSettingsBtn = document.getElementById("openSettingsBtn");
  const lockAppNowBtn = document.getElementById("lockAppNowBtn");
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
  const disappearPill = document.getElementById("disappearPill");
  const disappearPillLabel = document.getElementById("disappearPillLabel");
  const sharedSecretPill = document.getElementById("sharedSecretPill");
  const toggleThreadSearchBtn = document.getElementById("toggleThreadSearchBtn");
  const toggleSelectModeBtn = document.getElementById("toggleSelectModeBtn");
  const toggleDrawerBtn = document.getElementById("toggleDrawerBtn");
  const threadHeader = document.getElementById("threadHeader");
  const selectionBar = document.getElementById("selectionBar");
  const clearSelectionBtn = document.getElementById("clearSelectionBtn");
  const selectionCountLabel = document.getElementById("selectionCountLabel");
  const selectAllMsgsBtn = document.getElementById("selectAllMsgsBtn");
  const selInfoBtn = document.getElementById("selInfoBtn");
  const selEditBtn = document.getElementById("selEditBtn");
  const selDeleteBtn = document.getElementById("selDeleteBtn");
  const groupBannerBar = document.getElementById("groupBannerBar");
  const groupBannerTitle = document.getElementById("groupBannerTitle");
  const groupRoleBadge = document.getElementById("groupRoleBadge");
  const groupPermBadge = document.getElementById("groupPermBadge");
  const groupBannerDesc = document.getElementById("groupBannerDesc");
  const groupManageBtn = document.getElementById("groupManageBtn");
  const newGroupBtn = document.getElementById("newGroupBtn");
  const groupCreateBackdrop = document.getElementById("groupCreateBackdrop");
  const closeGroupCreateBtn = document.getElementById("closeGroupCreateBtn");
  const groupCreateForm = document.getElementById("groupCreateForm");
  const groupCreateModalTitle = document.getElementById("groupCreateModalTitle");
  const groupParentIdInput = document.getElementById("groupParentIdInput");
  const groupNameInput = document.getElementById("groupNameInput");
  const groupDescInput = document.getElementById("groupDescInput");
  const groupCategorySelect = document.getElementById("groupCategorySelect");
  const groupPostPermSelect = document.getElementById("groupPostPermSelect");
  const groupSlowmodeSelect = document.getElementById("groupSlowmodeSelect");
  const groupBannerInput = document.getElementById("groupBannerInput");
  const groupManageBackdrop = document.getElementById("groupManageBackdrop");
  const closeGroupManageBtn = document.getElementById("closeGroupManageBtn");
  const groupManageTitle = document.getElementById("groupManageTitle");
  const groupAdminSettingsWrap = document.getElementById("groupAdminSettingsWrap");
  const editGroupNameInput = document.getElementById("editGroupNameInput");
  const editGroupDescInput = document.getElementById("editGroupDescInput");
  const editGroupPermSelect = document.getElementById("editGroupPermSelect");
  const editGroupSlowmodeSelect = document.getElementById("editGroupSlowmodeSelect");
  const editGroupBannerInput = document.getElementById("editGroupBannerInput");
  const saveGroupSettingsBtn = document.getElementById("saveGroupSettingsBtn");
  const addGroupMemberInput = document.getElementById("addGroupMemberInput");
  const addGroupMemberRoleSelect = document.getElementById("addGroupMemberRoleSelect");
  const addGroupMemberBtn = document.getElementById("addGroupMemberBtn");
  const editGroupAvatarBtn = document.getElementById("editGroupAvatarBtn");
  const groupAvatarPreview = document.getElementById("groupAvatarPreview");
  const groupCandidateSuggestions = document.getElementById("groupCandidateSuggestions");
  const toggleChatSelectBtn = document.getElementById("toggleChatSelectBtn");
  const chatSelectBar = document.getElementById("chatSelectBar");
  const chatSelectCount = document.getElementById("chatSelectCount");
  const chatSelPinBtn = document.getElementById("chatSelPinBtn");
  const chatSelGroupBtn = document.getElementById("chatSelGroupBtn");
  const chatSelHideBtn = document.getElementById("chatSelHideBtn");
  const chatSelDeleteBtn = document.getElementById("chatSelDeleteBtn");
  const chatSelCancelBtn = document.getElementById("chatSelCancelBtn");
  const createSubgroupFromManageBtn = document.getElementById("createSubgroupFromManageBtn");
  const groupMemberCountEl = document.getElementById("groupMemberCountEl");
  const groupMembersList = document.getElementById("groupMembersList");
  const groupAuditWrap = document.getElementById("groupAuditWrap");
  const groupAuditList = document.getElementById("groupAuditList");
  const leaveGroupBtn = document.getElementById("leaveGroupBtn");
  const deleteGroupBtn = document.getElementById("deleteGroupBtn");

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
  const scheduleMsgBtn = document.getElementById("scheduleMsgBtn");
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
  const disappearDrawerWrap = document.getElementById("disappearDrawerWrap");
  const disappearTimerSelect = document.getElementById("disappearTimerSelect");
  const scheduledDrawerWrap = document.getElementById("scheduledDrawerWrap");
  const scheduledCountEl = document.getElementById("scheduledCountEl");
  const scheduledListEl = document.getElementById("scheduledListEl");
  const scheduleBackdrop = document.getElementById("scheduleBackdrop");
  const closeScheduleBtn = document.getElementById("closeScheduleBtn");
  const scheduleMsgForm = document.getElementById("scheduleMsgForm");
  const scheduleDateTimeInput = document.getElementById("scheduleDateTimeInput");
  const onlinePrivacyToggle = document.getElementById("onlinePrivacyToggle");
  const appLockStatusText = document.getElementById("appLockStatusText");
  const appLockForm = document.getElementById("appLockForm");
  const appLockPinSetupInput = document.getElementById("appLockPinSetupInput");
  const disableAppLockBtn = document.getElementById("disableAppLockBtn");
  const registerWebAuthnBtn = document.getElementById("registerWebAuthnBtn");
  const appLockOverlay = document.getElementById("appLockOverlay");
  const appLockHandleText = document.getElementById("appLockHandleText");
  const appLockUnlockForm = document.getElementById("appLockUnlockForm");
  const appLockPinInput = document.getElementById("appLockPinInput");
  const appLockError = document.getElementById("appLockError");
  const unlockBiometricBtn = document.getElementById("unlockBiometricBtn");
  const appLockLogoutBtn = document.getElementById("appLockLogoutBtn");
  const blockPeerBtn = document.getElementById("blockPeerBtn");
  const reportPeerBtn = document.getElementById("reportPeerBtn");

  const settingsBackdrop = document.getElementById("settingsBackdrop");
  const closeSettingsBtn = document.getElementById("closeSettingsBtn");
  const settingsUsername = document.getElementById("settingsUsername");
  const avatarFileInput = document.getElementById("avatarFileInput");
  const settingsAvatarBtn = document.getElementById("settingsAvatarBtn");
  const settingsAvatarPreview = document.getElementById("settingsAvatarPreview");
  const changeAvatarBtn = document.getElementById("changeAvatarBtn");
  const mediaViewerBackdrop = document.getElementById("mediaViewerBackdrop");
  const viewerTitle = document.getElementById("viewerTitle");
  const viewerMeta = document.getElementById("viewerMeta");
  const viewerZoomBtn = document.getElementById("viewerZoomBtn");
  const viewerDownloadLink = document.getElementById("viewerDownloadLink");
  const closeMediaViewerBtn = document.getElementById("closeMediaViewerBtn");
  const viewerPrevBtn = document.getElementById("viewerPrevBtn");
  const viewerContent = document.getElementById("viewerContent");
  const viewerNextBtn = document.getElementById("viewerNextBtn");
  const avatarEditorBackdrop = document.getElementById("avatarEditorBackdrop");
  const closeAvatarEditorBtn = document.getElementById("closeAvatarEditorBtn");
  const avatarEditorCanvas = document.getElementById("avatarEditorCanvas");
  const avatarRotLeftBtn = document.getElementById("avatarRotLeftBtn");
  const avatarRotRightBtn = document.getElementById("avatarRotRightBtn");
  const avatarEditorResetBtn = document.getElementById("avatarEditorResetBtn");
  const avatarZoomRange = document.getElementById("avatarZoomRange");
  const avatarBrightRange = document.getElementById("avatarBrightRange");
  const avatarContrastRange = document.getElementById("avatarContrastRange");
  const avatarSatRange = document.getElementById("avatarSatRange");
  const cancelAvatarEditorBtn = document.getElementById("cancelAvatarEditorBtn");
  const applyAvatarEditorBtn = document.getElementById("applyAvatarEditorBtn");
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

  const activeBlobUrls = new Map();
  function getOrCreateMediaBlobUrl(cacheKey, mime, b64) {
    const existing = activeBlobUrls.get(cacheKey);
    if (existing) return existing;
    try {
      const bytes = base64ToUint8Array(b64);
      const blob = new Blob([bytes], { type: mime });
      const url = URL.createObjectURL(blob);
      activeBlobUrls.set(cacheKey, url);
      return url;
    } catch {
      return "";
    }
  }
  function revokeAllMediaBlobs() {
    for (const url of activeBlobUrls.values()) {
      try { URL.revokeObjectURL(url); } catch {}
    }
    activeBlobUrls.clear();
  }

  function msgKeyOf(msg) {
    if (!msg) return "";
    const numId = Number(msg.id);
    if (numId > 0) return `id:${numId}`;
    if (msg.iv) return `iv:${msg.iv}`;
    return `tmp:${msg.id || msg.timestamp || ""}`;
  }

  function hiddenKeysForMsg(msg) {
    const keys = [];
    const numId = Number(msg?.id);
    if (numId > 0) keys.push(`id:${numId}`);
    if (msg?.iv) keys.push(`iv:${msg.iv}`);
    return keys;
  }

  function isMsgHidden(msg) {
    if (hiddenKeysForMsg(msg).some((k) => state.hiddenMsgKeys.has(k))) return true;
    if (msg?.expires_at) {
      const iso = String(msg.expires_at).replace(" ", "T") + (String(msg.expires_at).endsWith("Z") ? "" : "Z");
      const ms = Date.parse(iso);
      if (!Number.isNaN(ms) && ms <= Date.now()) return true;
    }
    return false;
  }

  function formatDisappearLabel(secs) {
    if (!secs || secs <= 0) return "";
    if (secs < 3600) return `${Math.round(secs / 60)}m`;
    if (secs < 86400) return `${Math.round(secs / 3600)}h`;
    return `${Math.round(secs / 86400)}d`;
  }

  function syncDisappearUI() {
    const label = formatDisappearLabel(state.disappearTimerSecs);
    if (disappearPill) {
      disappearPill.classList.toggle("hidden", !label || !state.recipient);
      if (disappearPillLabel) disappearPillLabel.textContent = label;
    }
    if (disappearTimerSelect) {
      disappearTimerSelect.value = String(state.disappearTimerSecs || 0);
    }
    if (disappearDrawerWrap) {
      disappearDrawerWrap.classList.toggle("hidden", !state.recipient);
    }
  }

  function loadDisappearTimerFor(user1, user2) {
    if (!user1 || !user2) return 0;
    const pair = [user1, user2].sort().join("::");
    const raw = Number(localStorage.getItem(`safemess_disappear::${pair}`) || 0);
    return Number.isFinite(raw) && raw > 0 ? raw : 0;
  }

  function getAppLockConfig(username = state.username) {
    if (!username) return null;
    try {
      const raw = localStorage.getItem(`safemess_applock::${username}`);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      return parsed && parsed.salt && parsed.pinHash ? parsed : null;
    } catch {
      return null;
    }
  }

  async function hashPinWithSalt(pin, saltHex) {
    const data = new TextEncoder().encode(`${saltHex}:${pin}`);
    const digest = await crypto.subtle.digest("SHA-256", data);
    return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
  }

  function refreshAppLockSettingsUI() {
    const cfg = getAppLockConfig();
    const enabled = Boolean(cfg);
    lockAppNowBtn?.classList.toggle("hidden", !enabled);
    disableAppLockBtn?.classList.toggle("hidden", !enabled);
    if (appLockStatusText) {
      appLockStatusText.textContent = !enabled
        ? "App Lock is off."
        : cfg.credIdB64
          ? "App Lock active (PIN + Biometric Passkey ready)."
          : "App Lock active (PIN protection enabled).";
    }
    const canWebAuthn = enabled && Boolean(window.PublicKeyCredential) && window.isSecureContext;
    registerWebAuthnBtn?.classList.toggle("hidden", !canWebAuthn);
    if (registerWebAuthnBtn && cfg?.credIdB64) {
      registerWebAuthnBtn.textContent = "🪪 Re-register Biometric / Passkey";
    } else if (registerWebAuthnBtn) {
      registerWebAuthnBtn.textContent = "🪪 Enable Biometric / Passkey Unlock";
    }
  }

  function lockAppNow() {
    const cfg = getAppLockConfig();
    if (!cfg || !appLockOverlay) return;
    state.appLocked = true;
    if (appLockPinInput) appLockPinInput.value = "";
    appLockError?.classList.add("hidden");
    if (appLockHandleText) {
      appLockHandleText.textContent = `@${state.handle || state.username} · Verify biometrics or PIN`;
    }
    unlockBiometricBtn?.classList.toggle("hidden", !(cfg.credIdB64 && window.PublicKeyCredential && window.isSecureContext));
    appLockOverlay.classList.remove("hidden");
    appLockPinInput?.focus();
  }

  function unlockAppNow() {
    state.appLocked = false;
    appLockOverlay?.classList.add("hidden");
    if (appLockPinInput) appLockPinInput.value = "";
    appLockError?.classList.add("hidden");
  }

  async function purgeExpiredLocalMessages() {
    if (!state.username || !state.recipient || !state.messages.length) return;
    const now = Date.now();
    const expired = state.messages.filter((m) => {
      if (!m?.expires_at) return false;
      const iso = String(m.expires_at).replace(" ", "T") + (String(m.expires_at).endsWith("Z") ? "" : "Z");
      const ms = Date.parse(iso);
      return !Number.isNaN(ms) && ms <= now;
    });
    if (!expired.length) return;
    const expKeys = new Set(expired.map((m) => msgKeyOf(m)));
    const pair = [state.username, state.recipient].sort().join("::");
    const mediaIds = expired.map((m) => Number(m.id)).filter((v) => v > 0);
    const mediaIvs = expired.map((m) => m.iv).filter(Boolean);
    state.messages = state.messages.filter((m) => !expKeys.has(msgKeyOf(m)));
    expKeys.forEach((k) => state.selectedMsgKeys.delete(k));
    renderMessages();
    if (mediaIds.length || mediaIvs.length) {
      await removeCachedMediaByIdsOrIvs(pair, mediaIds, mediaIvs).catch(() => {});
    }
  }

  let expirySweepTimer = setInterval(() => { purgeExpiredLocalMessages(); }, 10000);

  function setSqAvatar(el, username, avatarDataUrl) {
    if (!el) return;
    el.innerHTML = "";
    const targetParent = el.parentElement;
    if (avatarDataUrl) {
      const img = document.createElement("img");
      img.src = avatarDataUrl;
      img.alt = username || "avatar";
      el.appendChild(img);
      if (targetParent && (targetParent.classList.contains("rail-avatar") || targetParent.classList.contains("sidebar-self-avatar"))) {
        targetParent.style.background = "transparent";
      } else {
        el.style.background = "transparent";
      }
    } else {
      const bg = avatarColorFor(username);
      if (targetParent && (targetParent.classList.contains("rail-avatar") || targetParent.classList.contains("sidebar-self-avatar"))) {
        targetParent.style.background = bg;
      } else {
        el.style.background = bg;
      }
      el.textContent = (username || "?").slice(0, 2).toUpperCase();
    }
  }

  function syncOwnAvatarViews() {
    setSqAvatar(railAvatarText, state.username, state.avatar);
    setSqAvatar(sidebarMyAvatarText, state.username, state.avatar);
    setSqAvatar(settingsAvatarPreview, state.username, state.avatar);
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

  function maybeNotify(sender, text) {
    if (!state.notificationsEnabled) return;
    if ("Notification" in window && Notification.permission === "granted" && document.hidden) {
      new Notification(`safeMess: ${sender}`, { body: text });
    }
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

  // ---------- UI Rendering ----------

  function setAuthenticatedUI(authenticated) {
    if (authenticated) {
      authView.classList.add("hidden");
      workspaceView.classList.remove("hidden");
      settingsUsername.textContent = state.handle ? `@${state.handle}` : `@${state.username}`;
      myHandleChip.textContent = state.handle ? `@${state.handle}` : `@${state.username}`;
      if (handleEditInput) handleEditInput.value = state.handle || state.username || "";
      if (displayNameEditInput) displayNameEditInput.value = state.displayName || "";
      syncOwnAvatarViews();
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

  function formatDateHeading(ts) {
    if (!ts) return "Today";
    const dayStr = formatLocalDateKey(ts);
    if (!dayStr) return "Today";
    const today = formatLocalDateKey(new Date());
    if (dayStr === today) return "Today";
    const yest = formatLocalDateKey(new Date(Date.now() - 86400000));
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
        card.querySelector(".mono-muted").textContent = formatLocalTime(pm.timestamp);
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

  function getSelectedMessages() {
    if (!state.selectedMsgKeys.size) return [];
    return state.messages.filter((m) => !isMsgHidden(m) && state.selectedMsgKeys.has(msgKeyOf(m)));
  }

  function updateSelectionBar() {
    const selected = getSelectedMessages();
    const count = selected.length;
    const inSel = count > 0;
    messagesList.classList.toggle("selection-active", inSel);
    if (!inSel) {
      selectionBar.classList.add("hidden");
      threadHeader.classList.remove("hidden");
      return;
    }
    threadHeader.classList.add("hidden");
    selectionBar.classList.remove("hidden");
    selectionCountLabel.textContent = `${count} selected`;

    const visibleList = getDisplayedMessages();
    selectAllMsgsBtn.textContent = count >= visibleList.length && visibleList.length > 0 ? "Clear" : "Select All";

    if (count === 1) {
      const only = selected[0];
      const isMine = only.sender === state.username;
      const media = !only.isError ? parseMediaPayload(only.text) : null;
      selInfoBtn.classList.remove("hidden");
      selEditBtn.classList.toggle("hidden", !(isMine && !media && Number(only.id) > 0));
    } else {
      selInfoBtn.classList.add("hidden");
      selEditBtn.classList.add("hidden");
    }
    selDeleteBtn.classList.remove("hidden");
  }

  function syncSelectionVisuals() {
    const rows = messagesList.querySelectorAll(".msg-row[data-msg-key]");
    for (const row of rows) {
      const key = row.dataset.msgKey;
      row.classList.toggle("selected", Boolean(key && state.selectedMsgKeys.has(key)));
    }
    updateSelectionBar();
  }

  function clearSelection() {
    if (!state.selectedMsgKeys.size) return;
    state.selectedMsgKeys.clear();
    syncSelectionVisuals();
  }

  function toggleMessageSelection(msg) {
    const key = msgKeyOf(msg);
    if (!key) return;
    if (state.selectedMsgKeys.has(key)) state.selectedMsgKeys.delete(key);
    else state.selectedMsgKeys.add(key);
    syncSelectionVisuals();
  }

  function getDisplayedMessages() {
    const q = state.threadSearchQuery.trim().toLowerCase();
    return state.messages.filter((m) => {
      if (isMsgHidden(m)) return false;
      if (q && !previewTextFor(m).toLowerCase().includes(q)) return false;
      return true;
    });
  }

  function openMediaViewerForMsg(targetMsg) {
    const gallery = [];
    for (const m of state.messages) {
      if (m.isError || isMsgHidden(m)) continue;
      const media = parseMediaPayload(m.text);
      if (media && (media.kind === "image" || media.kind === "video")) {
        gallery.push({ msg: m, media });
      }
    }
    if (!gallery.length) return;
    const targetKey = msgKeyOf(targetMsg);
    const idx = gallery.findIndex((item) => msgKeyOf(item.msg) === targetKey);
    state.mediaGallery = gallery;
    state.viewerIndex = idx >= 0 ? idx : 0;
    renderMediaViewer();
    mediaViewerBackdrop.classList.remove("hidden");
  }

  function openProfilePhotoViewer(title, avatarDataUrl) {
    if (!mediaViewerBackdrop || !viewerContent) return;
    viewerTitle.textContent = title || "Profile Photo";
    viewerMeta.textContent = "Profile Photo";
    viewerPrevBtn?.classList.add("hidden");
    viewerNextBtn?.classList.add("hidden");
    viewerZoomBtn?.classList.add("hidden");
    viewerContent.innerHTML = "";
    const safeUrl = safeImageDataUrl(avatarDataUrl);
    if (safeUrl) {
      const img = document.createElement("img");
      img.src = safeUrl;
      img.alt = title || "Profile Photo";
      img.style.maxWidth = "90vw";
      img.style.maxHeight = "80vh";
      img.style.borderRadius = "16px";
      img.style.objectFit = "contain";
      viewerContent.appendChild(img);
      if (viewerDownloadLink) viewerDownloadLink.href = safeUrl;
    } else {
      const circle = document.createElement("div");
      circle.className = "sq-avatar-lg";
      circle.style.width = "180px";
      circle.style.height = "180px";
      circle.style.fontSize = "56px";
      setSqAvatar(circle, title || "?", "");
      viewerContent.appendChild(circle);
    }
    mediaViewerBackdrop.classList.remove("hidden");
  }

  function renderMediaViewer() {
    const item = state.mediaGallery[state.viewerIndex];
    if (!item) return closeMediaViewer();
    const { msg, media } = item;
    const isVideo = media.kind === "video";
    viewerTitle.textContent = safeDownloadName(media.name, isVideo ? "Video" : "Photo");
    const who = msg.sender === state.username ? "You" : `@${msg.sender}`;
    const ts = msg.timestamp ? formatLocalDateTime(msg.timestamp).slice(0, 16) : "";
    viewerMeta.textContent = `${who}${ts ? " · " + ts : ""} (${state.viewerIndex + 1}/${state.mediaGallery.length})`;
    viewerPrevBtn.classList.toggle("hidden", state.mediaGallery.length <= 1);
    viewerNextBtn.classList.toggle("hidden", state.mediaGallery.length <= 1);
    viewerZoomBtn.classList.toggle("hidden", isVideo);

    viewerContent.innerHTML = "";
    if (isVideo) {
      const safeMime = safeVideoMime(media.mime);
      const url = getOrCreateMediaBlobUrl(`v_${msgKeyOf(msg)}`, safeMime, media.data);
      const vid = document.createElement("video");
      vid.controls = true;
      vid.autoplay = true;
      vid.playsInline = true;
      if (url) vid.src = url;
      viewerDownloadLink.href = url || "#";
      viewerDownloadLink.download = safeDownloadName(media.name, "safemess-video.mp4");
      viewerContent.appendChild(vid);
    } else {
      const dataUrl = safeImageDataUrl(media.mime, media.data);
      const img = document.createElement("img");
      if (dataUrl) img.src = dataUrl;
      img.alt = safeDownloadName(media.name, "Photo");
      img.addEventListener("click", () => img.classList.toggle("zoomed"));
      viewerDownloadLink.href = dataUrl || "#";
      viewerDownloadLink.download = safeDownloadName(media.name, "safemess-photo.jpg");
      viewerContent.appendChild(img);
    }
  }

  function closeMediaViewer() {
    mediaViewerBackdrop.classList.add("hidden");
    viewerContent.innerHTML = "";
    state.mediaGallery = [];
  }

  function renderMessages() {
    const q = state.threadSearchQuery.trim().toLowerCase();
    const list = getDisplayedMessages();

    threadMatchCount.textContent = `${list.length} match${list.length === 1 ? "" : "es"}`;
    updateRightDrawerLists();

    const nearBottom = (messagesList.scrollHeight - messagesList.scrollTop - messagesList.clientHeight) < 90;
    messagesList.innerHTML = "";
    if (list.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent = q
        ? `No messages matching "${state.threadSearchQuery}".`
        : `No messages with ${state.recipient || "this user"} yet. Say hello!`;
      messagesList.appendChild(empty);
      updateSelectionBar();
      return;
    }

    const streamInner = document.createElement("div");
    streamInner.className = "stream-inner";

    let lastDate = "";
    for (let i = 0; i < list.length; i += 1) {
      const msg = list[i];
      const prevMsg = i > 0 ? list[i - 1] : null;
      const nextMsg = i < list.length - 1 ? list[i + 1] : null;
      const dateHeading = formatDateHeading(msg.timestamp);
      const showDivider = dateHeading !== lastDate;
      if (showDivider) {
        lastDate = dateHeading;
        const div = document.createElement("div");
        div.className = "date-divider";
        const pill = document.createElement("span");
        pill.className = "date-divider-pill";
        pill.textContent = dateHeading;
        div.appendChild(pill);
        streamInner.appendChild(div);
      }

      const nextDateHeading = nextMsg ? formatDateHeading(nextMsg.timestamp) : "";
      const isFirstInGroup = showDivider || !prevMsg || prevMsg.sender !== msg.sender || Boolean(msg.reply_to_id);
      const isLastInGroup = !nextMsg || nextMsg.sender !== msg.sender || Boolean(nextMsg.reply_to_id) || nextDateHeading !== dateHeading;
      streamInner.appendChild(buildMessageElement(msg, isFirstInGroup, isLastInGroup));
    }

    messagesList.appendChild(streamInner);
    state.newAnimatedKeys.clear();
    updateSelectionBar();
    if (nearBottom || list.length <= 25) {
      messagesList.scrollTop = messagesList.scrollHeight;
    }
  }

  function buildMessageElement(msg, isFirstInGroup, isLastInGroup) {
    const isSent = msg.sender === state.username;
    const media = !msg.isError ? parseMediaPayload(msg.text) : null;
    const numericId = Number(msg.id) > 0 ? Number(msg.id) : null;
    const msgKey = msgKeyOf(msg);
    const shortTs = formatLocalTime(msg.timestamp);

    const row = document.createElement("div");
    row.className = `msg-row ${isSent ? "mine" : "theirs"}${isFirstInGroup ? " first-in-group" : ""}${isLastInGroup ? " last-in-group" : ""}${state.selectedMsgKeys.has(msgKey) ? " selected" : ""}${state.newAnimatedKeys.has(msgKey) ? " new-anim" : ""}`;
    row.dataset.msgId = String(msg.id);
    row.dataset.msgKey = msgKey;

    const checkBtn = document.createElement("button");
    checkBtn.type = "button";
    checkBtn.className = "msg-select-check";
    checkBtn.textContent = "✓";
    checkBtn.setAttribute("aria-label", "Select message");
    checkBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      toggleMessageSelection(msg);
    });
    row.appendChild(checkBtn);

    const col = document.createElement("div");
    col.className = "bubble-col";

    const bubble = document.createElement("div");
    bubble.className = "msg-bubble";

    // Hover action toolbar
    if (!msg.isError) {
      const bar = document.createElement("div");
      bar.className = "msg-hover-bar";
      if (numericId) {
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
      }

      const addBtn = (label, title, fn) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "hover-btn";
        b.textContent = label;
        b.title = title;
        b.addEventListener("click", (e) => { e.stopPropagation(); fn(); });
        bar.appendChild(b);
      };
      addBtn("☑", "Select", () => toggleMessageSelection(msg));
      if (numericId) {
        addBtn("↩", "Quote reply", () => startReply(msg));
        if (!media) addBtn("⧉", "Copy", () => copyMessageText(msg.text));
        addBtn("📌", msg.pinned ? "Unpin" : "Pin", () => togglePin(numericId));
        addBtn("ⓘ", "Message Info", () => openMsgInfoModal(msg));
        if (isSent && !media) addBtn("✎", "Edit", () => startEditingMessage(numericId, msg.text));
      }
      const canModDelete = Boolean(
        state.activeGroup &&
        (state.activeGroup.my_role === "owner" ||
          (state.activeGroup.my_role === "admin" && msg.sender !== state.activeGroup.owner))
      );
      addBtn("🗑", (isSent || canModDelete) ? "Delete" : "Remove for me", () => deleteSelectedMessages([msg]));
      bubble.appendChild(bar);
    }

    // Touch-hold + context menu + tap-to-toggle while selecting
    if (!msg.isError) {
      let pressTimer = null;
      row.addEventListener("pointerdown", (e) => {
        if (e.button === 2 || e.target.closest("button, a, video")) return;
        pressTimer = setTimeout(() => {
          pressTimer = null;
          openMsgSheet(msg);
        }, 420);
      });
      const cancelPress = () => { if (pressTimer) { clearTimeout(pressTimer); pressTimer = null; } };
      row.addEventListener("pointerup", cancelPress);
      row.addEventListener("pointermove", cancelPress);
      row.addEventListener("pointercancel", cancelPress);
      row.addEventListener("click", (e) => {
        if (state.selectedMsgKeys.size > 0 && !e.target.closest(".msg-hover-bar")) {
          e.preventDefault();
          e.stopPropagation();
          toggleMessageSelection(msg);
        }
      });
      row.addEventListener("contextmenu", (e) => { e.preventDefault(); openMsgSheet(msg); });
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
        bubble.appendChild(quote);
      }
    }

    if (media && media.kind === "image") {
      const dataUrl = safeImageDataUrl(media.mime, media.data);
      const img = document.createElement("img");
      if (dataUrl) img.src = dataUrl;
      img.alt = safeDownloadName(media.name, "Photo");
      img.className = "chat-media-img";
      img.addEventListener("click", (e) => {
        if (state.selectedMsgKeys.size > 0) return;
        e.stopPropagation();
        if (dataUrl) openMediaViewerForMsg(msg);
      });
      bubble.appendChild(img);
    } else if (media && media.kind === "video") {
      const safeMime = safeVideoMime(media.mime);
      const blobUrl = getOrCreateMediaBlobUrl(`v_${msgKey}`, safeMime, media.data);
      const card = document.createElement("div");
      card.className = "chat-video-card";
      const thumb = document.createElement("video");
      thumb.className = "chat-video-thumb";
      thumb.muted = true;
      thumb.preload = "metadata";
      if (blobUrl) thumb.src = blobUrl;
      const overlay = document.createElement("div");
      overlay.className = "chat-video-overlay";
      const play = document.createElement("div");
      play.className = "video-play-circle";
      play.textContent = "▶";
      const lbl = document.createElement("div");
      lbl.className = "chat-video-label truncate-text";
      lbl.textContent = `${safeDownloadName(media.name, "Video")} · ${formatBytes(media.size || 0)}`;
      overlay.append(play, lbl);
      card.append(thumb, overlay);
      card.addEventListener("click", (e) => {
        if (state.selectedMsgKeys.size > 0) return;
        e.stopPropagation();
        openMediaViewerForMsg(msg);
      });
      bubble.appendChild(card);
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
      bubble.appendChild(card);
    } else {
      const txtEl = document.createElement("div");
      txtEl.className = `msg-text${msg.isError ? " decrypt-error" : ""}`;
      if (msg.isError) txtEl.textContent = msg.text;
      else renderFormattedBody(txtEl, msg.text, numericId);
      bubble.appendChild(txtEl);
    }

    // Corner-tucked timestamp, pin, ephemeral timer, edited & delivery ticks inside bubble
    const metaRow = document.createElement("div");
    metaRow.className = "msg-meta-row";
    if (msg.expires_at) {
      const expEl = document.createElement("span");
      expEl.textContent = "⏱";
      expEl.title = `Disappears at ${msg.expires_at}`;
      metaRow.appendChild(expEl);
    }
    if (msg.pinned) {
      const pinEl = document.createElement("span");
      pinEl.className = "msg-pin-tag";
      pinEl.textContent = "📌";
      pinEl.title = "Pinned message";
      metaRow.appendChild(pinEl);
    }
    const tsEl = document.createElement("span");
    tsEl.textContent = `${msg.edited ? "edited · " : ""}${shortTs}`;
    metaRow.appendChild(tsEl);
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
      metaRow.appendChild(tick);
    }
    bubble.appendChild(metaRow);
    col.appendChild(bubble);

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
        pill.addEventListener("click", (e) => { e.stopPropagation(); toggleReaction(numericId, emoji); });
        reactBar.appendChild(pill);
      }
      col.appendChild(reactBar);
    }

    row.appendChild(col);
    return row;
  }

  function appendMessageBubble(msg) {
    const k = msgKeyOf(msg);
    if (k) state.newAnimatedKeys.add(k);
    state.messages.push(msg);
    renderMessages();
    messagesList.scrollTop = messagesList.scrollHeight;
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
    if (state.activeGroup) {
      const res = await fetch(`${state.backendUrl}/api/groups/${state.activeGroup.id}/messages/${msgId}/react`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({ emoji }),
      });
      if (res.ok) {
        const data = await res.json();
        state.messages = state.messages.map((m) => (Number(m.id) === msgId ? { ...m, reactions: data.reactions } : m));
        renderMessages();
      }
      return;
    }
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
    if (state.activeGroup) {
      const res = await fetch(`${state.backendUrl}/api/groups/${state.activeGroup.id}/messages/${msgId}/pin`, {
        method: "POST",
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (res.ok) {
        const data = await res.json();
        state.messages = state.messages.map((m) => (Number(m.id) === msgId ? { ...m, pinned: data.pinned } : m));
        renderMessages();
        showToast("Updated pinned messages");
      }
      return;
    }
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
      ["Sent", info.sent_at && info.sent_at !== "Just now" ? formatLocalDateTime(info.sent_at) : "Just now"],
      ["Delivered (✓✓)", info.delivered_at ? formatLocalDateTime(info.delivered_at) : "Pending"],
      ["Seen (✓✓)", info.seen_at ? formatLocalDateTime(info.seen_at) : "Not seen yet"],
      ["Edited", info.edited ? "Yes" : "No"],
      ["Pinned", info.pinned ? "Yes" : "No"],
      ...(info.expires_at || msg.expires_at ? [["Disappears", formatLocalDateTime(info.expires_at || msg.expires_at)]] : []),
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
    const isSent = msg.sender === state.username;
    const media = parseMediaPayload(msg.text);

    msgSheetReactions.innerHTML = "";
    if (numericId) {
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
      msgSheetReactions.classList.remove("hidden");
    } else {
      msgSheetReactions.classList.add("hidden");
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

    addAction("☑ Select Multiple Messages", () => toggleMessageSelection(msg));
    addAction("⏰ Convert -> Reminder", () => convertMessageTo(msg, "reminder"));
    addAction("✅ Convert -> Task", () => convertMessageTo(msg, "task"));
    addAction("📅 Convert -> Calendar Event", () => convertMessageTo(msg, "calendar_event"));
    addAction("📌 Convert -> Pinned Note", () => convertMessageTo(msg, "pinned_note"));
    if (numericId) {
      addAction("↩ Quote Reply", () => startReply(msg));
      if (!media) addAction("⧉ Copy Text", () => copyMessageText(msg.text));
      addAction("ⓘ Message Info (Sent / Delivered / Seen)", () => openMsgInfoModal(msg));
      addAction(msg.pinned ? "📌 Unpin Message" : "📌 Pin Message", () => togglePin(numericId));
      if (isSent && !media) addAction("✎ Edit Message", () => startEditingMessage(numericId, msg.text));
    }
    const canModDelete = Boolean(
      state.activeGroup &&
      (state.activeGroup.my_role === "owner" ||
        (state.activeGroup.my_role === "admin" && msg.sender !== state.activeGroup.owner))
    );
    addAction((isSent || canModDelete) ? "🗑 Delete Message" : "🗑 Remove for Me", () => deleteSelectedMessages([msg]), true);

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
    const target = state.messages.find((m) => Number(m.id) === Number(id));
    if (target) return deleteSelectedMessages([target]);
  }

  async function deleteSelectedMessages(targets = getSelectedMessages()) {
    if (!targets.length) return;
    const pair = state.recipient ? [state.username, state.recipient].sort().join("::") : "";
    const doomedKeys = new Set();
    const hiddenToPersist = [];
    const mediaIds = [];
    const mediaIvs = [];
    let failedServer = 0;

    for (const msg of targets) {
      const mk = msgKeyOf(msg);
      const numId = Number(msg.id);
      const isMine = msg.sender === state.username;
      const canModDelete = Boolean(
        state.activeGroup &&
        (state.activeGroup.my_role === "owner" ||
          (state.activeGroup.my_role === "admin" && msg.sender !== state.activeGroup.owner))
      );
      if (state.activeGroup && numId > 0 && (isMine || canModDelete)) {
        try {
          const res = await fetch(`${state.backendUrl}/api/groups/${state.activeGroup.id}/messages/${numId}`, {
            method: "DELETE",
            headers: { Authorization: `Bearer ${state.token}` },
          });
          if (!res.ok && res.status !== 404) throw new Error("Failed");
        } catch {
          failedServer += 1;
          continue;
        }
      } else if (!state.activeGroup && isMine && numId > 0) {
        try {
          const res = await fetch(`${state.backendUrl}/api/messages/${numId}`, {
            method: "DELETE",
            headers: { Authorization: `Bearer ${state.token}` },
          });
          if (!res.ok && res.status !== 404) throw new Error("Failed");
        } catch {
          failedServer += 1;
          continue;
        }
      }
      hiddenToPersist.push(...hiddenKeysForMsg(msg));
      doomedKeys.add(mk);
      if (numId > 0) mediaIds.push(numId);
      if (msg.iv) mediaIvs.push(msg.iv);
    }

    if (pair && hiddenToPersist.length) {
      hiddenToPersist.forEach((k) => state.hiddenMsgKeys.add(k));
      await addHiddenMessageKeys(pair, hiddenToPersist).catch(() => {});
    }
    if (pair && (mediaIds.length || mediaIvs.length)) {
      await removeCachedMediaByIdsOrIvs(pair, mediaIds, mediaIvs).catch(() => {});
    }

    if (doomedKeys.size) {
      state.messages = state.messages.filter((m) => !doomedKeys.has(msgKeyOf(m)));
      doomedKeys.forEach((k) => state.selectedMsgKeys.delete(k));
      renderMessages();
      showToast(doomedKeys.size === 1 ? "Message removed" : `${doomedKeys.size} messages removed`);
    }
    if (failedServer > 0) {
      showBanner(`Could not delete ${failedServer} sent message(s). Check connection.`, "error");
    }
  }

  function renderGroupTreeNodes(parentId, depth, childrenMap) {
    const nodes = childrenMap.get(parentId || 0) || [];
    for (const grp of nodes) {
      const hasKids = (childrenMap.get(grp.id) || []).length > 0;
      const isExpanded = state.expandedGroupIds.has(grp.id);
      const row = document.createElement("div");
      row.className = `tree-group-row${state.activeGroup?.id === grp.id ? " active" : ""}`;
      row.style.paddingLeft = `${10 + depth * 16}px`;

      const toggle = document.createElement("button");
      toggle.type = "button";
      toggle.className = "tree-toggle-btn";
      toggle.textContent = hasKids ? (isExpanded ? "▾" : "▸") : "•";
      toggle.addEventListener("click", (e) => {
        e.stopPropagation();
        if (!hasKids) return;
        if (isExpanded) state.expandedGroupIds.delete(grp.id);
        else state.expandedGroupIds.add(grp.id);
        renderUserResults(state.allUsers);
      });

      const title = document.createElement("span");
      title.className = "user-name-txt";
      title.textContent = `${grp.name}${grp.post_permission === "admins_only" ? " 🔒" : ""}`;

      row.append(toggle, title);
      if (grp.my_role === "owner" || grp.my_role === "admin") {
        const subBtn = document.createElement("button");
        subBtn.type = "button";
        subBtn.className = "tree-sub-btn";
        subBtn.textContent = "+ Sub";
        subBtn.title = `Create subgroup inside ${grp.name}`;
        subBtn.addEventListener("click", (e) => {
          e.stopPropagation();
          openGroupCreateModal(grp.id, grp.name);
        });
        row.appendChild(subBtn);
      }

      row.addEventListener("click", () => openGroupChat(grp.id));
      userResultsList.appendChild(row);

      if (hasKids && isExpanded) {
        renderGroupTreeNodes(grp.id, depth + 1, childrenMap);
      }
    }
  }

  function loadChatPrefs() {
    if (!state.username) return;
    try {
      const p = JSON.parse(localStorage.getItem(`safemess_pinned_${state.username}`) || "[]");
      state.pinnedChats = new Set(Array.isArray(p) ? p : []);
    } catch { state.pinnedChats = new Set(); }
    state.hiddenChatPin = localStorage.getItem(`safemess_hidden_pin_${state.username}`) || "";
    try {
      const s = JSON.parse(localStorage.getItem(`safemess_hidden_set_${state.username}`) || "null");
      if (Array.isArray(s)) {
        state.hiddenChats = new Set(s);
      } else {
        const legacy = JSON.parse(localStorage.getItem(`safemess_hidden_${state.username}`) || "{}");
        const keys = legacy && typeof legacy === "object" ? Object.keys(legacy) : [];
        state.hiddenChats = new Set(keys);
        if (!state.hiddenChatPin && keys.length) {
          state.hiddenChatPin = String(legacy[keys[0]] || "");
          saveChatPrefs();
        }
      }
    } catch { state.hiddenChats = new Set(); }
  }

  function saveChatPrefs() {
    if (!state.username) return;
    localStorage.setItem(`safemess_pinned_${state.username}`, JSON.stringify([...state.pinnedChats]));
    localStorage.setItem(`safemess_hidden_set_${state.username}`, JSON.stringify([...state.hiddenChats]));
    localStorage.setItem(`safemess_hidden_pin_${state.username}`, state.hiddenChatPin || "");
  }

  function updateChatSelectBar() {
    if (!chatSelectBar) return;
    chatSelectBar.classList.toggle("hidden", !state.chatSelectMode);
    if (chatSelectCount) chatSelectCount.textContent = `${state.selectedChats.size} selected`;
  }

  function renderUserResults(users) {
    state.allUsers = users;
    loadChatPrefs();
    userResultsList.innerHTML = "";

    const q = userSearchInput.value.trim();
    const isSecretPinMatch = Boolean(state.hiddenChatPin && q === state.hiddenChatPin);

    if (isSecretPinMatch) {
      const hidHead = document.createElement("div");
      hidHead.className = "drawer-section-label";
      hidHead.style.padding = "6px 10px 2px";
      hidHead.textContent = "🔒 Hidden Chats";
      userResultsList.appendChild(hidHead);
    }

    if (!isSecretPinMatch && state.groupInvites.length) {
      const invHead = document.createElement("div");
      invHead.className = "drawer-section-label";
      invHead.style.padding = "6px 10px 2px";
      invHead.textContent = `Group Invites (${state.groupInvites.length})`;
      userResultsList.appendChild(invHead);

      for (const inv of state.groupInvites) {
        const card = document.createElement("div");
        card.className = "user-item";
        card.style.flexDirection = "column";
        card.style.alignItems = "stretch";
        card.style.gap = "6px";
        const top = document.createElement("div");
        top.textContent = `${inv.name} · Invited by @${inv.invited_by}`;
        top.style.fontSize = "12px";
        top.style.fontWeight = "600";
        const btns = document.createElement("div");
        btns.style.display = "flex";
        btns.style.gap = "6px";
        const acc = document.createElement("button");
        acc.type = "button";
        acc.className = "btn-primary";
        acc.style.flex = "1";
        acc.textContent = "Accept";
        acc.addEventListener("click", async () => {
          const r = await fetch(`${state.backendUrl}/api/groups/${inv.id}/invites/respond`, {
            method: "POST",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
            body: JSON.stringify({ accept: true }),
          });
          if (r.ok) { await loadGroups(); showToast(`Joined ${inv.name}`); }
        });
        const dec = document.createElement("button");
        dec.type = "button";
        dec.className = "btn-secondary";
        dec.style.flex = "1";
        dec.textContent = "Decline";
        dec.addEventListener("click", async () => {
          const r = await fetch(`${state.backendUrl}/api/groups/${inv.id}/invites/respond`, {
            method: "POST",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
            body: JSON.stringify({ accept: false }),
          });
          if (r.ok) { await loadGroups(); showToast("Invite declined"); }
        });
        btns.append(acc, dec);
        card.append(top, btns);
        userResultsList.appendChild(card);
      }
    }

    if (!isSecretPinMatch && state.groups.length && (state.sidebarFilter === "groups" || state.sidebarFilter === "all")) {
      const grpHead = document.createElement("div");
      grpHead.className = "drawer-section-label";
      grpHead.style.padding = "6px 10px 2px";
      grpHead.textContent = "Groups & Subgroups";
      userResultsList.appendChild(grpHead);

      const childrenMap = new Map();
      const idSet = new Set(state.groups.map((g) => g.id));
      for (const g of state.groups) {
        const pid = g.parent_group_id && idSet.has(g.parent_group_id) ? g.parent_group_id : 0;
        if (!childrenMap.has(pid)) childrenMap.set(pid, []);
        childrenMap.get(pid).push(g);
      }
      renderGroupTreeNodes(0, 0, childrenMap);
    }

    if (state.sidebarFilter === "groups") {
      if (!state.groups.length) {
        const empty = document.createElement("div");
        empty.className = "empty-list";
        empty.textContent = "No groups yet. Click + Group to create one.";
        userResultsList.appendChild(empty);
      }
      return;
    }

    const filtered = users
      .filter((u) => {
        const isHidden = state.hiddenChats.has(u.username);
        if (isSecretPinMatch) return isHidden;
        if (isHidden) return false;
        return state.sidebarFilter === "online" ? u.online : true;
      })
      .sort((a, b) => Number(state.pinnedChats.has(b.username)) - Number(state.pinnedChats.has(a.username)));
    if (!filtered.length) {
      const empty = document.createElement("div");
      empty.className = "empty-list";
      empty.textContent = q ? "No matching people." : "No other users yet.";
      userResultsList.appendChild(empty);
      return;
    }

    for (const user of filtered) {
      const btn = document.createElement("button");
      btn.type = "button";
      const isSel = state.selectedChats.has(user.username);
      btn.className = `user-item${user.username === state.recipient ? " active" : ""}${isSel ? " selected-chat" : ""}`;
      if (isSel) btn.style.outline = "2px solid var(--accent)";

      const left = document.createElement("div");
      left.className = "user-left";
      const av = document.createElement("div");
      av.className = "sq-avatar-sm";
      av.style.cursor = "zoom-in";
      setSqAvatar(av, user.username, user.avatar);
      av.addEventListener("click", (e) => {
        e.stopPropagation();
        openProfilePhotoViewer(user.display_name || `@${user.handle || user.username}`, user.avatar);
      });
      const nameSpan = document.createElement("span");
      nameSpan.className = "user-name-txt";
      const h = user.handle || user.username;
      const pinPrefix = state.pinnedChats.has(user.username) ? "📌 " : "";
      const hidPrefix = state.hiddenChats.has(user.username) ? "🔒 " : "";
      nameSpan.textContent = `${pinPrefix}${hidPrefix}` + (user.display_name ? `${user.display_name} (@${h})` : `@${h}`);
      left.appendChild(av);
      left.appendChild(nameSpan);

      const dot = document.createElement("span");
      dot.className = `status-dot${user.online ? " online" : ""}`;
      btn.appendChild(left);
      btn.appendChild(dot);
      btn.addEventListener("click", () => {
        if (state.chatSelectMode) {
          if (state.selectedChats.has(user.username)) state.selectedChats.delete(user.username);
          else state.selectedChats.add(user.username);
          updateChatSelectBar();
          renderUserResults(state.allUsers);
        } else {
          selectRecipientAndLoadChat(user.username);
        }
      });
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
    state.showOnlineStatus = data.show_online_status !== false;
    if (onlinePrivacyToggle) onlinePrivacyToggle.checked = state.showOnlineStatus;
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
    refreshAppLockSettingsUI();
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

      if (mode === "register" && state.pendingSignupAvatar && data?.token) {
        try {
          const avRes = await fetch(`${state.backendUrl}/api/profile/avatar`, {
            method: "PUT",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${data.token}` },
            body: JSON.stringify({ avatar: state.pendingSignupAvatar }),
          });
          if (avRes.ok) {
            data.avatar = state.pendingSignupAvatar;
          }
        } catch {}
        state.pendingSignupAvatar = "";
        if (authAvatarPreview) {
          authAvatarPreview.innerHTML = "+";
          authAvatarPreview.style.background = "";
        }
        if (authAvatarStatus) authAvatarStatus.textContent = "Click circle to upload, crop, rotate & adjust";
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
    state.disappearTimerSecs = 0;
    syncDisappearUI();
    state.messages = [];
    state.selectedMsgKeys.clear();
    state.hiddenMsgKeys.clear();
    state.newAnimatedKeys.clear();
    unlockAppNow();
    revokeAllMediaBlobs();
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
    sharedKeyCache.clear();
    passwordInput.value = "";
    activePeerLabel.textContent = "Select a conversation";
    peerSubStatus.textContent = "Choose someone from the sidebar";
    setAuthenticatedUI(false);
    updateDebugCryptoPanel();
    hideBanner();
  }

  const avatarEditorState = {
    img: null,
    targetMode: "profile",
    zoom: 1,
    offsetX: 0,
    offsetY: 0,
    rotationDeg: 0,
    brightness: 100,
    contrast: 100,
    saturation: 100,
  };

  function drawAvatarEditorCanvas() {
    if (!avatarEditorCanvas || !avatarEditorState.img) return;
    const ctx = avatarEditorCanvas.getContext("2d");
    const size = avatarEditorCanvas.width;
    const img = avatarEditorState.img;
    ctx.clearRect(0, 0, size, size);
    ctx.save();
    ctx.fillStyle = "#090f17";
    ctx.fillRect(0, 0, size, size);

    ctx.filter = `brightness(${avatarEditorState.brightness}%) contrast(${avatarEditorState.contrast}%) saturate(${avatarEditorState.saturation}%)`;
    const baseScale = Math.max(size / img.width, size / img.height);
    const scale = baseScale * avatarEditorState.zoom;

    ctx.translate(size / 2 + avatarEditorState.offsetX, size / 2 + avatarEditorState.offsetY);
    ctx.rotate((avatarEditorState.rotationDeg * Math.PI) / 180);
    ctx.scale(scale, scale);
    ctx.drawImage(img, -img.width / 2, -img.height / 2);
    ctx.restore();
  }

  function resetAvatarEditorControls() {
    avatarEditorState.zoom = 1;
    avatarEditorState.offsetX = 0;
    avatarEditorState.offsetY = 0;
    avatarEditorState.rotationDeg = 0;
    avatarEditorState.brightness = 100;
    avatarEditorState.contrast = 100;
    avatarEditorState.saturation = 100;
    if (avatarZoomRange) avatarZoomRange.value = "1";
    if (avatarBrightRange) avatarBrightRange.value = "100";
    if (avatarContrastRange) avatarContrastRange.value = "100";
    if (avatarSatRange) avatarSatRange.value = "100";
    drawAvatarEditorCanvas();
  }

  function openAvatarEditor(file, targetMode = "profile") {
    if (!file) return;
    if (file.size > 10 * 1024 * 1024) {
      return showBanner("Image too large (max 10 MB).", "error");
    }
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => showBanner("Invalid image file.", "error");
      img.onload = () => {
        avatarEditorState.img = img;
        avatarEditorState.targetMode = targetMode;
        resetAvatarEditorControls();
        avatarEditorBackdrop.classList.remove("hidden");
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  }

  async function saveEditedAvatar() {
    if (!avatarEditorState.img) return;
    const outCanvas = document.createElement("canvas");
    outCanvas.width = 160;
    outCanvas.height = 160;
    const outCtx = outCanvas.getContext("2d");
    const size = 160;
    const ratio = size / avatarEditorCanvas.width;
    const img = avatarEditorState.img;
    outCtx.save();
    outCtx.filter = `brightness(${avatarEditorState.brightness}%) contrast(${avatarEditorState.contrast}%) saturate(${avatarEditorState.saturation}%)`;
    const baseScale = Math.max(size / img.width, size / img.height);
    const scale = baseScale * avatarEditorState.zoom;
    outCtx.translate(size / 2 + avatarEditorState.offsetX * ratio, size / 2 + avatarEditorState.offsetY * ratio);
    outCtx.rotate((avatarEditorState.rotationDeg * Math.PI) / 180);
    outCtx.scale(scale, scale);
    outCtx.drawImage(img, -img.width / 2, -img.height / 2);
    outCtx.restore();

    const dataUrl = outCanvas.toDataURL("image/jpeg", 0.84);
    avatarEditorBackdrop.classList.add("hidden");

    if (avatarEditorState.targetMode === "create_group") {
      state.pendingCreateGroupAvatar = dataUrl;
      const preview = document.getElementById("createGroupAvatarPreview");
      if (preview) setSqAvatar(preview, document.getElementById("groupNameInput")?.value || "G", dataUrl);
      showToast("Group photo ready");
      return;
    }

    if (avatarEditorState.targetMode === "group" && state.editingGroupId) {
      try {
        const res = await fetch(`${state.backendUrl}/api/groups/${state.editingGroupId}`, {
          method: "PUT",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({ avatar_data: dataUrl }),
        });
        if (!res.ok) throw new Error("Failed to save group photo");
        if (groupAvatarPreview) setSqAvatar(groupAvatarPreview, state.activeGroup?.name || "G", dataUrl);
        await loadGroups();
        if (state.activeGroup && state.activeGroup.id === state.editingGroupId) {
          await openGroupChat(state.editingGroupId);
        }
        showToast("Group profile photo updated");
      } catch (err) {
        showBanner(err.message, "error");
      }
      return;
    }

    if (avatarEditorState.targetMode === "signup" || !state.token) {
      state.pendingSignupAvatar = dataUrl;
      setSqAvatar(authAvatarPreview, usernameInput.value || "U", dataUrl);
      if (authAvatarStatus) authAvatarStatus.textContent = "Profile photo ready (click circle to re-edit)";
      showToast("Profile photo prepared for sign-up");
      return;
    }

    try {
      const res = await fetch(`${state.backendUrl}/api/profile/avatar`, {
        method: "PUT",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({ avatar: dataUrl }),
      });
      if (!res.ok) throw new Error("Failed to save profile picture");
      state.avatar = dataUrl;
      syncOwnAvatarViews();
      showToast("Profile picture updated");
    } catch (err) {
      showBanner(err.message, "error");
    }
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
    loadChatPrefs();
    const q = userSearchInput.value.trim();
    if (state.hiddenChatPin && q === state.hiddenChatPin) {
      userSearchInput.value = "";
      openHiddenChatsVault();
      return;
    }
    if (state.transportMode === "supabase") {
      try {
        const data = await callSupabaseRelay("search_users", { query: q });
        const users = data.users || [];
        if (!q) {
          state.fullUsersSnapshot = users;
          saveUsersCache(state.username, users).catch(() => {});
        }
        renderUserResults(users);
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
      const users = data.users || [];
      if (!q) {
        state.fullUsersSnapshot = users;
        saveUsersCache(state.username, users).catch(() => {});
      }
      renderUserResults(users);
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

      if (msg.type === "group_updated") {
        loadGroups();
        if (state.activeGroup && Number(msg.group_id) === Number(state.activeGroup.id)) {
          openGroupChat(state.activeGroup.id);
        }
        return;
      }

      if (msg.type === "group_invite") {
        loadGroups();
        showToast(`Group invite from @${msg.invited_by}: ${msg.group_name}`);
        return;
      }

      if (msg.type === "group_message") {
        const gm = msg.message;
        if (gm && state.activeGroup && Number(gm.group_id) === Number(state.activeGroup.id) && state.activeGroupKey) {
          if (gm.sender === state.username) {
            const exists = state.messages.some((m) => Number(m.id) === Number(gm.id) || (gm.iv && m.iv === gm.iv));
            if (exists) return;
          }
          try {
            const plaintext = await decryptCiphertext(state.activeGroupKey, gm.ciphertext, gm.iv);
            appendMessageBubble({
              id: gm.id,
              sender: gm.sender,
              text: plaintext,
              timestamp: gm.timestamp,
              edited: gm.edited,
              reactions: gm.reactions || {},
              pinned: Boolean(gm.pinned),
              reply_to_id: gm.reply_to_id || null,
              expires_at: gm.expires_at || null,
              iv: gm.iv,
            });
          } catch {}
        } else if (gm && gm.sender !== state.username) {
          showToast(`New group message from @${gm.sender}`);
        }
        return;
      }

      if (msg.type === "group_message_deleted") {
        if (state.activeGroup && Number(msg.group_id) === Number(state.activeGroup.id)) {
          state.messages = state.messages.filter((m) => Number(m.id) !== Number(msg.id));
          renderMessages();
        }
        return;
      }

      if (msg.type === "group_message_pinned") {
        if (state.activeGroup && Number(msg.group_id) === Number(state.activeGroup.id)) {
          state.messages = state.messages.map((m) => (Number(m.id) === Number(msg.id) ? { ...m, pinned: Boolean(msg.pinned) } : m));
          renderMessages();
        }
        return;
      }

      if (msg.type === "group_message_reaction") {
        if (state.activeGroup && Number(msg.group_id) === Number(state.activeGroup.id)) {
          state.messages = state.messages.map((m) => (Number(m.id) === Number(msg.id) ? { ...m, reactions: msg.reactions || {} } : m));
          renderMessages();
        }
        return;
      }

      if (msg.type === "scheduled_sent") {
        const sid = Number(msg.scheduled_id);
        state.scheduledMessages = state.scheduledMessages.filter((s) => Number(s.id) !== sid);
        renderScheduledList();
        const delivered = msg.message;
        if (delivered && delivered.recipient === state.recipient && state.sharedSecretKey) {
          try {
            const plaintext = await decryptCiphertext(state.sharedSecretKey, delivered.ciphertext, delivered.iv);
            appendMessageBubble({
              id: delivered.id,
              sender: delivered.sender,
              text: plaintext,
              timestamp: delivered.timestamp,
              reply_to_id: delivered.reply_to_id || null,
              expires_at: delivered.expires_at || null,
              iv: delivered.iv,
            });
          } catch {}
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
            await saveCachedMedia(pair, msg.id, msg.sender, plaintext, msg.timestamp, msg.iv || "");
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
            expires_at: msg.expires_at || null,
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
    state.activeGroup = null;
    state.activeGroupKey = null;
    state.activeGroupRawBytes = null;
    groupBannerBar?.classList.add("hidden");
    hideBanner();
    cancelEditing();
    cancelReply();
    clearSelection();
    revokeAllMediaBlobs();
    try {
      const pair = [state.username, recipient].sort().join("::");
      state.hiddenMsgKeys = await loadHiddenMessageKeys(pair);
      const cached = await loadChatCache(pair);

      // 1. Render instantly from local IndexedDB cache if available
      if (cached && cached.peerPublicKey) {
        const peerCrypto = await getOrDerivePeerCrypto(cached.peerPublicKey);
        state.recipient = recipient;
        state.recipientAvatar = cached.peerAvatar || "";
        state.recipientFingerprint = peerCrypto.fingerprint;
        state.sharedSecretKey = peerCrypto.sharedSecretKey;
        state.messages = (Array.isArray(cached.messages) ? cached.messages : []).filter((m) => !isMsgHidden(m));
        activePeerLabel.textContent = state.recipient;
        peerSubStatus.textContent = "End-to-end encrypted";
        peerStatusDot.className = "status-dot online";
        drawerPeerName.textContent = state.recipient;
        drawerPeerFp.textContent = state.recipientFingerprint;
        setSqAvatar(drawerPeerAvatar, state.recipient, state.recipientAvatar);
        toggleThreadSearchBtn.classList.remove("hidden");
        toggleSelectModeBtn?.classList.remove("hidden");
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

      const peerCrypto = await getOrDerivePeerCrypto(keyData.public_key);
      state.recipient = keyData.username;
      state.recipientAvatar = keyData.avatar || "";
      state.disappearTimerSecs = loadDisappearTimerFor(state.username, keyData.username);
      syncDisappearUI();
      state.recipientFingerprint = peerCrypto.fingerprint;
      state.sharedSecretKey = peerCrypto.sharedSecretKey;

      activePeerLabel.textContent = state.recipient;
      peerSubStatus.textContent = "End-to-end encrypted";
      peerStatusDot.className = "status-dot online";
      drawerPeerName.textContent = state.recipient;
      drawerPeerFp.textContent = state.recipientFingerprint;
      setSqAvatar(drawerPeerAvatar, state.recipient, state.recipientAvatar);
      toggleThreadSearchBtn.classList.remove("hidden");
      toggleSelectModeBtn?.classList.remove("hidden");
      attachBtn.disabled = false;
      messageInput.disabled = false;
      messageInput.placeholder = `Message ${state.recipient}...`;
      if (scheduleMsgBtn) scheduleMsgBtn.disabled = false;
      sendBtn.disabled = false;
      scheduledDrawerWrap?.classList.remove("hidden");
      loadScheduledMessages(state.recipient);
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
            await saveCachedMedia(pair, item.id, item.sender, plaintext, item.timestamp, item.iv || "");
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
            expires_at: item.expires_at || null,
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

      const mergedItems = Array.from(byId.values())
        .filter((m) => !isMsgHidden(m))
        .sort((a, b) => (a.timestamp || "").localeCompare(b.timestamp || ""));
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

  async function sendEncryptedPayload({ recipient, ciphertext, iv, isMedia = false, replyToId = null, clientMsgId, expiresInSeconds = null }) {
    const expSecs = expiresInSeconds && Number(expiresInSeconds) > 0 ? Number(expiresInSeconds) : null;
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
        expires_at: expSecs ? new Date(Date.now() + expSecs * 1000).toISOString().slice(0, 19).replace("T", " ") : null,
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
        ...(expSecs ? { expires_in_seconds: expSecs } : {}),
      };
      state.ws.send(JSON.stringify(wirePayload));
      return {
        id: `local_${Date.now()}`,
        timestamp: new Date().toISOString().slice(0, 19),
        expires_at: expSecs ? new Date(Date.now() + expSecs * 1000).toISOString().slice(0, 19).replace("T", " ") : null,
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
          ...(expSecs ? { expires_in_seconds: expSecs } : {}),
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data?.message) {
        return {
          id: data.message.id || `srv_${Date.now()}`,
          timestamp: data.message.timestamp || new Date().toISOString().slice(0, 19),
          expires_at: data.message.expires_at || (expSecs ? new Date(Date.now() + expSecs * 1000).toISOString().slice(0, 19).replace("T", " ") : null),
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
        expires_at: expSecs ? new Date(Date.now() + expSecs * 1000).toISOString().slice(0, 19).replace("T", " ") : null,
      };
    }
    throw new Error("Server unreachable — reconnecting.");
  }

  async function handleSendMessage(event) {
    event.preventDefault();
    const plaintext = messageInput.value.trim();
    if (!plaintext) return;

    if (state.activeGroup && state.activeGroupKey) {
      try {
        const { ciphertext, iv } = await encryptPlaintext(state.activeGroupKey, plaintext);
        const replyId = state.replyingTo && Number(state.replyingTo.id) > 0 ? Number(state.replyingTo.id) : null;
        const res = await fetch(`${state.backendUrl}/api/groups/${state.activeGroup.id}/messages`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
          body: JSON.stringify({
            ciphertext,
            iv,
            is_media: false,
            reply_to_id: replyId,
            expires_in_seconds: state.disappearTimerSecs || null,
          }),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.detail || "Failed to send group message");
        const m = data.message;
        const exists = state.messages.some((x) => Number(x.id) === Number(m.id));
        if (!exists) {
          appendMessageBubble({
            id: m.id,
            sender: m.sender,
            text: plaintext,
            timestamp: m.timestamp,
            reply_to_id: replyId,
            expires_at: m.expires_at || null,
            iv,
          });
        }
        cancelReply();
        messageInput.value = "";
      } catch (err) {
        showBanner(err.message || "Group send failed", "error");
      }
      return;
    }

    if (!state.sharedSecretKey || !state.recipient) return;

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
        expiresInSeconds: state.disappearTimerSecs || null,
      });
      appendMessageBubble({
        id: sentMeta.id,
        sender: state.username,
        text: plaintext,
        timestamp: sentMeta.timestamp,
        reply_to_id: replyId,
        expires_at: sentMeta.expires_at || null,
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
          const maxDim = state.dataSaverEnabled ? 1024 : 2048;
          const quality = state.dataSaverEnabled ? 0.68 : 0.94;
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
          resolve(canvas.toDataURL("image/jpeg", quality).split(",")[1]);
        };
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });
  }

  async function handleAttachmentSelected(file) {
    if (!file || !state.sharedSecretKey || !state.recipient) return;
    const isImage = file.type.startsWith("image/");
    const isVideo = file.type.startsWith("video/");
    if (!isImage && file.size > 4.5 * 1024 * 1024) {
      return showBanner("File or video too large (max 4.5 MB encrypted limit).", "error");
    }
    if (isImage && file.size > 10 * 1024 * 1024) {
      return showBanner("Image too large (max 10 MB).", "error");
    }

    try {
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
        kind: isImage ? "image" : (isVideo ? "video" : "file"),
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
        expiresInSeconds: state.disappearTimerSecs || null,
      });
      const msgId = sentMeta.id;
      const localTs = sentMeta.timestamp;
      const pair = [state.username, state.recipient].sort().join("::");
      await saveCachedMedia(pair, msgId, state.username, envelope, localTs, iv);

      appendMessageBubble({
        id: msgId,
        sender: state.username,
        text: envelope,
        timestamp: localTs,
        expires_at: sentMeta.expires_at || null,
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
        if (mode === "register" && state.pendingSignupAvatar && data?.token) {
        try {
          const avRes = await fetch(`${state.backendUrl}/api/profile/avatar`, {
            method: "PUT",
            headers: { "Content-Type": "application/json", Authorization: `Bearer ${data.token}` },
            body: JSON.stringify({ avatar: state.pendingSignupAvatar }),
          });
          if (avRes.ok) {
            data.avatar = state.pendingSignupAvatar;
          }
        } catch {}
        state.pendingSignupAvatar = "";
        if (authAvatarPreview) {
          authAvatarPreview.innerHTML = "+";
          authAvatarPreview.style.background = "";
        }
        if (authAvatarStatus) authAvatarStatus.textContent = "Click circle to upload, crop, rotate & adjust";
      }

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

  const launchAvatarPicker = (targetMode) => {
    state.avatarPickTarget = targetMode;
    avatarFileInput.value = "";
    avatarFileInput.click();
  };

  openSettingsBtn.addEventListener("click", () => { loadBlockedUsers(); settingsBackdrop.classList.remove("hidden"); });
  railAvatarBtn.addEventListener("click", () => launchAvatarPicker("profile"));
  sidebarMyAvatarBtn?.addEventListener("click", () => launchAvatarPicker("profile"));
  settingsAvatarBtn?.addEventListener("click", () => launchAvatarPicker("profile"));
  authAvatarPickBtn?.addEventListener("click", () => launchAvatarPicker("signup"));
  changeAvatarBtn.addEventListener("click", () => launchAvatarPicker("profile"));
  avatarFileInput.addEventListener("change", (e) => {
    const file = e.target.files?.[0];
    if (file) openAvatarEditor(file, state.avatarPickTarget || "profile");
  });

  // Multi-select toolbar events
  toggleSelectModeBtn?.addEventListener("click", () => {
    const list = getDisplayedMessages();
    if (state.selectedMsgKeys.size > 0) {
      clearSelection();
    } else if (list.length > 0) {
      toggleMessageSelection(list[list.length - 1]);
    }
  });
  clearSelectionBtn?.addEventListener("click", clearSelection);
  selectAllMsgsBtn?.addEventListener("click", () => {
    const list = getDisplayedMessages().filter((m) => !m.isError);
    if (!list.length) return;
    if (state.selectedMsgKeys.size >= list.length) {
      state.selectedMsgKeys.clear();
    } else {
      list.forEach((m) => {
        const k = msgKeyOf(m);
        if (k) state.selectedMsgKeys.add(k);
      });
    }
    syncSelectionVisuals();
  });
  selInfoBtn?.addEventListener("click", () => {
    const selected = getSelectedMessages();
    if (selected.length === 1) {
      openMsgInfoModal(selected[0]);
      clearSelection();
    }
  });
  selEditBtn?.addEventListener("click", () => {
    const selected = getSelectedMessages();
    if (selected.length === 1) {
      const m = selected[0];
      if (m.sender === state.username && Number(m.id) > 0 && !parseMediaPayload(m.text)) {
        startEditingMessage(Number(m.id), m.text);
        clearSelection();
      }
    }
  });
  selDeleteBtn?.addEventListener("click", () => deleteSelectedMessages());

  // Media Viewer events
  closeMediaViewerBtn?.addEventListener("click", closeMediaViewer);
  mediaViewerBackdrop?.addEventListener("click", (e) => {
    if (e.target === mediaViewerBackdrop || e.target.classList.contains("media-viewer-stage")) closeMediaViewer();
  });
  viewerPrevBtn?.addEventListener("click", (e) => {
    e.stopPropagation();
    if (state.mediaGallery.length > 1) {
      state.viewerIndex = (state.viewerIndex - 1 + state.mediaGallery.length) % state.mediaGallery.length;
      renderMediaViewer();
    }
  });
  viewerNextBtn?.addEventListener("click", (e) => {
    e.stopPropagation();
    if (state.mediaGallery.length > 1) {
      state.viewerIndex = (state.viewerIndex + 1) % state.mediaGallery.length;
      renderMediaViewer();
    }
  });
  viewerZoomBtn?.addEventListener("click", () => {
    const img = viewerContent?.querySelector("img");
    if (img) img.classList.toggle("zoomed");
  });

  // Avatar Crop/Rotate/Adjust Editor events
  if (avatarEditorCanvas) {
    let dragStart = null;
    avatarEditorCanvas.addEventListener("pointerdown", (e) => {
      dragStart = { x: e.clientX, y: e.clientY, ox: avatarEditorState.offsetX, oy: avatarEditorState.offsetY };
      try { avatarEditorCanvas.setPointerCapture(e.pointerId); } catch {}
    });
    avatarEditorCanvas.addEventListener("pointermove", (e) => {
      if (!dragStart) return;
      avatarEditorState.offsetX = Math.max(-180, Math.min(180, dragStart.ox + (e.clientX - dragStart.x)));
      avatarEditorState.offsetY = Math.max(-180, Math.min(180, dragStart.oy + (e.clientY - dragStart.y)));
      drawAvatarEditorCanvas();
    });
    const endDrag = () => { dragStart = null; };
    avatarEditorCanvas.addEventListener("pointerup", endDrag);
    avatarEditorCanvas.addEventListener("pointercancel", endDrag);
  }
  avatarRotLeftBtn?.addEventListener("click", () => { avatarEditorState.rotationDeg = (avatarEditorState.rotationDeg - 90) % 360; drawAvatarEditorCanvas(); });
  avatarRotRightBtn?.addEventListener("click", () => { avatarEditorState.rotationDeg = (avatarEditorState.rotationDeg + 90) % 360; drawAvatarEditorCanvas(); });
  avatarEditorResetBtn?.addEventListener("click", resetAvatarEditorControls);
  avatarZoomRange?.addEventListener("input", () => { avatarEditorState.zoom = Number(avatarZoomRange.value) || 1; drawAvatarEditorCanvas(); });
  avatarBrightRange?.addEventListener("input", () => { avatarEditorState.brightness = Number(avatarBrightRange.value) || 100; drawAvatarEditorCanvas(); });
  avatarContrastRange?.addEventListener("input", () => { avatarEditorState.contrast = Number(avatarContrastRange.value) || 100; drawAvatarEditorCanvas(); });
  avatarSatRange?.addEventListener("input", () => { avatarEditorState.saturation = Number(avatarSatRange.value) || 100; drawAvatarEditorCanvas(); });
  closeAvatarEditorBtn?.addEventListener("click", () => avatarEditorBackdrop.classList.add("hidden"));
  cancelAvatarEditorBtn?.addEventListener("click", () => avatarEditorBackdrop.classList.add("hidden"));
  applyAvatarEditorBtn?.addEventListener("click", saveEditedAvatar);
  avatarEditorBackdrop?.addEventListener("click", (e) => { if (e.target === avatarEditorBackdrop) avatarEditorBackdrop.classList.add("hidden"); });

  closeSettingsBtn.addEventListener("click", () => settingsBackdrop.classList.add("hidden"));
  settingsBackdrop.addEventListener("click", (e) => { if (e.target === settingsBackdrop) settingsBackdrop.classList.add("hidden"); });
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

  // Privacy Controls: Disappearing Messages, Online Status, App Lock & WebAuthn Biometrics
  disappearTimerSelect?.addEventListener("change", () => {
    if (!state.username || !state.recipient) return;
    const secs = Number(disappearTimerSelect.value) || 0;
    state.disappearTimerSecs = secs;
    const pair = [state.username, state.recipient].sort().join("::");
    if (secs > 0) localStorage.setItem(`safemess_disappear::${pair}`, String(secs));
    else localStorage.removeItem(`safemess_disappear::${pair}`);
    syncDisappearUI();
    showToast(secs > 0 ? `Disappearing messages set to ${formatDisappearLabel(secs)}` : "Disappearing messages turned off");
  });

  onlinePrivacyToggle?.addEventListener("change", async () => {
    if (!state.token) return;
    const nextVal = Boolean(onlinePrivacyToggle.checked);
    try {
      const res = await fetch(`${state.backendUrl}/api/profile/privacy`, {
        method: "PUT",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({ show_online_status: nextVal }),
      });
      if (!res.ok) throw new Error("Failed to update online privacy");
      state.showOnlineStatus = nextVal;
      showToast(nextVal ? "Online status visible to peers" : "Online status hidden from peers");
    } catch (err) {
      onlinePrivacyToggle.checked = state.showOnlineStatus;
      showBanner(err.message || "Could not update privacy setting", "error");
    }
  });

  lockAppNowBtn?.addEventListener("click", lockAppNow);
  appLockLogoutBtn?.addEventListener("click", () => logout());

  appLockForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!state.username) return;
    const pin = (appLockPinSetupInput?.value || "").trim();
    if (!/^\d{4,12}$/.test(pin)) {
      return showBanner("App Lock PIN must be 4–12 digits.", "error");
    }
    const existing = getAppLockConfig();
    const salt = Array.from(crypto.getRandomValues(new Uint8Array(12))).map((b) => b.toString(16).padStart(2, "0")).join("");
    const pinHash = await hashPinWithSalt(pin, salt);
    localStorage.setItem(`safemess_applock::${state.username}`, JSON.stringify({
      salt,
      pinHash,
      credIdB64: existing?.credIdB64 || "",
    }));
    if (appLockPinSetupInput) appLockPinSetupInput.value = "";
    refreshAppLockSettingsUI();
    showToast("App Lock PIN saved");
  });

  disableAppLockBtn?.addEventListener("click", () => {
    if (!state.username) return;
    localStorage.removeItem(`safemess_applock::${state.username}`);
    unlockAppNow();
    refreshAppLockSettingsUI();
    showToast("App Lock disabled");
  });

  registerWebAuthnBtn?.addEventListener("click", async () => {
    const cfg = getAppLockConfig();
    if (!cfg || !window.PublicKeyCredential || !window.isSecureContext) return;
    try {
      const challenge = crypto.getRandomValues(new Uint8Array(32));
      const userId = new TextEncoder().encode(state.username);
      const cred = await navigator.credentials.create({
        publicKey: {
          challenge,
          rp: { name: "safeMess", id: window.location.hostname },
          user: { id: userId, name: state.handle || state.username, displayName: state.displayName || state.username },
          pubKeyCredParams: [{ type: "public-key", alg: -7 }, { type: "public-key", alg: -257 }],
          authenticatorSelection: { authenticatorAttachment: "platform", userVerification: "required" },
          timeout: 60000,
        },
      });
      if (!cred?.rawId) throw new Error("No passkey credential returned");
      const bytes = new Uint8Array(cred.rawId);
      let bin = "";
      for (let i = 0; i < bytes.length; i += 1) bin += String.fromCharCode(bytes[i]);
      cfg.credIdB64 = btoa(bin);
      localStorage.setItem(`safemess_applock::${state.username}`, JSON.stringify(cfg));
      refreshAppLockSettingsUI();
      showToast("Biometric / Passkey unlock enabled");
    } catch (err) {
      showBanner(`Biometric setup canceled or unsupported: ${err.message}`, "error");
    }
  });

  appLockUnlockForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const cfg = getAppLockConfig();
    if (!cfg) return unlockAppNow();
    const pin = (appLockPinInput?.value || "").trim();
    const candidateHash = await hashPinWithSalt(pin, cfg.salt);
    if (candidateHash === cfg.pinHash) {
      unlockAppNow();
    } else if (appLockError) {
      appLockError.textContent = "Incorrect PIN. Try again.";
      appLockError.classList.remove("hidden");
    }
  });

  unlockBiometricBtn?.addEventListener("click", async () => {
    const cfg = getAppLockConfig();
    if (!cfg?.credIdB64 || !window.PublicKeyCredential) return;
    try {
      const rawId = base64ToUint8Array(cfg.credIdB64);
      await navigator.credentials.get({
        publicKey: {
          challenge: crypto.getRandomValues(new Uint8Array(32)),
          allowCredentials: [{ id: rawId, type: "public-key" }],
          userVerification: "required",
          timeout: 60000,
        },
      });
      unlockAppNow();
    } catch (err) {
      if (appLockError) {
        appLockError.textContent = `Biometric check failed: ${err.message}`;
        appLockError.classList.remove("hidden");
      }
    }
  });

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
    } else if (e.key === "ArrowLeft" && !mediaViewerBackdrop.classList.contains("hidden")) {
      viewerPrevBtn?.click();
    } else if (e.key === "ArrowRight" && !mediaViewerBackdrop.classList.contains("hidden")) {
      viewerNextBtn?.click();
    } else if (e.key === "Escape") {
      paletteBackdrop.classList.add("hidden");
      settingsBackdrop.classList.add("hidden");
      msgInfoBackdrop.classList.add("hidden");
      scheduleBackdrop?.classList.add("hidden");
      msgSheetBackdrop.classList.add("hidden");
      avatarEditorBackdrop?.classList.add("hidden");
      if (!mediaViewerBackdrop?.classList.contains("hidden")) closeMediaViewer();
      else if (state.selectedMsgKeys.size > 0) clearSelection();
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
    state.username = saved.username;
    state.handle = saved.handle || saved.username;
    state.displayName = saved.display_name || "";
    state.token = saved.token;
    state.keyPair = { privateKey: storedKeys.privateKey, publicKey: storedKeys.publicKey };
    state.publicKeyBase64 = storedKeys.publicKeyBase64;
    state.publicKeyFingerprint = await computeFingerprint(storedKeys.publicKeyBase64);
    setAuthenticatedUI(true);
    refreshAppLockSettingsUI();
    if (getAppLockConfig(saved.username)) lockAppNow();
    updateDebugCryptoPanel();
    const cachedUsers = await loadUsersCache(saved.username).catch(() => null);
    if (Array.isArray(cachedUsers) && cachedUsers.length) {
      renderUserResults(cachedUsers);
    }

    try {
      const res = await fetch(`${state.backendUrl}/api/auth/me`, {
        headers: { Authorization: `Bearer ${saved.token}` },
      });
      if (res.status === 401 || res.status === 403) {
        await logout();
        return;
      }
      if (!res.ok) throw new Error(`Server unavailable (${res.status})`);
      const me = await res.json();
      state.username = me.username;
      state.handle = me.handle || me.username;
      state.displayName = me.display_name || "";
      state.avatar = me.avatar || "";
      state.showOnlineStatus = me.show_online_status !== false;
      if (onlinePrivacyToggle) onlinePrivacyToggle.checked = state.showOnlineStatus;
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
      await loadGroups();
      await searchUsers();
    } catch {
      if (state.fallbackConfig?.enabled) {
        startSupabaseFallback();
        await searchUsers();
      }
    }
  }

  async function loadScheduledMessages(peer) {
    if (!state.token || !peer) return;
    try {
      const res = await fetch(`${state.backendUrl}/api/messages/scheduled?peer=${encodeURIComponent(peer)}`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) return;
      const data = await res.json();
      const rawList = Array.isArray(data.scheduled) ? data.scheduled : [];
      const decoded = [];
      for (const item of rawList) {
        let preview = "[Encrypted]";
        if (state.sharedSecretKey) {
          try {
            const plain = await decryptCiphertext(state.sharedSecretKey, item.ciphertext, item.iv);
            const media = parseMediaPayload(plain);
            preview = media ? (media.name || media.kind || "Attachment") : plain;
          } catch {}
        }
        decoded.push({ ...item, preview });
      }
      state.scheduledMessages = decoded;
      renderScheduledList();
    } catch {}
  }

  function renderScheduledList() {
    if (!scheduledListEl || !scheduledCountEl) return;
    const list = state.scheduledMessages || [];
    scheduledCountEl.textContent = String(list.length);
    scheduledListEl.innerHTML = "";
    if (!list.length) {
      scheduledListEl.innerHTML = '<p class="muted-small">No scheduled messages.</p>';
      return;
    }
    for (const item of list) {
      const card = document.createElement("div");
      card.className = "scheduled-card";
      const infoWrap = document.createElement("div");
      infoWrap.className = "min-w-0";
      const txtEl = document.createElement("div");
      txtEl.className = "truncate-text";
      txtEl.textContent = item.preview || "Scheduled message";
      const timeEl = document.createElement("div");
      timeEl.className = "mono-muted";
      timeEl.textContent = formatLocalDateTime(item.scheduled_for).slice(0, 16);
      infoWrap.append(txtEl, timeEl);
      const cancelBtn = document.createElement("button");
      cancelBtn.type = "button";
      cancelBtn.className = "icon-btn-sm";
      cancelBtn.textContent = "✕";
      cancelBtn.title = "Cancel scheduled message";
      cancelBtn.addEventListener("click", async () => {
        const delRes = await fetch(`${state.backendUrl}/api/messages/scheduled/${item.id}`, {
          method: "DELETE",
          headers: { Authorization: `Bearer ${state.token}` },
        });
        if (delRes.ok) {
          state.scheduledMessages = state.scheduledMessages.filter((s) => s.id !== item.id);
          renderScheduledList();
          showToast("Scheduled message cancelled");
        }
      });
      card.append(infoWrap, cancelBtn);
      scheduledListEl.appendChild(card);
    }
  }

  function toLocalDateTimeInputValue(d) {
    const pad = (n) => String(n).padStart(2, "0");
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }

  scheduleMsgBtn?.addEventListener("click", () => {
    const text = messageInput.value.trim();
    if (!text) {
      showBanner("Type a message first to schedule it.", "info");
      return;
    }
    if (scheduleDateTimeInput) {
      scheduleDateTimeInput.value = toLocalDateTimeInputValue(new Date(Date.now() + 15 * 60_000));
    }
    scheduleBackdrop?.classList.remove("hidden");
  });

  closeScheduleBtn?.addEventListener("click", () => scheduleBackdrop?.classList.add("hidden"));
  scheduleBackdrop?.addEventListener("click", (e) => {
    if (e.target === scheduleBackdrop) scheduleBackdrop.classList.add("hidden");
  });

  document.querySelectorAll(".sched-preset").forEach((btn) => {
    btn.addEventListener("click", () => {
      if (!scheduleDateTimeInput) return;
      const mins = Number(btn.dataset.mins || 0);
      const tom = Number(btn.dataset.tomorrow || 0);
      let d;
      if (mins > 0) {
        d = new Date(Date.now() + mins * 60_000);
      } else {
        d = new Date();
        d.setDate(d.getDate() + 1);
        d.setHours(tom || 9, 0, 0, 0);
      }
      scheduleDateTimeInput.value = toLocalDateTimeInputValue(d);
    });
  });

  scheduleMsgForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const plaintext = messageInput.value.trim();
    const localVal = scheduleDateTimeInput?.value;
    if (!plaintext || !localVal || !state.sharedSecretKey || !state.recipient) return;
    const dueDate = new Date(localVal);
    if (Number.isNaN(dueDate.getTime()) || dueDate.getTime() < Date.now() + 15_000) {
      showBanner("Please pick a future time in your local timezone.", "error");
      return;
    }
    try {
      const { ciphertext, iv } = await encryptPlaintext(state.sharedSecretKey, plaintext);
      const replyId = state.replyingTo && Number(state.replyingTo.id) > 0 ? Number(state.replyingTo.id) : null;
      const res = await fetch(`${state.backendUrl}/api/messages/schedule`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${state.token}`,
        },
        body: JSON.stringify({
          recipient: state.recipient,
          ciphertext,
          iv,
          is_media: false,
          reply_to_id: replyId,
          expires_in_seconds: state.disappearTimerSecs || null,
          scheduled_for: dueDate.toISOString(),
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data.detail || "Failed to schedule message");
      scheduleBackdrop?.classList.add("hidden");
      messageInput.value = "";
      cancelReply();
      await loadScheduledMessages(state.recipient);
      showToast(`Scheduled for ${formatLocalDateTime(dueDate.toISOString()).slice(0, 16)}`);
    } catch (err) {
      showBanner(err.message || "Schedule failed", "error");
    }
  });

  async function compressGroupBannerFile(file) {
    if (!file) return "";
    return new Promise((resolve) => {
      const reader = new FileReader();
      reader.onload = () => {
        const img = new Image();
        img.onload = () => {
          const canvas = document.createElement("canvas");
          canvas.width = 1200;
          canvas.height = 400;
          const ctx = canvas.getContext("2d");
          const scale = Math.max(1200 / img.width, 400 / img.height);
          const sw = 1200 / scale;
          const sh = 400 / scale;
          const sx = (img.width - sw) / 2;
          const sy = (img.height - sh) / 2;
          ctx.drawImage(img, sx, sy, sw, sh, 0, 0, 1200, 400);
          resolve(canvas.toDataURL("image/jpeg", 0.82));
        };
        img.onerror = () => resolve("");
        img.src = reader.result;
      };
      reader.onerror = () => resolve("");
      reader.readAsDataURL(file);
    });
  }

  async function loadGroups() {
    if (!state.token) return;
    try {
      const res = await fetch(`${state.backendUrl}/api/groups`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) return;
      const data = await res.json();
      state.groups = Array.isArray(data.groups) ? data.groups : [];
      state.groupInvites = Array.isArray(data.invites) ? data.invites : [];
      state.groups.forEach((g) => {
        if (!g.parent_group_id) state.expandedGroupIds.add(g.id);
      });
      renderUserResults(state.allUsers);
    } catch {}
  }

  async function openGroupChat(groupId) {
    hideBanner();
    cancelEditing();
    cancelReply();
    clearSelection();
    try {
      const res = await fetch(`${state.backendUrl}/api/groups/${groupId}`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!res.ok) throw new Error("Could not load group");
      const detail = await res.json();
      const grp = detail.group;
      const { aesKey, rawBytes } = await unwrapGroupKeyFromPeer(
        state.keyPair.privateKey,
        grp.wrapped_by_public_key,
        grp.wrapped_group_key,
        grp.wrap_iv
      );
      state.recipient = "";
      state.sharedSecretKey = null;
      state.activeGroup = grp;
      state.activeGroupKey = aesKey;
      state.activeGroupRawBytes = rawBytes;
      state.activeGroupMembers = detail.members || [];

      activePeerLabel.textContent = grp.name;
      peerSubStatus.textContent = `${state.activeGroupMembers.length} members · ${grp.post_permission === "admins_only" ? "Admins only" : "E2EE Group"}`;
      peerStatusDot.className = "status-dot online";
      if (groupBannerBar) {
        groupBannerBar.style.backgroundImage = grp.banner_data ? `url("${grp.banner_data}")` : "";
        groupBannerBar.classList.remove("hidden");
      }
      if (groupBannerTitle) groupBannerTitle.textContent = grp.name;
      if (groupRoleBadge) groupRoleBadge.textContent = grp.my_role.toUpperCase();
      if (groupPermBadge) groupPermBadge.classList.toggle("hidden", grp.post_permission !== "admins_only");
      if (groupBannerDesc) groupBannerDesc.textContent = grp.description || `${grp.category} group`;

      const canPost = grp.post_permission !== "admins_only" || grp.my_role === "owner" || grp.my_role === "admin";
      messageInput.disabled = !canPost;
      sendBtn.disabled = !canPost;
      attachBtn.disabled = !canPost;
      if (scheduleMsgBtn) scheduleMsgBtn.disabled = true;
      messageInput.placeholder = canPost ? `Message ${grp.name}...` : "Only Owners & Admins can message here";

      const msgRes = await fetch(`${state.backendUrl}/api/groups/${groupId}/messages`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      const msgData = await msgRes.json();
      const decrypted = [];
      for (const item of (msgData.messages || [])) {
        try {
          const text = await decryptCiphertext(aesKey, item.ciphertext, item.iv);
          decrypted.push({ ...item, text });
        } catch {
          decrypted.push({ ...item, text: "[Unable to decrypt]", isError: true });
        }
      }
      state.messages = decrypted;
      renderMessages();
      renderUserResults(state.allUsers);
    } catch (err) {
      showBanner(err.message || "Failed to open group", "error");
    }
  }

  function openGroupCreateModal(parentId = null, parentName = "") {
    if (groupParentIdInput) groupParentIdInput.value = parentId ? String(parentId) : "";
    if (groupCreateModalTitle) {
      groupCreateModalTitle.textContent = parentId ? `New Subgroup inside "${parentName}"` : "Create Group";
    }
    groupNameInput.value = "";
    groupDescInput.value = "";
    if (groupBannerInput) groupBannerInput.value = "";
    groupCreateBackdrop?.classList.remove("hidden");
  }

  newGroupBtn?.addEventListener("click", () => openGroupCreateModal(null, ""));
  closeGroupCreateBtn?.addEventListener("click", () => groupCreateBackdrop?.classList.add("hidden"));

  document.getElementById("pickCreateGroupAvatarBtn")?.addEventListener("click", () => {
    const picker = document.createElement("input");
    picker.type = "file";
    picker.accept = "image/*";
    picker.onchange = () => {
      const file = picker.files?.[0];
      if (file) openAvatarEditor(file, "create_group");
    };
    picker.click();
  });

  groupCreateForm?.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!state.keyPair || !state.publicKeyBase64) return;
    try {
      const { rawBytes } = await generateGroupAesKey();
      const { wrapped_group_key, wrap_iv } = await wrapGroupKeyForPeer(
        state.keyPair.privateKey,
        state.publicKeyBase64,
        rawBytes
      );
      const bannerFile = groupBannerInput?.files?.[0];
      const bannerData = bannerFile ? await compressGroupBannerFile(bannerFile) : "";
      const parentRaw = groupParentIdInput?.value?.trim();
      const res = await fetch(`${state.backendUrl}/api/groups`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({
          name: groupNameInput.value.trim(),
          description: groupDescInput.value.trim(),
          category: groupCategorySelect?.value || "general",
          parent_group_id: parentRaw ? Number(parentRaw) : null,
          post_permission: groupPostPermSelect?.value || "everyone",
          slowmode_seconds: Number(groupSlowmodeSelect?.value || 0),
          banner_data: bannerData,
          avatar_data: state.pendingCreateGroupAvatar || "",
          wrapped_group_key,
          wrap_iv,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data.detail || "Failed to create group");
      state.pendingCreateGroupAvatar = "";
      groupCreateBackdrop?.classList.add("hidden");
      if (parentRaw) state.expandedGroupIds.add(Number(parentRaw));
      await loadGroups();
      await openGroupChat(data.group.id);
      showToast("Group created!");
    } catch (err) {
      showBanner(err.message || "Group creation failed", "error");
    }
  });

  async function openGroupManageModal() {
    const grp = state.activeGroup;
    if (!grp) return;
    const isOwner = grp.my_role === "owner";
    const isMod = isOwner || grp.my_role === "admin";
    if (groupManageTitle) groupManageTitle.textContent = `${grp.name} · ${grp.my_role.toUpperCase()}`;
    groupAdminSettingsWrap?.classList.toggle("hidden", !isMod);
    groupAuditWrap?.classList.toggle("hidden", !isMod);
    deleteGroupBtn?.classList.toggle("hidden", !isOwner);
    leaveGroupBtn?.classList.toggle("hidden", isOwner);

    if (isMod) {
      if (groupAvatarPreview) setSqAvatar(groupAvatarPreview, grp.name || "G", grp.avatar_data || "");
      editGroupNameInput.value = grp.name || "";
      editGroupDescInput.value = grp.description || "";
      editGroupPermSelect.value = grp.post_permission || "everyone";
      editGroupPermSelect.disabled = !isOwner;
      editGroupSlowmodeSelect.value = String(grp.slowmode_seconds || 0);
      if (editGroupBannerInput) editGroupBannerInput.value = "";
      if (addGroupMemberRoleSelect) {
        addGroupMemberRoleSelect.querySelector('option[value="admin"]').disabled = !isOwner;
      }
      renderGroupCandidateSuggestions("");
    }

    if (groupMemberCountEl) groupMemberCountEl.textContent = String(state.activeGroupMembers.length);
    if (groupMembersList) {
      groupMembersList.innerHTML = "";
      for (const m of state.activeGroupMembers) {
        const row = document.createElement("div");
        row.className = "group-member-row";
        const info = document.createElement("span");
        info.textContent = `@${m.handle || m.username} (${m.role})${m.muted_until ? " [Muted]" : ""}`;
        row.appendChild(info);
        if (isMod && m.username !== grp.owner && m.username !== state.username) {
          const btns = document.createElement("div");
          btns.style.display = "flex";
          btns.style.gap = "4px";
          if (isOwner) {
            const roleBtn = document.createElement("button");
            roleBtn.type = "button";
            roleBtn.className = "btn-secondary";
            roleBtn.textContent = m.role === "admin" ? "Demote" : "Make Admin";
            roleBtn.addEventListener("click", async () => {
              const nextRole = m.role === "admin" ? "member" : "admin";
              const r = await fetch(`${state.backendUrl}/api/groups/${grp.id}/members/${encodeURIComponent(m.username)}/role`, {
                method: "PUT",
                headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
                body: JSON.stringify({ role: nextRole }),
              });
              if (r.ok) { await openGroupChat(grp.id); await openGroupManageModal(); }
            });
            btns.appendChild(roleBtn);
          }
          const muteBtn = document.createElement("button");
          muteBtn.type = "button";
          muteBtn.className = "btn-secondary";
          muteBtn.textContent = m.muted_until ? "Unmute" : "Mute 15m";
          muteBtn.addEventListener("click", async () => {
            const r = await fetch(`${state.backendUrl}/api/groups/${grp.id}/members/${encodeURIComponent(m.username)}/mute`, {
              method: "POST",
              headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
              body: JSON.stringify({ minutes: m.muted_until ? 0 : 15 }),
            });
            if (r.ok) { await openGroupChat(grp.id); await openGroupManageModal(); }
          });
          const kickBtn = document.createElement("button");
          kickBtn.type = "button";
          kickBtn.className = "btn-danger";
          kickBtn.textContent = "Remove";
          kickBtn.addEventListener("click", async () => {
            const r = await fetch(`${state.backendUrl}/api/groups/${grp.id}/members/${encodeURIComponent(m.username)}`, {
              method: "DELETE",
              headers: { Authorization: `Bearer ${state.token}` },
            });
            if (r.ok) { await openGroupChat(grp.id); await openGroupManageModal(); }
          });
          btns.append(muteBtn, kickBtn);
          row.appendChild(btns);
        }
        groupMembersList.appendChild(row);
      }
    }

    if (isMod && groupAuditList) {
      groupAuditList.innerHTML = '<p class="muted-small">Loading monitoring logs...</p>';
      try {
        const res = await fetch(`${state.backendUrl}/api/groups/${grp.id}/audit-logs`, {
          headers: { Authorization: `Bearer ${state.token}` },
        });
        const data = res.ok ? await res.json() : { logs: [] };
        groupAuditList.innerHTML = "";
        for (const l of (data.logs || [])) {
          const row = document.createElement("div");
          row.className = "group-audit-row";
          const txt = document.createElement("span");
          const targetPart = l.target_user ? ` -> @${l.target_user}` : "";
          const msgPart = l.message_id ? ` [msg #${l.message_id}]` : "";
          txt.textContent = `${l.action}: @${l.actor}${targetPart}${msgPart}${l.details ? " · " + l.details : ""}`;
          const ts = document.createElement("span");
          ts.className = "mono-muted";
          ts.textContent = formatLocalTime(l.created_at);
          row.append(txt, ts);
          groupAuditList.appendChild(row);
        }
      } catch {}
    }

    groupManageBackdrop?.classList.remove("hidden");
  }

  groupManageBtn?.addEventListener("click", openGroupManageModal);
  closeGroupManageBtn?.addEventListener("click", () => groupManageBackdrop?.classList.add("hidden"));
  createSubgroupFromManageBtn?.addEventListener("click", () => {
    const grp = state.activeGroup;
    groupManageBackdrop?.classList.add("hidden");
    if (grp) openGroupCreateModal(grp.id, grp.name);
  });

  saveGroupSettingsBtn?.addEventListener("click", async () => {
    const grp = state.activeGroup;
    if (!grp) return;
    try {
      const file = editGroupBannerInput?.files?.[0];
      const bannerData = file ? await compressGroupBannerFile(file) : undefined;
      const body = {
        name: editGroupNameInput.value.trim(),
        description: editGroupDescInput.value.trim(),
        slowmode_seconds: Number(editGroupSlowmodeSelect.value || 0),
        ...(grp.my_role === "owner" ? { post_permission: editGroupPermSelect.value } : {}),
        ...(bannerData !== undefined ? { banner_data: bannerData } : {}),
      };
      const res = await fetch(`${state.backendUrl}/api/groups/${grp.id}`, {
        method: "PUT",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify(body),
      });
      if (!res.ok) {
        const d = await res.json().catch(() => ({}));
        throw new Error(d.detail || "Failed to update group");
      }
      await loadGroups();
      await openGroupChat(grp.id);
      await openGroupManageModal();
      showToast("Group updated!");
    } catch (err) {
      showBanner(err.message, "error");
    }
  });

  async function inviteUserToGroup(uname) {
    const grp = state.activeGroup;
    if (!grp || !uname || !state.activeGroupRawBytes) return;
    try {
      const pkRes = await fetch(`${state.backendUrl}/api/users/${encodeURIComponent(uname)}/public-key`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      if (!pkRes.ok) throw new Error("Could not fetch user public key");
      const pkData = await pkRes.json();
      const { wrapped_group_key, wrap_iv } = await wrapGroupKeyForPeer(
        state.keyPair.privateKey,
        pkData.public_key,
        state.activeGroupRawBytes
      );
      const res = await fetch(`${state.backendUrl}/api/groups/${grp.id}/members`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({
          username: uname,
          wrapped_group_key,
          wrap_iv,
          role: addGroupMemberRoleSelect?.value || "member",
        }),
      });
      if (!res.ok) {
        const d = await res.json().catch(() => ({}));
        throw new Error(d.detail || "Could not invite member");
      }
      addGroupMemberInput.value = "";
      await openGroupChat(grp.id);
      await openGroupManageModal();
      showToast(`Invited @${uname}`);
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  async function renderGroupCandidateSuggestions(query) {
    if (!groupCandidateSuggestions) return;
    const cleaned = String(query || "").trim().replace(/^@/, "").toLowerCase();
    const existing = new Set((state.activeGroupMembers || []).map((m) => m.username));
    let candidates = (state.allUsers || []).filter(
      (u) => u.username !== state.username && !existing.has(u.username) &&
        (!cleaned || u.username.includes(cleaned) || (u.handle || "").includes(cleaned) || (u.display_name || "").toLowerCase().includes(cleaned))
    );
    if (cleaned) {
      try {
        const r = await fetch(`${state.backendUrl}/api/users/search?q=${encodeURIComponent(cleaned)}`, {
          headers: { Authorization: `Bearer ${state.token}` },
        });
        if (r.ok) {
          const data = await r.json();
          const seen = new Set(candidates.map((c) => c.username));
          for (const u of (data.users || [])) {
            if (u.username !== state.username && !existing.has(u.username) && !seen.has(u.username)) {
              candidates.push(u);
              seen.add(u.username);
            }
          }
        }
      } catch {}
    }
    groupCandidateSuggestions.innerHTML = "";
    for (const c of candidates.slice(0, 6)) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "btn-secondary";
      btn.style.textAlign = "left";
      btn.textContent = `+ Invite @${c.handle || c.username}${c.display_name ? ` (${c.display_name})` : ""}`;
      btn.addEventListener("click", () => inviteUserToGroup(c.username));
      groupCandidateSuggestions.appendChild(btn);
    }
  }

  addGroupMemberInput?.addEventListener("input", () => {
    renderGroupCandidateSuggestions(addGroupMemberInput.value);
  });

  editGroupAvatarBtn?.addEventListener("click", () => {
    if (!state.activeGroup) return;
    const picker = document.createElement("input");
    picker.type = "file";
    picker.accept = "image/*";
    picker.onchange = () => {
      const file = picker.files?.[0];
      if (file) {
        state.editingGroupId = state.activeGroup.id;
        openAvatarEditor(file, "group");
      }
    };
    picker.click();
  });

  addGroupMemberBtn?.addEventListener("click", async () => {
    const uname = normalizeHandle(addGroupMemberInput.value);
    await inviteUserToGroup(uname);
  });

  toggleChatSelectBtn?.addEventListener("click", () => {
    state.chatSelectMode = !state.chatSelectMode;
    if (!state.chatSelectMode) state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
  });

  chatSelCancelBtn?.addEventListener("click", () => {
    state.chatSelectMode = false;
    state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
  });

  chatSelPinBtn?.addEventListener("click", () => {
    if (!state.selectedChats.size) return;
    const allPinned = [...state.selectedChats].every((u) => state.pinnedChats.has(u));
    for (const u of state.selectedChats) {
      if (allPinned) state.pinnedChats.delete(u);
      else state.pinnedChats.add(u);
    }
    saveChatPrefs();
    state.chatSelectMode = false;
    state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
  });

  chatSelHideBtn?.addEventListener("click", () => {
    if (!state.selectedChats.size) return;
    loadChatPrefs();
    const allHidden = [...state.selectedChats].every((u) => state.hiddenChats.has(u));
    if (allHidden) {
      for (const u of state.selectedChats) state.hiddenChats.delete(u);
      showToast("Chat(s) unhidden");
    } else {
      let code = state.hiddenChatPin;
      if (!code) {
        code = (window.prompt("Set a single numeric PIN (2-12 digits) for all hidden chats. Search this PIN to reveal them:") || "").replace(/\D/g, "").slice(0, 12);
        if (code.length < 2) return showBanner("PIN must be at least 2 digits.", "error");
        state.hiddenChatPin = code;
      }
      for (const u of state.selectedChats) state.hiddenChats.add(u);
      showToast(`Hidden! Search ${code} to reveal.`);
    }
    saveChatPrefs();
    state.chatSelectMode = false;
    state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
  });

  chatSelDeleteBtn?.addEventListener("click", () => {
    if (!state.selectedChats.size) return;
    for (const u of state.selectedChats) {
      state.pinnedChats.delete(u);
      state.hiddenChats.delete(u);
      if (state.recipient === u) {
        state.recipient = "";
        state.messages = [];
        renderMessages();
      }
    }
    saveChatPrefs();
    state.allUsers = state.allUsers.filter((u) => !state.selectedChats.has(u.username));
    state.chatSelectMode = false;
    state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
    showToast("Selected chats removed");
  });

  chatSelGroupBtn?.addEventListener("click", async () => {
    if (!state.selectedChats.size) return;
    const adminGroups = (state.groups || []).filter((g) => g.my_role === "owner" || g.my_role === "admin");
    if (!adminGroups.length) return showBanner("Create or admin a group first.", "error");
    const listStr = adminGroups.map((g, i) => `${i + 1}. ${g.name}`).join("\n");
    const pick = Number(window.prompt(`Enter group number to invite selected chats:\n${listStr}`) || "0");
    const grp = adminGroups[pick - 1];
    if (!grp) return;
    const prev = state.activeGroup;
    await openGroupChat(grp.id);
    for (const u of [...state.selectedChats]) {
      await inviteUserToGroup(u);
    }
    state.chatSelectMode = false;
    state.selectedChats.clear();
    updateChatSelectBar();
    renderUserResults(state.allUsers);
    if (prev && prev.id !== grp.id) await openGroupChat(prev.id);
  });

  leaveGroupBtn?.addEventListener("click", async () => {
    const grp = state.activeGroup;
    if (!grp) return;
    const res = await fetch(`${state.backendUrl}/api/groups/${grp.id}/members/${encodeURIComponent(state.username)}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${state.token}` },
    });
    if (res.ok) {
      groupManageBackdrop?.classList.add("hidden");
      groupBannerBar?.classList.add("hidden");
      state.activeGroup = null;
      state.messages = [];
      renderMessages();
      await loadGroups();
      showToast("Left group");
    }
  });

  deleteGroupBtn?.addEventListener("click", async () => {
    const grp = state.activeGroup;
    if (!grp) return;
    const res = await fetch(`${state.backendUrl}/api/groups/${grp.id}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${state.token}` },
    });
    if (res.ok) {
      groupManageBackdrop?.classList.add("hidden");
      groupBannerBar?.classList.add("hidden");
      state.activeGroup = null;
      state.messages = [];
      renderMessages();
      await loadGroups();
      showToast("Group deleted");
    }
  });

  restoreSavedSession();

  drawerPeerAvatar?.addEventListener("click", () => {
    if (state.activeGroup) {
      openProfilePhotoViewer(state.activeGroup.name, state.activeGroup.avatar_data || "");
    } else if (state.recipient) {
      openProfilePhotoViewer(`@${state.recipient}`, state.recipientAvatar || "");
    }
  });
  groupAvatarPreview?.addEventListener("click", () => {
    if (state.activeGroup) {
      openProfilePhotoViewer(state.activeGroup.name, state.activeGroup.avatar_data || "");
    }
  });

  // --- Hidden Chats Vault, Data Saver, Convert Message & Student Hub (v2.9.0) ---
  const dataSaverToggle = document.getElementById("dataSaverToggle");
  if (dataSaverToggle) {
    dataSaverToggle.checked = state.dataSaverEnabled;
    dataSaverToggle.addEventListener("change", () => {
      state.dataSaverEnabled = Boolean(dataSaverToggle.checked);
      localStorage.setItem("safemess_data_saver", String(state.dataSaverEnabled));
      showToast(state.dataSaverEnabled ? "Low Data Mode enabled (Default)" : "High Data Mode enabled");
    });
  }

  const hiddenChatsBackdrop = document.getElementById("hiddenChatsBackdrop");
  const hiddenChatsList = document.getElementById("hiddenChatsList");
  const closeHiddenChatsBtn = document.getElementById("closeHiddenChatsBtn");
  const changeHiddenPinBtn = document.getElementById("changeHiddenPinBtn");

  function openHiddenChatsVault() {
    loadChatPrefs();
    if (!hiddenChatsBackdrop || !hiddenChatsList) return;
    const pool = state.fullUsersSnapshot.length ? state.fullUsersSnapshot : state.allUsers;
    const hiddenList = pool.filter((u) => state.hiddenChats.has(u.username));
    hiddenChatsList.innerHTML = "";
    if (!hiddenList.length) {
      const empty = document.createElement("p");
      empty.className = "muted-small";
      empty.textContent = "No hidden chats yet. Use Select -> 🔒 on any chat to hide it here.";
      hiddenChatsList.appendChild(empty);
    } else {
      for (const u of hiddenList) {
        const row = document.createElement("div");
        row.className = "group-member-row";
        const label = document.createElement("span");
        label.textContent = u.display_name ? `${u.display_name} (@${u.handle || u.username})` : `@${u.handle || u.username}`;
        const btns = document.createElement("div");
        btns.style.display = "flex";
        btns.style.gap = "6px";
        const openBtn = document.createElement("button");
        openBtn.type = "button";
        openBtn.className = "btn-primary";
        openBtn.textContent = "Open";
        openBtn.addEventListener("click", () => {
          hiddenChatsBackdrop.classList.add("hidden");
          selectRecipientAndLoadChat(u.username);
        });
        const unhideBtn = document.createElement("button");
        unhideBtn.type = "button";
        unhideBtn.className = "btn-secondary";
        unhideBtn.textContent = "Unhide";
        unhideBtn.addEventListener("click", () => {
          state.hiddenChats.delete(u.username);
          saveChatPrefs();
          renderUserResults(state.allUsers);
          openHiddenChatsVault();
        });
        btns.append(openBtn, unhideBtn);
        row.append(label, btns);
        hiddenChatsList.appendChild(row);
      }
    }
    hiddenChatsBackdrop.classList.remove("hidden");
  }

  closeHiddenChatsBtn?.addEventListener("click", () => hiddenChatsBackdrop?.classList.add("hidden"));
  changeHiddenPinBtn?.addEventListener("click", () => {
    const code = (window.prompt("Enter new single numeric PIN (2-12 digits) for Hidden Chats:", state.hiddenChatPin || "") || "").replace(/\D/g, "").slice(0, 12);
    if (code.length < 2) return showBanner("PIN must be at least 2 digits.", "error");
    state.hiddenChatPin = code;
    saveChatPrefs();
    showToast(`Hidden Chats PIN updated to ${code}`);
  });

  async function convertMessageTo(msg, itemType) {
    if (!state.token) return;
    const scopeType = state.activeGroup ? "group" : (state.recipient ? "chat" : "personal");
    const scopeId = state.activeGroup ? String(state.activeGroup.id) : (state.recipient || state.username);
    const title = String(msg.text || "Encrypted message").slice(0, 140);
    try {
      const res = await fetch(`${state.backendUrl}/api/workspace/items`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
        body: JSON.stringify({
          scope_type: scopeType,
          scope_id: scopeId,
          item_type: itemType,
          title,
          details: `From @${msg.sender}`,
        }),
      });
      if (!res.ok) throw new Error("Could not save item");
      showToast(`Saved to ${itemType.replace("_", " ")}`);
    } catch (err) {
      showBanner(err.message, "error");
    }
  }

  const openStudentHubBtn = document.getElementById("openStudentHubBtn");
  const studentHubBackdrop = document.getElementById("studentHubBackdrop");
  const closeStudentHubBtn = document.getElementById("closeStudentHubBtn");
  const hubWorkspacePanel = document.getElementById("hubWorkspacePanel");
  const hubMarketPanel = document.getElementById("hubMarketPanel");
  const hubTitleInput = document.getElementById("hubTitleInput");
  const hubTagInput = document.getElementById("hubTagInput");
  const hubExtraInput = document.getElementById("hubExtraInput");
  const hubDetailsInput = document.getElementById("hubDetailsInput");
  const hubAddItemBtn = document.getElementById("hubAddItemBtn");
  const hubItemsList = document.getElementById("hubItemsList");
  const mktTitleInput = document.getElementById("mktTitleInput");
  const mktTypeSelect = document.getElementById("mktTypeSelect");
  const mktCatSelect = document.getElementById("mktCatSelect");
  const mktPriceInput = document.getElementById("mktPriceInput");
  const mktCampusInput = document.getElementById("mktCampusInput");
  const mktDescInput = document.getElementById("mktDescInput");
  const mktPostBtn = document.getElementById("mktPostBtn");
  const mktListingsList = document.getElementById("mktListingsList");

  async function renderStudentHub() {
    if (!state.token) return;
    const isMarket = state.activeHubTab === "market";
    hubWorkspacePanel?.classList.toggle("hidden", isMarket);
    hubMarketPanel?.classList.toggle("hidden", !isMarket);
    if (!isMarket && hubItemsList) {
      const res = await fetch(`${state.backendUrl}/api/workspace/items?scope_type=all`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      const items = res.ok ? ((await res.json()).items || []) : [];
      const allowed = state.activeHubTab === "reminders"
        ? new Set(["reminder", "assignment", "calendar_event"])
        : (state.activeHubTab === "tasks" ? new Set(["task"]) : new Set(["pinned_note", "study_note"]));
      hubItemsList.innerHTML = "";
      for (const it of items.filter((x) => allowed.has(x.item_type))) {
        const row = document.createElement("div");
        row.className = "group-member-row";
        const span = document.createElement("span");
        span.textContent = `${it.completed ? "✓ " : ""}${it.title}${it.subject_tag ? ` [#${it.subject_tag}]` : ""}${it.assigned_to ? ` -> @${it.assigned_to}` : ""}${it.due_at ? ` (${it.due_at})` : ""}`;
        const del = document.createElement("button");
        del.type = "button";
        del.className = "btn-secondary";
        del.textContent = it.completed ? "Undo" : "Done";
        del.addEventListener("click", async () => {
          await fetch(`${state.backendUrl}/api/workspace/items/${it.id}/toggle`, {
            method: "POST",
            headers: { Authorization: `Bearer ${state.token}` },
          });
          renderStudentHub();
        });
        row.append(span, del);
        hubItemsList.appendChild(row);
      }
    } else if (isMarket && mktListingsList) {
      const res = await fetch(`${state.backendUrl}/api/marketplace`, {
        headers: { Authorization: `Bearer ${state.token}` },
      });
      const listings = res.ok ? ((await res.json()).listings || []) : [];
      mktListingsList.innerHTML = "";
      for (const l of listings) {
        const row = document.createElement("div");
        row.className = "group-member-row";
        const span = document.createElement("span");
        span.textContent = `${l.title} · ₹${l.price_inr} (${l.listing_type.toUpperCase()}) · @${l.seller}`;
        const act = document.createElement("button");
        act.type = "button";
        act.className = l.seller === state.username ? "btn-danger" : "btn-primary";
        act.textContent = l.seller === state.username ? "Remove" : "Chat";
        act.addEventListener("click", async () => {
          if (l.seller === state.username) {
            await fetch(`${state.backendUrl}/api/marketplace/${l.id}`, {
              method: "DELETE",
              headers: { Authorization: `Bearer ${state.token}` },
            });
            renderStudentHub();
          } else {
            studentHubBackdrop?.classList.add("hidden");
            selectRecipientAndLoadChat(l.seller);
          }
        });
        row.append(span, act);
        mktListingsList.appendChild(row);
      }
    }
  }

  openStudentHubBtn?.addEventListener("click", () => {
    studentHubBackdrop?.classList.remove("hidden");
    renderStudentHub();
  });
  closeStudentHubBtn?.addEventListener("click", () => studentHubBackdrop?.classList.add("hidden"));
  document.querySelectorAll("[data-hubtab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll("[data-hubtab]").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      state.activeHubTab = btn.dataset.hubtab;
      renderStudentHub();
    });
  });

  hubAddItemBtn?.addEventListener("click", async () => {
    const title = (hubTitleInput?.value || "").trim();
    if (!title) return;
    const itemType = state.activeHubTab === "reminders" ? "assignment" : (state.activeHubTab === "tasks" ? "task" : "study_note");
    const scopeType = state.activeGroup ? "group" : (state.recipient ? "chat" : "personal");
    const scopeId = state.activeGroup ? String(state.activeGroup.id) : (state.recipient || state.username);
    const extra = (hubExtraInput?.value || "").trim();
    const res = await fetch(`${state.backendUrl}/api/workspace/items`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
      body: JSON.stringify({
        scope_type: scopeType,
        scope_id: scopeId,
        item_type: itemType,
        title,
        subject_tag: (hubTagInput?.value || "").trim(),
        details: (hubDetailsInput?.value || "").trim(),
        assigned_to: state.activeHubTab === "tasks" && extra ? extra.replace(/^@/, "") : null,
        due_at: state.activeHubTab === "reminders" && extra ? extra : null,
      }),
    });
    if (res.ok) {
      hubTitleInput.value = "";
      hubDetailsInput.value = "";
      renderStudentHub();
    }
  });

  mktPostBtn?.addEventListener("click", async () => {
    const title = (mktTitleInput?.value || "").trim();
    if (title.length < 2) return;
    const res = await fetch(`${state.backendUrl}/api/marketplace`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${state.token}` },
      body: JSON.stringify({
        title,
        listing_type: mktTypeSelect?.value || "rent",
        category: mktCatSelect?.value || "instrument",
        price_inr: Number(mktPriceInput?.value || 0),
        campus: (mktCampusInput?.value || "").trim(),
        description: (mktDescInput?.value || "").trim(),
      }),
    });
    if (res.ok) {
      mktTitleInput.value = "";
      mktDescInput.value = "";
      mktPriceInput.value = "";
      renderStudentHub();
    }
  });
