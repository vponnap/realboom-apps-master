/**
 * Decodes a request/response body the audit service stores as base64 text (percent-encoded UTF-8 inside).
 * Empty input gives null, which the template shows as nothing.
 */
export function decodeBase64Body(data: string | null | undefined): string | null {
  if (!data) {
    return null;
  }
  return decodeURIComponent(window.atob(data));
}

/** Serialises a header map for the pretty-printer; a missing map gives the JSON text of undefined, as before. */
export function stringifyHeaders(headers: unknown): string {
  return JSON.stringify(headers);
}
