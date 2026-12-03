import { USER_DATA_STORAGE_KEY } from '../constants/auth.constants';
import { User } from '../models/auth.models';

/**
 * Id of the signed-in user from the stored session (rou-shared-lib's default DMS owner). Reads storage directly
 * because it is called from module configuration, outside an injection context.
 */
export function currentUserId(): string | null {
  try {
    const raw = localStorage.getItem(USER_DATA_STORAGE_KEY);
    return raw ? ((JSON.parse(raw) as Partial<User>).id ?? null) : null;
  } catch {
    return null;
  }
}
