/** The envelope every UAM endpoint wraps its answer in. */
export interface UamEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject?: T;
}

/**
 * Returns the payload of a successful UAM envelope and throws the `{ error: { message } }` shape the screens already
 * read when UAM answered with `success: false`.
 */
export function unwrapUamEnvelope<T>(response: UamEnvelope<T>, fallbackMessage: string): T {
  if (!response.success) {
    const message = response.message || fallbackMessage;
    throw { error: { message } };
  }
  return response.responseObject as T;
}
