/** Header the gateway marks an organization-wide caller with; the client cannot set it (the gateway strips it). */
export const AUDIT_VIEW_ALL_HEADER = 'X-View-All-Organizations';

/** Claim of the access token that marks an organization-wide caller. */
const ORG_WIDE_CLAIM = 'orgWide';

/** True when the access token marks an organization-wide caller (the only kind the audit service lets look across organizations). */
export function isOrgWideToken(token: string | null): boolean {
  if (!token) return false;
  try {
    const payload = token.split('.')[1];
    const json = decodeURIComponent(
      atob(payload.replace(/-/g, '+').replace(/_/g, '/'))
        .split('')
        .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
        .join(''),
    );
    return (JSON.parse(json) as Record<string, unknown>)[ORG_WIDE_CLAIM] === true;
  } catch {
    return false;
  }
}

/**
 * Headers for a call to the audit service. An organization-wide caller asks to see every organization's events; the audit
 * service widens only when the gateway has also marked the request organization-wide from the verified token, so this
 * header alone changes nothing for anyone else. Everyone else sends nothing and sees only their own organization.
 */
export function auditScopeHeaders(token: string | null): Record<string, string> {
  return isOrgWideToken(token) ? { [AUDIT_VIEW_ALL_HEADER]: 'true' } : {};
}
