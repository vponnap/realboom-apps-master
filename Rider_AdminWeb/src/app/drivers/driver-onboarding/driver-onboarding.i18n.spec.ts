import ar from '../../../assets/i18n/ar.json';
import en from '../../../assets/i18n/en.json';
import hi from '../../../assets/i18n/hi.json';
import kn from '../../../assets/i18n/kn.json';
import ml from '../../../assets/i18n/ml.json';
import ta from '../../../assets/i18n/ta.json';
import te from '../../../assets/i18n/te.json';

type Tree = { [key: string]: string | Tree };

function leaves(tree: Tree, prefix = ''): Record<string, string> {
  const out: Record<string, string> = {};
  for (const [key, value] of Object.entries(tree)) {
    const path = prefix ? `${prefix}.${key}` : key;
    if (typeof value === 'string') { out[path] = value; } else { Object.assign(out, leaves(value, path)); }
  }
  return out;
}

const LANGUAGES: Record<string, Tree> = { en, hi, ta, te, kn, ml, ar } as unknown as Record<string, Tree>;
/** The onboarding page's own texts: the form (with the organization and franchise placement). */
const onboardingTexts = (lang: string): Record<string, string> =>
  leaves(((LANGUAGES[lang]['adminDrivers'] as Tree)['onboardingForm'] as Tree), 'adminDrivers.onboardingForm');

describe('driver onboarding translations', () => {
  const english = onboardingTexts('en');

  it('has the placement texts in all seven languages with the same keys', () => {
    expect(english['adminDrivers.onboardingForm.placement.companyRun']).toBe('Company-run (no franchise)');
    for (const lang of Object.keys(LANGUAGES)) {
      const other = onboardingTexts(lang);
      expect(Object.keys(other).sort(), lang).toEqual(Object.keys(english).sort());
      for (const [key, text] of Object.entries(other)) expect(text.trim(), `${lang} ${key}`).not.toBe('');
    }
  });

  it('does not copy the English placement texts into the other languages', () => {
    const placement = Object.keys(english).filter((key) => key.includes('.placement.') || key.endsWith('.progress'));
    for (const lang of ['hi', 'ta', 'te', 'kn', 'ml', 'ar']) {
      const other = onboardingTexts(lang);
      expect(placement.filter((key) => other[key] === english[key]), lang).toEqual([]);
    }
  });
});
