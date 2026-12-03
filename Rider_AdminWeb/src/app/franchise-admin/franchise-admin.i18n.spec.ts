import ar from '../../assets/i18n/ar.json';
import en from '../../assets/i18n/en.json';
import hi from '../../assets/i18n/hi.json';
import kn from '../../assets/i18n/kn.json';
import ml from '../../assets/i18n/ml.json';
import ta from '../../assets/i18n/ta.json';
import te from '../../assets/i18n/te.json';
import {
  CASHBACK_LABEL_KEYS, FEE_TYPE_LABEL_KEYS, FRANCHISE_ERROR_CODE_KEYS, GST_TREATMENT_LABEL_KEYS, PARTY_LABEL_KEYS, PAYOUT_STATUS_LABEL_KEYS,
  EVENT_TYPE_LABEL_KEYS, PERCENTAGE_BASE_LABEL_KEYS, PLACE_TYPES, PLACE_TYPE_LABEL_KEYS, ROUNDING_LABEL_KEYS, RULE_KIND_LABEL_KEYS, RULE_PHASE_LABEL_KEYS, SCOPE_LEVEL_LABEL_KEYS,
  TIER_MODE_LABEL_KEYS,
} from './franchise-admin.constants';
import {
  BLOCKED_REASON_LABEL_KEYS, CASHBACK_STATUS_LABEL_KEYS, CHARGE_STATUS_LABEL_KEYS, DRIVER_SUBSCRIPTION_STATUS_LABEL_KEYS, SUBSCRIPTION_PERIOD_LABEL_KEYS,
} from './driver-subscriptions.constants';

type Tree = { [key: string]: string | Tree };

function leaves(tree: Tree, prefix = ''): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    const path = prefix ? `${prefix}.${key}` : key;
    if (typeof value === 'string') { out[path] = value; } else { Object.assign(out, leaves(value, path)); }
  }
  return out;
}

const params = (text: string): string => [...text.matchAll(/\{\{\s*(\w+)\s*\}\}/g)].map((m) => m[1]).sort().join(',');
const LANGUAGES: Record<string, Tree> = { en, hi, ta, te, kn, ml, ar } as unknown as Record<string, Tree>;
const franchise = (lang: string): Record<string, string> => leaves({ adminFranchise: (LANGUAGES[lang]['adminFranchise'] as Tree) });

describe('adminFranchise translations', () => {
  const english = franchise('en');

  it('has every key and the same {{params}} in all seven languages', () => {
    for (const lang of Object.keys(LANGUAGES)) {
      const other = franchise(lang);
      expect(Object.keys(other).sort(), lang).toEqual(Object.keys(english).sort());
      for (const [key, text] of Object.entries(other)) {
        expect(text.trim(), `${lang} ${key}`).not.toBe('');
        expect(params(text), `${lang} ${key}`).toBe(params(english[key]));
      }
    }
  });

  it('does not copy the English text into the other languages', () => {
    for (const lang of ['hi', 'ta', 'te', 'kn', 'ml', 'ar']) {
      const other = franchise(lang);
      const same = Object.keys(english).filter((key) => other[key] === english[key] && /[A-Za-z]{4}/.test(english[key]));
      expect(same, lang).toEqual([]);
    }
  });

  it('translates every enumeration, phase and error code that a screen can show', () => {
    const maps = [
      SCOPE_LEVEL_LABEL_KEYS, FEE_TYPE_LABEL_KEYS, PERCENTAGE_BASE_LABEL_KEYS, GST_TREATMENT_LABEL_KEYS, ROUNDING_LABEL_KEYS, CASHBACK_LABEL_KEYS,
      PARTY_LABEL_KEYS, RULE_KIND_LABEL_KEYS, PAYOUT_STATUS_LABEL_KEYS, RULE_PHASE_LABEL_KEYS, FRANCHISE_ERROR_CODE_KEYS, PLACE_TYPE_LABEL_KEYS,
      TIER_MODE_LABEL_KEYS, EVENT_TYPE_LABEL_KEYS, SUBSCRIPTION_PERIOD_LABEL_KEYS, DRIVER_SUBSCRIPTION_STATUS_LABEL_KEYS, BLOCKED_REASON_LABEL_KEYS, CHARGE_STATUS_LABEL_KEYS,
      CASHBACK_STATUS_LABEL_KEYS,
    ];
    for (const map of maps) {
      for (const key of Object.values(map)) { expect(english[key], key).toBeTruthy(); }
    }
  });

  it('has a label for every place type and every mode of the place-type tier', () => {
    expect(Object.keys(PLACE_TYPE_LABEL_KEYS).sort()).toEqual([...PLACE_TYPES].sort());
    expect(Object.keys(TIER_MODE_LABEL_KEYS).sort()).toEqual(['OFF', 'ON', 'SHADOW']);
  });

  it('keeps the shared texts the screens borrow', () => {
    const shared = leaves({ adminShared: (en as unknown as { adminShared: Tree }).adminShared });
    for (const key of [
      'adminShared.buttons.apply', 'adminShared.buttons.reset', 'adminShared.buttons.save', 'adminShared.buttons.cancel', 'adminShared.buttons.edit',
      'adminShared.buttons.view', 'adminShared.buttons.close', 'adminShared.buttons.refresh', 'adminShared.fields.all', 'adminShared.fields.status',
      'adminShared.fields.from', 'adminShared.fields.to', 'adminShared.fields.yes', 'adminShared.fields.no', 'adminShared.table.actions',
      'adminShared.validation.required', 'adminShared.validation.dateOrder', 'adminShared.pageHeader.loading',
    ]) {
      expect(shared[key], key).toBeTruthy();
    }
  });
});
