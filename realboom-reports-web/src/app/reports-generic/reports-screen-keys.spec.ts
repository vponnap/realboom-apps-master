import { ROUTE_SCREEN_KEY_DATA_KEY } from '../core/constants/reports-access.constants';
import { REPORTS_SCREEN_KEYS } from '../core/constants/screen-keys.constants';
import { REPORTS_ROUTE_CONFIG } from './reports-generic-routing.module';

/** Matches Rider_AuditService's screen key pattern. */
const KEY_FORMAT = /^[a-z][a-z0-9_-]*(\.[a-z0-9_-]+)*$/;

function keyOf(path: string): unknown {
  return REPORTS_ROUTE_CONFIG.find((r) => r.path === path)?.data?.[ROUTE_SCREEN_KEY_DATA_KEY];
}

describe('reports audit screen keys', () => {
  it('are valid, at most 100 characters and unique', () => {
    const keys = Object.values(REPORTS_SCREEN_KEYS) as string[];
    for (const key of keys) {
      expect(key).toMatch(KEY_FORMAT);
      expect(key.length).toBeLessThanOrEqual(100);
    }
    expect(new Set(keys).size).toBe(keys.length);
  });

  it('are on every screen route, and each route of a form mode reports a key of its own', () => {
    const screens = REPORTS_ROUTE_CONFIG.filter((r) => !r.redirectTo);
    expect(screens.length).toBeGreaterThan(0);
    for (const route of screens) {
      expect(keyOf(route.path ?? ''), `route "${route.path}"`).toEqual(expect.any(String));
    }
    for (const [base, form, create, edit] of [
      ['reports-custom-fields', 'customFieldsForm', 'customFieldsCreate', 'customFieldsEdit'],
      ['reports-config', 'reportConfigForm', 'reportConfigCreate', 'reportConfigEdit'],
      ['system-config', 'systemConfigForm', 'systemConfigCreate', 'systemConfigEdit'],
      ['report-template', 'templatesForm', 'templatesCreate', 'templatesEdit'],
    ] as const) {
      expect(keyOf(base)).toBe(REPORTS_SCREEN_KEYS[form]);
      expect(keyOf(`${base}/cre`)).toBe(REPORTS_SCREEN_KEYS[create]);
      expect(keyOf(`${base}/:id`)).toBe(REPORTS_SCREEN_KEYS[edit]);
    }
  });

  it('keeps the keys the list screens already reported', () => {
    expect(keyOf('home')).toBe('reports.dashboard');
    expect(keyOf('csearch/REPORTS')).toBe('reports.generated_reports');
    expect(keyOf('csearch/AUDITLOG')).toBe('reports.audit_logs');
  });
});
