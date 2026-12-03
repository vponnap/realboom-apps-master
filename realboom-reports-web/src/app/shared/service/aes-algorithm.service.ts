import { Injectable } from '@angular/core';
// import * as CryptoJS from 'crypto-js';
@Injectable({
  providedIn: 'root'
})
export class AesAlgorithmService {
  private aesKey: string | null = null;
  private keyIndex: string | null = null;

  setContext(aesKey: string, keyIndex: string) {
    this.aesKey = aesKey;
    this.keyIndex = keyIndex;
  }

  getAesKey(): string | null {
    return this.aesKey;
  }

  getKeyIndex(): string | null {
    return this.keyIndex;
  }

  clear() {
    this.aesKey = null;
    this.keyIndex = null;
  }
  base64ToArrayBuffer(b64: string): Uint8Array {
    const binary = atob(b64);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes;
  }
  async importAesKeyFromBackend(base64Key: string): Promise<CryptoKey> {
    const uint8 = this.base64ToArrayBuffer(base64Key);
    const raw = new Uint8Array([...uint8]).buffer;
    return crypto.subtle.importKey(
      "raw",
      raw,
      { name: "AES-GCM" },
      false,
      ["encrypt", "decrypt"]
    );
  }
  arrayBufferToBase64(buffer: ArrayBuffer): string {
    return btoa(String.fromCharCode(...new Uint8Array(buffer)));
  }
  private isAlreadyEncrypted(value: string, aesKey: string): Promise<boolean> {
    try {
      const combined = this.base64ToArrayBuffer(value);
      if (combined.byteLength <= 12) {
        return Promise.resolve(false);
      }
      const iv = combined.slice(0, 12);
      const cipherBytes = combined.slice(12);
      return this.importAesKeyFromBackend(aesKey)
        .then(key =>
          crypto.subtle.decrypt(
            { name: 'AES-GCM', iv },
            key,
            cipherBytes
          )
        )
        .then(() => true)   // decrypt succeeded → encrypted
        .catch(() => false); // decrypt failed → not encrypted
    } catch {
      return Promise.resolve(false);
    }
  }
  async encryptAESGCM(plainText: string, aeskey: string): Promise<string> {
    if (!plainText) {
      return plainText;
    }
    if (await this.isAlreadyEncrypted(plainText, aeskey)) {
      return plainText;
    }
    const encoder = new TextEncoder();
    const key = await this.importAesKeyFromBackend(aeskey);
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const encrypted = await crypto.subtle.encrypt(
      { name: "AES-GCM", iv, }, key, encoder.encode(plainText));
    const combined = new Uint8Array(iv.length + encrypted.byteLength);
    combined.set(iv, 0);
    combined.set(new Uint8Array(encrypted), iv.length);
    return this.arrayBufferToBase64(combined.buffer);
  }
  async decryptAESGCM(cipherText: string, aesKey: string): Promise<string> {
    const combinedArray = this.base64ToArrayBuffer(cipherText);
    const iv = combinedArray.slice(0, 12);
    const cipherBytes = combinedArray.slice(12);
    const key = await this.importAesKeyFromBackend(aesKey);
    const decryptedArrayBuffer = await crypto.subtle.decrypt(
      {
        name: "AES-GCM",
        iv: iv,
      },
      key,
      cipherBytes
    );
    const decoder = new TextDecoder();
    return decoder.decode(decryptedArrayBuffer);
  }
}
