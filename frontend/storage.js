const DB_NAME = "safeMessKeysDB";
const DB_VERSION = 5;
const STORE_NAME = "keypairs";
const MEDIA_STORE = "media_cache";
const CHAT_STORE = "chat_cache";
const USERS_STORE = "users_cache";
const HIDDEN_STORE = "hidden_messages";

export function openKeyDb() {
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
      if (!db.objectStoreNames.contains(USERS_STORE)) {
        db.createObjectStore(USERS_STORE, { keyPath: "owner" });
      }
      if (!db.objectStoreNames.contains(HIDDEN_STORE)) {
        db.createObjectStore(HIDDEN_STORE, { keyPath: "pair" });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

export async function loadHiddenMessageKeys(pair) {
  if (!pair) return new Set();
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(HIDDEN_STORE, "readonly");
    const req = tx.objectStore(HIDDEN_STORE).get(pair);
    req.onsuccess = () => resolve(new Set(req.result?.keys || []));
    req.onerror = () => resolve(new Set());
  });
}

export async function addHiddenMessageKeys(pair, newKeys) {
  if (!pair || !Array.isArray(newKeys) || !newKeys.length) return;
  const existing = await loadHiddenMessageKeys(pair);
  newKeys.forEach((k) => { if (k) existing.add(k); });
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(HIDDEN_STORE, "readwrite");
    tx.objectStore(HIDDEN_STORE).put({ pair, keys: Array.from(existing), updatedAt: Date.now() });
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
}

export async function removeCachedMediaByIdsOrIvs(pair, ids = [], ivs = []) {
  if (!pair || (!ids.length && !ivs.length)) return;
  const idSet = new Set(ids.map((v) => Number(v)).filter((v) => v > 0));
  const ivSet = new Set(ivs.filter(Boolean));
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(MEDIA_STORE, "readwrite");
    const store = tx.objectStore(MEDIA_STORE);
    const req = store.index("pair").getAll(pair);
    req.onsuccess = () => {
      for (const rec of req.result || []) {
        let recIv = "";
        try {
          // media_cache records keep id & timestamp; match id or cacheKey suffix
          recIv = rec.iv || "";
        } catch {}
        if ((rec.id && idSet.has(Number(rec.id))) || (recIv && ivSet.has(recIv))) {
          store.delete(rec.cacheKey);
        }
      }
    };
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
}

export async function saveUsersCache(owner, users) {
  if (!owner || !Array.isArray(users)) return;
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(USERS_STORE, "readwrite");
    tx.objectStore(USERS_STORE).put({ owner, users, updatedAt: Date.now() });
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
}

export async function loadUsersCache(owner) {
  if (!owner) return null;
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(USERS_STORE, "readonly");
    const req = tx.objectStore(USERS_STORE).get(owner);
    req.onsuccess = () => resolve(req.result?.users || null);
    req.onerror = () => resolve(null);
  });
}

export async function saveChatCache(pair, payload) {
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(CHAT_STORE, "readwrite");
    tx.objectStore(CHAT_STORE).put({ pair, ...payload, updatedAt: Date.now() });
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
}

export async function loadChatCache(pair) {
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(CHAT_STORE, "readonly");
    const req = tx.objectStore(CHAT_STORE).get(pair);
    req.onsuccess = () => resolve(req.result || null);
    req.onerror = () => resolve(null);
  });
}

export async function saveCachedMedia(pair, msgId, sender, text, timestamp, iv = "") {
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(MEDIA_STORE, "readwrite");
    tx.objectStore(MEDIA_STORE).put({
      cacheKey: `${pair}::${msgId || iv || timestamp}`,
      pair,
      id: msgId,
      iv,
      sender,
      text,
      timestamp,
    });
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
}

export async function loadCachedMediaForPair(pair) {
  const db = await openKeyDb();
  return new Promise((resolve) => {
    const tx = db.transaction(MEDIA_STORE, "readonly");
    const index = tx.objectStore(MEDIA_STORE).index("pair");
    const req = index.getAll(pair);
    req.onsuccess = () => resolve(req.result || []);
    req.onerror = () => resolve([]);
  });
}

export async function loadStoredKeyPair(username) {
  const db = await openKeyDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readonly");
    const req = tx.objectStore(STORE_NAME).get(username);
    req.onsuccess = () => resolve(req.result || null);
    req.onerror = () => reject(req.error);
  });
}

export async function saveStoredKeyPair(username, keyPair, publicKeyBase64) {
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

export async function deleteStoredKeyPair(username) {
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
