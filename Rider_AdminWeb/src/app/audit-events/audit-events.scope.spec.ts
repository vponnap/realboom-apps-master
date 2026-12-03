import { AUDIT_VIEW_ALL_HEADER, auditScopeHeaders, isOrgWideToken } from './audit-events.scope';

const tokenWith = (claims: object): string => `h.${btoa(JSON.stringify(claims))}.s`;

describe('audit scope headers', () => {
  it('asks to see every organization only for an organization-wide token', () => {
    expect(auditScopeHeaders(tokenWith({ tenantId: 'acme', orgWide: true }))).toEqual({ [AUDIT_VIEW_ALL_HEADER]: 'true' });
  });

  it('sends nothing for an ordinary, malformed or missing token', () => {
    expect(auditScopeHeaders(tokenWith({ tenantId: 'acme' }))).toEqual({});
    expect(auditScopeHeaders(tokenWith({ tenantId: 'acme', orgWide: 'true' }))).toEqual({});
    expect(auditScopeHeaders('garbage')).toEqual({});
    expect(auditScopeHeaders(null)).toEqual({});
    expect(isOrgWideToken(null)).toBe(false);
  });
});
