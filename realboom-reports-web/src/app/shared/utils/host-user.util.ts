/** Key under which Rider_Web stores the signed-in user (AuthService); this remote only reads it. */
const HOST_USER_STORAGE_KEY = 'user_data';

/** The part of Rider_Web's stored user this remote reads. */
interface HostUser {
  email?: string;
}

/**
 * E-mail of the signed-in Rider_Web user, or an empty text when none is stored (or the storage is unreadable).
 * Replaces the original app's `localStorage.email` read; the session itself belongs to the host.
 */
export function hostUserEmail(): string {
  try {
    const raw = localStorage.getItem(HOST_USER_STORAGE_KEY);
    const user = raw ? (JSON.parse(raw) as HostUser | null) : null;
    return typeof user?.email === 'string' ? user.email : '';
  } catch {
    return '';
  }
}
