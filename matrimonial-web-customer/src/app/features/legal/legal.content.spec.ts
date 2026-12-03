import { describe, expect, it } from 'vitest';
import { buildLegalDoc } from './legal.content';

const ctx = { appName: 'Pasupu Kumkuma' };

describe('legal.content', () => {
  it('has a title, an intro and non-empty sections for both documents', () => {
    for (const kind of ['terms', 'privacy'] as const) {
      const doc = buildLegalDoc(kind, ctx);
      expect(doc.title.length).toBeGreaterThan(0);
      expect(doc.intro).toContain('Pasupu Kumkuma');
      expect(doc.sections.length).toBeGreaterThanOrEqual(8);
      for (const s of doc.sections) {
        expect(s.heading.length, kind).toBeGreaterThan(0);
        expect(s.paragraphs.length + (s.bullets?.length ?? 0), `${kind}: ${s.heading}`).toBeGreaterThan(0);
      }
    }
  });

  it('shows a visible [placeholder] for every company detail that has not been filled in', () => {
    const text = JSON.stringify(buildLegalDoc('terms', ctx));
    expect(text).toContain('[company legal name]');
    expect(text).toContain('[registered address]');
    expect(text).toContain('[Grievance Officer name]');
  });

  it('uses the configured company details and leaves no placeholder for them', () => {
    const doc = buildLegalDoc('privacy', {
      appName: 'Pasupu Kumkuma',
      legalName: 'Heuristiq Pvt Ltd',
      legalAddress: 'Hyderabad',
      grievanceOfficer: 'A. Rao',
      grievanceEmail: 'grievance@example.com',
    });
    const text = JSON.stringify(doc);
    expect(text).toContain('Heuristiq Pvt Ltd');
    expect(text).toContain('grievance@example.com');
    expect(text).not.toContain('[company legal name]');
    expect(text).not.toContain('[Grievance Officer name]');
  });

  it('falls back to the support e-mail when no grievance e-mail is set', () => {
    const text = JSON.stringify(buildLegalDoc('terms', { appName: 'X', supportEmail: 'help@example.com' }));
    expect(text).toContain('help@example.com');
  });
});
