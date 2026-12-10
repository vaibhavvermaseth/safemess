export function detectBackendUrl() {
  if (window.location.port === "5500") {
    return `${window.location.protocol}//${window.location.hostname}:8000`;
  }
  return window.location.origin;
}

export function normalizeHandle(raw) {
  return String(raw || "").trim().replace(/^@+/, "").toLowerCase();
}

export function isValidHandle(handle) {
  return /^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$/.test(handle) && !handle.includes("..");
}

export function sanitizeBase64Payload(b64) {
  const clean = String(b64 || "").replace(/\s+/g, "");
  return /^[A-Za-z0-9+/=]+$/.test(clean) ? clean : "";
}

export function safeImageDataUrl(mime, b64) {
  const allowed = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif"]);
  const safeMime = allowed.has(String(mime || "").toLowerCase()) ? String(mime).toLowerCase() : "image/jpeg";
  const cleanB64 = sanitizeBase64Payload(b64);
  return cleanB64 ? `data:${safeMime};base64,${cleanB64}` : "";
}

export function safeAttachmentDataUrl(mime, b64) {
  const m = String(mime || "").toLowerCase().trim();
  const unsafe = m.includes("html") || m.includes("svg") || m.includes("javascript") || m.includes("xml");
  const safeMime = (!m || unsafe) ? "application/octet-stream" : (/^[a-z0-9.+-]+\/[a-z0-9.+-]+$/.test(m) ? m : "application/octet-stream");
  const cleanB64 = sanitizeBase64Payload(b64);
  return cleanB64 ? `data:${safeMime};base64,${cleanB64}` : "";
}

export function safeDownloadName(name, fallback = "download") {
  const base = String(name || "").split(/[\\/]/).pop() || fallback;
  const cleaned = base.replace(/[^A-Za-z0-9._-]/g, "_").replace(/^\.+/, "");
  return cleaned || fallback;
}

export function arrayBufferToBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  for (let i = 0; i < bytes.byteLength; i += 1) binary += String.fromCharCode(bytes[i]);
  return btoa(binary);
}

export function base64ToUint8Array(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

export function buildWsUrl(httpUrl, username, token) {
  const url = new URL(httpUrl);
  const wsProtocol = url.protocol === "https:" ? "wss:" : "ws:";
  return `${wsProtocol}//${url.host}/ws/${encodeURIComponent(username)}?token=${encodeURIComponent(token)}`;
}

export function formatBytes(bytes) {
  if (!bytes || bytes < 1024) return `${bytes || 0} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function parseMediaPayload(rawText) {
  if (!rawText || !rawText.startsWith("{")) return null;
  try {
    const obj = JSON.parse(rawText);
    if (obj && obj.__safemess__ === "media" && obj.data) return obj;
  } catch {}
  return null;
}

const AVATAR_PALETTE = [
  "#1e64d8",
  "#0f766e",
  "#b45309",
  "#6d28d9",
  "#be185d",
  "#2e7d32",
  "#0369a1",
  "#9333ea",
];

export function avatarColorFor(username) {
  const s = String(username || "?");
  let hash = 0;
  for (let i = 0; i < s.length; i += 1) {
    hash = ((hash * 31) + s.charCodeAt(i)) | 0;
  }
  return AVATAR_PALETTE[Math.abs(hash) % AVATAR_PALETTE.length];
}

export function safeVideoMime(mime) {
  const allowed = new Set(["video/mp4", "video/webm", "video/ogg", "video/quicktime", "video/3gpp"]);
  const m = String(mime || "").toLowerCase().trim();
  return allowed.has(m) ? m : "video/mp4";
}

export function formatUnsupportedFeatureText(rawText) {
  if (!rawText || !rawText.startsWith("{")) return rawText;
  try {
    const obj = JSON.parse(rawText);
    if (obj && obj.__safemess__ && obj.__safemess__ !== "media") {
      return obj.fallback_text || "This message uses a newer safeMess feature. Update the app to check it out.";
    }
  } catch {}
  return rawText;
}

export function previewTextFor(msg) {
  if (!msg) return "";
  if (msg.isError) return msg.text;
  const media = parseMediaPayload(msg.text);
  if (media) {
    if (media.kind === "image") return "📷 Photo";
    if (media.kind === "video") return `🎬 ${media.name || "Video"}`;
    return `📄 ${media.name || "Document"}`;
  }
  return formatUnsupportedFeatureText(msg.text);
}

export function parseUtcDate(raw) {
  if (!raw) return null;
  if (raw instanceof Date) return Number.isNaN(raw.getTime()) ? null : raw;
  const s = String(raw).trim();
  if (!s || s === "Just now") return null;
  let iso = s.includes(" ") && !s.includes("T") ? s.replace(" ", "T") : s;
  if (!/(Z|[+-]\d{2}:?\d{2})$/i.test(iso)) {
    iso += "Z";
  }
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? null : d;
}

function pad2(n) {
  return String(n).padStart(2, "0");
}

export function formatLocalTime(raw) {
  const d = parseUtcDate(raw);
  if (!d) {
    const now = new Date();
    return `${pad2(now.getHours())}:${pad2(now.getMinutes())}`;
  }
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
}

export function formatLocalDateKey(raw) {
  const d = parseUtcDate(raw);
  if (!d) return "";
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

export function formatLocalDateTime(raw) {
  const d = parseUtcDate(raw);
  if (!d) return String(raw || "");
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}
