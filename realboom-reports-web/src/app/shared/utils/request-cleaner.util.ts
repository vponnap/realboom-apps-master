/**
 * The original app registered an HTTP interceptor that removed empty values from every JSON request body. A federated
 * remote cannot add interceptors to the host's HttpClient, so PostService applies this itself.
 */

/** True for the values the original request cleaner dropped: '', null, [] and {} (a Date is kept). */
function isEmptyValue(value: unknown): boolean {
  if (value === '' || value === null) return true;
  if (Array.isArray(value)) return value.length === 0;
  return typeof value === 'object' && value !== null && !(value instanceof Date) && Object.keys(value).length === 0;
}

/**
 * Same behaviour as the original RequestCleanerInterceptor: serialises with a replacer that drops '', null, empty
 * arrays and empty objects at any depth, then parses the text back. FormData and Blob bodies are returned untouched.
 */
export function removeEmptyValues<T>(body: T): T {
  if (body === null || body === undefined || body instanceof FormData || body instanceof Blob) return body;
  const text = JSON.stringify(body, (_key, value: unknown) => (isEmptyValue(value) ? undefined : value));
  return (text === undefined ? body : JSON.parse(text)) as T;
}
