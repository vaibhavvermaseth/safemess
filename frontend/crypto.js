import { loadStoredKeyPair, saveStoredKeyPair } from "./storage.js";
import { arrayBufferToBase64, base64ToUint8Array } from "./utils.js";

export async function computeFingerprint(spkiBase64) {
  const raw = base64ToUint8Array(spkiBase64);
  const digest = await window.crypto.subtle.digest("SHA-256", raw);
  const hex = Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
  return hex.slice(0, 32).match(/.{1,4}/g).join(":");
}

export async function generateAndStoreKeyPair(username) {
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

export async function ensureUserKeyPair(username) {
  const existing = await loadStoredKeyPair(username);
  if (existing && existing.privateKey && existing.publicKey && existing.publicKeyBase64) {
    return {
      keyPair: { privateKey: existing.privateKey, publicKey: existing.publicKey },
      publicKeyBase64: existing.publicKeyBase64,
    };
  }
  return generateAndStoreKeyPair(username);
}

export async function deriveWrappingKey(password, saltBytes) {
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

export async function wrapPrivateKey(privateKey, password) {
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

export async function unwrapKeyPairFromBackup(encryptedB64, saltB64, ivB64, publicKeyB64, password) {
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

export async function deriveSharedAesKey(myPrivateKey, recipientSpkiBase64) {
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

export async function encryptPlaintext(sharedKey, plaintext) {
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

export async function decryptCiphertext(sharedKey, ciphertextBase64, ivBase64) {
  const plainBuffer = await window.crypto.subtle.decrypt(
    { name: "AES-GCM", iv: base64ToUint8Array(ivBase64) },
    sharedKey,
    base64ToUint8Array(ciphertextBase64)
  );
  return new TextDecoder().decode(plainBuffer);
}

export async function generateGroupAesKey() {
  const raw = window.crypto.getRandomValues(new Uint8Array(32));
  const aesKey = await window.crypto.subtle.importKey(
    "raw",
    raw,
    { name: "AES-GCM", length: 256 },
    true,
    ["encrypt", "decrypt"]
  );
  return { aesKey, rawBytes: raw };
}

export async function wrapGroupKeyForPeer(myPrivateKey, peerSpkiBase64, rawGroupBytes) {
  const pairKey = await deriveSharedAesKey(myPrivateKey, peerSpkiBase64);
  const iv = window.crypto.getRandomValues(new Uint8Array(12));
  const cipherBuffer = await window.crypto.subtle.encrypt(
    { name: "AES-GCM", iv },
    pairKey,
    rawGroupBytes
  );
  return {
    wrapped_group_key: arrayBufferToBase64(cipherBuffer),
    wrap_iv: arrayBufferToBase64(iv.buffer),
  };
}

export async function unwrapGroupKeyFromPeer(myPrivateKey, senderSpkiBase64, wrappedB64, wrapIvB64) {
  const pairKey = await deriveSharedAesKey(myPrivateKey, senderSpkiBase64);
  const rawBuffer = await window.crypto.subtle.decrypt(
    { name: "AES-GCM", iv: base64ToUint8Array(wrapIvB64) },
    pairKey,
    base64ToUint8Array(wrappedB64)
  );
  const rawBytes = new Uint8Array(rawBuffer);
  const aesKey = await window.crypto.subtle.importKey(
    "raw",
    rawBytes,
    { name: "AES-GCM", length: 256 },
    true,
    ["encrypt", "decrypt"]
  );
  return { aesKey, rawBytes };
}
