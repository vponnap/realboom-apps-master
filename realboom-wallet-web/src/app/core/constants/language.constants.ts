import { RouLanguage } from 'rou-shared-lib';

export const DEFAULT_LANGUAGE = 'en';

/** localStorage key of the chosen UI language. */
export const LANGUAGE_STORAGE_KEY = 'app_language';

/** Languages with a JSON file under src/assets/i18n/ (code = file name). Arabic is right-to-left. */
export const SUPPORTED_LANGUAGES: readonly RouLanguage[] = [
  { code: 'en', nativeName: 'English', dir: 'ltr' },
  { code: 'hi', nativeName: 'हिन्दी', dir: 'ltr' },
  { code: 'ta', nativeName: 'தமிழ்', dir: 'ltr' },
  { code: 'te', nativeName: 'తెలుగు', dir: 'ltr' },
  { code: 'kn', nativeName: 'ಕನ್ನಡ', dir: 'ltr' },
  { code: 'ml', nativeName: 'മലയാളം', dir: 'ltr' },
  { code: 'ar', nativeName: 'العربية', dir: 'rtl' },
];

/** Where ngx-translate loads the language files from. */
export const I18N_PREFIX = './assets/i18n/';
export const I18N_SUFFIX = '.json';
