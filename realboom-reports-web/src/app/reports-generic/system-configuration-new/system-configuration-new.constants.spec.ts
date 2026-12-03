import { AbstractControl, Validators } from '@angular/forms';
import en from '../../../assets/i18n/en.json';
import {
  NEXT_BLOCKED_KEYS,
  REPORT_FORMATS,
  REPORT_SCOPES,
  REPORT_SCOPE_LABEL_KEYS,
  REPORT_TYPES,
  STORAGE_PROVIDERS,
  REVIEW_STEP,
  STEP_DONE_FLAGS,
  SYSTEM_CONFIG_CONTROL_LABEL_KEYS,
  SYSTEM_CONFIG_PATTERNS,
  SYSTEM_CONFIG_STEP_COUNT,
  SYSTEM_CONFIG_STEPS,
} from './system-configuration-new.constants';

/** Walks a dotted key through the English catalogue; undefined when a segment is missing. */
function lookup(key: string): unknown {
  return key.split('.').reduce<unknown>((node, part) => (node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined), en);
}

/** True when Angular's pattern validator (which wraps the string in ^(?:...)$ like the template attribute) accepts the value. */
function accepts(pattern: string, value: string): boolean {
  return Validators.pattern(pattern)({ value } as AbstractControl) === null;
}

describe('system configuration constants', () => {
  describe('patterns (identical to the original template attributes)', () => {
    it('product name: letters only, in the original (doubled-backslash) form', () => {
      const p = SYSTEM_CONFIG_PATTERNS.productName;
      expect(accepts(p, 'Switch')).toBe(true);
      expect(accepts(p, '')).toBe(true);
      expect(accepts(p, 'syscfg-006')).toBe(false);
      expect(accepts(p, 'two words')).toBe(false);
    });

    it('key store password: 8-20 chars with lower, upper and a digit', () => {
      const p = SYSTEM_CONFIG_PATTERNS.keyStorePassword;
      expect(accepts(p, 'Passw0rdOk')).toBe(true);
      expect(accepts(p, 'password')).toBe(false);
      expect(accepts(p, 'Sh0rt')).toBe(false);
    });

    it('mongo uri: mongodb:// or mongodb+srv://', () => {
      const p = SYSTEM_CONFIG_PATTERNS.mongoUri;
      expect(accepts(p, 'mongodb://user:pass@host:27017/db?authSource=admin')).toBe(true);
      expect(accepts(p, 'mongodb+srv://cluster.example.net/db')).toBe(true);
      expect(accepts(p, 'postgres://host/db')).toBe(false);
    });

    it('access key, secret key, region, bucket name and path', () => {
      expect(accepts(SYSTEM_CONFIG_PATTERNS.accessKey, 'AKIAIOSFODNN7EXAMPLE')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.accessKey, 'akia-short')).toBe(false);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.secretKey, 'wJalrXUtnFEMI/K7MDENG+bPxRfiCYEXAMPLEKEY')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.secretKey, 'too-short')).toBe(false);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.region, 'ap-south-1')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.region, 'AP_SOUTH')).toBe(false);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.bucketName, 'client-recon-reports-bucket')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.bucketName, 'ab')).toBe(false);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.bucketPath, 'reports/')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.bucketPath, 'reports/system/config')).toBe(false);
    });

    it('host and port', () => {
      expect(accepts(SYSTEM_CONFIG_PATTERNS.host, 'sftp.example.com')).toBe(true);
      expect(accepts(SYSTEM_CONFIG_PATTERNS.host, 'bad host')).toBe(false);
      for (const port of ['1', '22', '8080', '65535']) {
        expect(accepts(SYSTEM_CONFIG_PATTERNS.port, port)).toBe(true);
      }
      for (const port of ['65536', '99999', 'abc', '']) {
        expect(accepts(SYSTEM_CONFIG_PATTERNS.port, port)).toBe(port === '');
      }
    });
  });

  describe('translation key maps are complete in en.json', () => {
    it('storage providers', () => {
      for (const provider of STORAGE_PROVIDERS) {
        expect(lookup(provider.titleKey), provider.titleKey).toEqual(expect.any(String));
        expect(lookup(provider.subtitleKey), provider.subtitleKey).toEqual(expect.any(String));
      }
    });

    it('report formats, types and scopes', () => {
      for (const format of REPORT_FORMATS) {
        expect(lookup(format.subtitleKey), format.subtitleKey).toEqual(expect.any(String));
      }
      for (const type of REPORT_TYPES) {
        expect(lookup(type.titleKey), type.titleKey).toEqual(expect.any(String));
        expect(lookup(type.subtitleKey), type.subtitleKey).toEqual(expect.any(String));
      }
      for (const scope of REPORT_SCOPES) {
        expect(lookup(REPORT_SCOPE_LABEL_KEYS[scope]), scope).toEqual(expect.any(String));
      }
    });

    it('wizard steps: one per step, each with a title, summary and description key', () => {
      expect(SYSTEM_CONFIG_STEPS.length).toBe(SYSTEM_CONFIG_STEP_COUNT);
      expect(STEP_DONE_FLAGS.length).toBe(SYSTEM_CONFIG_STEP_COUNT);
      expect(SYSTEM_CONFIG_STEPS[REVIEW_STEP].key).toBe('review');
      expect(new Set(SYSTEM_CONFIG_STEPS.map((s) => s.key)).size).toBe(SYSTEM_CONFIG_STEPS.length);
      for (const step of SYSTEM_CONFIG_STEPS) {
        for (const key of [step.title, step.summary!, step.description]) {
          expect(lookup(key), key).toEqual(expect.any(String));
        }
      }
      expect(lookup(SYSTEM_CONFIG_STEPS[0].title)).toBe('Application');
      expect(lookup('reports.systemConfig.labels.keyStorePassword')).toBe('Key Store Password');
    });

    it('field labels and "Next" reasons', () => {
      for (const [control, key] of Object.entries(SYSTEM_CONFIG_CONTROL_LABEL_KEYS)) {
        expect(lookup(key), control).toEqual(expect.any(String));
      }
      for (const key of Object.values(NEXT_BLOCKED_KEYS)) {
        expect(lookup(key), key).toEqual(expect.any(String));
      }
    });

    it('keeps the backend codes untranslated', () => {
      expect(STORAGE_PROVIDERS.map((p) => p.key)).toEqual(['CLOUD']);
      expect(REPORT_FORMATS.map((f) => f.key)).toEqual(['XLSX', 'CSV', 'PDF']);
      expect(REPORT_SCOPES).toEqual(['PRODUCT', 'MERCHANT', 'BOTH']);
    });
  });
});
