/**
 * Filename from a Content-Disposition header (`attachment; filename="bookings-2026-10-06.csv"`, or the RFC 5987
 * `filename*=UTF-8''...` form). Returns null when absent. Path separators are stripped.
 */
export function filenameFromContentDisposition(header: string | null | undefined): string | null {
  if (!header) return null;
  const star = /filename\*\s*=\s*(?:[\w-]+'[^']*')?([^;]+)/i.exec(header);
  const plain = /filename\s*=\s*(?:"([^"]*)"|([^;]+))/i.exec(header);
  let raw = star?.[1]?.trim() ?? plain?.[1] ?? plain?.[2]?.trim() ?? '';
  if (!raw) return null;
  if (star) {
    try {
      raw = decodeURIComponent(raw);
    } catch {
      /* keep the raw value */
    }
  }
  const safe = raw.replace(/[\\/]+/g, '_').trim();
  return safe || null;
}

/** Saves a blob through a temporary anchor (the browser's normal download). Safe to call from any handler. */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  try {
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.rel = 'noopener';
    link.style.display = 'none';
    document.body.appendChild(link);
    link.click();
    link.remove();
  } finally {
    // Revoke on the next tick so the download has started.
    setTimeout(() => URL.revokeObjectURL(url), 0);
  }
}

/** Reads a blob as text (jsdom and older browsers lack Blob.text). */
export function readBlobText(blob: Blob): Promise<string> {
  if (typeof blob.text === 'function') return blob.text();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result ?? ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(blob);
  });
}
