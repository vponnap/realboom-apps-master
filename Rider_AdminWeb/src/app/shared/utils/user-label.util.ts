import { UserSummary } from '../models/user-summary.models';

/** `#` + the last 8 characters of an id, the short form used across the admin screens. */
export function shortId(id: string): string {
  return id.length > 12 ? '#' + id.slice(-8) : id;
}

/** "Display name (user name)" when the user is known, else the short id; an em dash for no id. */
export function userLabel(id: string | null | undefined, user?: UserSummary | null): string {
  if (!id) return '—';
  const name = user?.displayName || user?.userName || user?.email;
  if (!name) return shortId(id);
  const login = user?.userName && user.userName !== name ? ` (${user.userName})` : '';
  return name + login;
}
