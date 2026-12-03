import ar from '../../assets/i18n/ar.json';
import en from '../../assets/i18n/en.json';
import hi from '../../assets/i18n/hi.json';
import kn from '../../assets/i18n/kn.json';
import ml from '../../assets/i18n/ml.json';
import ta from '../../assets/i18n/ta.json';
import te from '../../assets/i18n/te.json';
import { LEDGER_CHECK_OUTCOME_LABEL_KEYS, PAYOUT_STATUS_LABEL_KEYS } from './cash-ops.constants';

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
const cashOps = (lang: string): Record<string, string> => leaves({ adminCashOps: (LANGUAGES[lang]['adminCashOps'] as Tree) });

/** The cash operation screens are translated in all seven languages, with the same keys and {{params}}. */
describe('adminCashOps translations', () => {
  const english = cashOps('en');

  it('has every key and the same {{params}} in all seven languages', () => {
    for (const lang of Object.keys(LANGUAGES)) {
      const other = cashOps(lang);
      expect(Object.keys(other).sort(), lang).toEqual(Object.keys(english).sort());
      for (const [key, text] of Object.entries(other)) {
        expect(text.trim(), `${lang} ${key}`).not.toBe('');
        expect(params(text), `${lang} ${key}`).toBe(params(english[key]));
      }
    }
  });

  it('does not copy the English text into the other languages', () => {
    for (const lang of ['hi', 'ta', 'te', 'kn', 'ml', 'ar']) {
      const other = cashOps(lang);
      const same = Object.keys(english).filter((key) => other[key] === english[key] && /[A-Za-z]{4}/.test(english[key]));
      expect(same, lang).toEqual([]);
    }
  });

  it('translates every payout status and ledger check outcome a screen can show', () => {
    for (const key of [...Object.values(PAYOUT_STATUS_LABEL_KEYS), ...Object.values(LEDGER_CHECK_OUTCOME_LABEL_KEYS)]) {
      expect(english[key], key).toBeTruthy();
    }
  });
});
