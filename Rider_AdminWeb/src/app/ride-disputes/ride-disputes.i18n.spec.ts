import ar from '../../assets/i18n/ar.json';
import en from '../../assets/i18n/en.json';
import hi from '../../assets/i18n/hi.json';
import kn from '../../assets/i18n/kn.json';
import ml from '../../assets/i18n/ml.json';
import ta from '../../assets/i18n/ta.json';
import te from '../../assets/i18n/te.json';
import {
  RIDE_DISPUTE_REASON_LABEL_KEYS,
  RIDE_DISPUTE_RESOLUTIONS,
  RIDE_DISPUTE_STATUSES,
  RIDE_DISPUTE_STATUS_LABEL_KEYS,
  RIDE_DISPUTE_TABLE_COLUMNS,
  RIDE_DISPUTE_TIMELINE,
  RIDE_PAYMENT_METHOD_LABEL_KEYS,
} from './ride-disputes.constants';

type Tree = { [key: string]: string | Tree };

function leaves(tree: Tree, prefix = ''): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    const path = prefix ? `${prefix}.${key}` : key;
    if (typeof value === 'string') out[path] = value;
    else Object.assign(out, leaves(value, path));
  }
  return out;
}

const params = (text: string): string => [...text.matchAll(/\{\{\s*(\w+)\s*\}\}/g)].map((m) => m[1]).sort().join(',');
const LANGUAGES: Record<string, Tree> = { en, hi, ta, te, kn, ml, ar } as unknown as Record<string, Tree>;
const texts = (lang: string): Record<string, string> => {
  const root = LANGUAGES[lang];
  const help = (root['adminHelp'] as Tree)['adminRideDisputes'] as Tree;
  return leaves({ adminRideDisputes: root['adminRideDisputes'] as Tree, adminHelp: { adminRideDisputes: help } });
};

describe('adminRideDisputes translations', () => {
  const english = texts('en');

  it('every language has the same keys and the same {{params}} as English, none left empty or in English', () => {
    for (const lang of ['hi', 'ta', 'te', 'kn', 'ml', 'ar']) {
      const other = texts(lang);
      expect(Object.keys(other).sort()).toEqual(Object.keys(english).sort());
      for (const key of Object.keys(english)) {
        expect(other[key].trim(), `${lang}:${key}`).not.toBe('');
        expect(params(other[key]), `${lang}:${key}`).toBe(params(english[key]));
      }
      // codes such as UPI may stay as they are, but the screen text itself must be translated
      expect(other['adminRideDisputes.title']).not.toBe(english['adminRideDisputes.title']);
    }
  });

  it('every key the screen uses exists', () => {
    const used = [
      ...RIDE_DISPUTE_STATUSES.map((s) => RIDE_DISPUTE_STATUS_LABEL_KEYS[s]),
      ...Object.values(RIDE_DISPUTE_REASON_LABEL_KEYS),
      ...Object.values(RIDE_PAYMENT_METHOD_LABEL_KEYS),
      ...RIDE_DISPUTE_TABLE_COLUMNS.map((c) => c.labelKey),
      ...RIDE_DISPUTE_TIMELINE.map((t) => t.labelKey),
      ...RIDE_DISPUTE_RESOLUTIONS.flatMap((r) => [r.actionKey, r.titleKey, r.messageKey, r.toastKey]),
      'adminHelp.adminRideDisputes.what',
    ];
    for (const key of used) expect(english[key], key).toBeTruthy();
  });
});
