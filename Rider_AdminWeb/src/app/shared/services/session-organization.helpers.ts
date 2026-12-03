import { SESSION_TENANT_CLAIM } from '../constants/session-organization.constants';

/** The claims of an access token, or null when the token is missing or unreadable. */
export function tokenClaims(token: string | null): Record<string, unknown> | null {
  if (!token) return null;
  try {
    const payload = token.split('.')[1];
    const json = decodeURIComponent(
      atob(payload.replace(/-/g, '+').replace(/_/g, '/'))
        .split('')
        .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
        .join(''),
    );
    const claims: unknown = JSON.parse(json);
    return claims && typeof claims === 'object' ? (claims as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

/** The organization id the access token's session works in, or null. */
export function sessionTenantId(token: string | null): string | null {
  const value = tokenClaims(token)?.[SESSION_TENANT_CLAIM];
  return typeof value === 'string' && value ? value : null;
}
