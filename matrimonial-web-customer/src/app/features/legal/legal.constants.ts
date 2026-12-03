/** Audit screen keys (never rename or translate once released). */
export const LEGAL_SCREEN_KEYS = {
  terms: 'legal.terms',
  privacy: 'legal.privacy',
} as const;

/**
 * Shows a "draft, have your legal adviser review it" notice on both pages. The texts in legal.content.ts are a
 * starting draft written for a matrimony service in India: set this to false only after they have been reviewed and
 * the company details are filled in the branding JSON (legalName, legalAddress, grievanceOfficer, grievanceEmail).
 */
export const LEGAL_DRAFT_NOTICE = true;

/** Date shown as "Last updated" (change it whenever the texts change). */
export const LEGAL_LAST_UPDATED = '2026-10-18';

export type LegalKind = 'terms' | 'privacy';
