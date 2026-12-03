/**
 * Keeps one `Idempotency-Key` per submission. The key is generated on the first attempt and reused while the user
 * retries the SAME request (same target and body), so a retry after a timeout or network error can never post the
 * value twice; a changed request or a {@link reset} (after success, or when the form closes) starts a new key.
 */
export class IdempotencyKeyHolder {
  private key: string | null = null;
  private fingerprint: string | null = null;

  /** Key for `request` (anything JSON-serialisable that identifies the submission). */
  keyFor(request: unknown): string {
    const fingerprint = JSON.stringify(request);
    if (this.key === null || fingerprint !== this.fingerprint) {
      this.key = newIdempotencyKey();
      this.fingerprint = fingerprint;
    }
    return this.key;
  }

  reset(): void {
    this.key = null;
    this.fingerprint = null;
  }
}

/** A random UUID v4 (crypto.randomUUID, with a getRandomValues fallback for non-secure dev origins). */
export function newIdempotencyKey(): string {
  const c: Crypto | undefined = typeof crypto !== 'undefined' ? crypto : undefined;
  if (c && typeof c.randomUUID === 'function') return c.randomUUID();
  const bytes = new Uint8Array(16);
  if (c) c.getRandomValues(bytes);
  else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
