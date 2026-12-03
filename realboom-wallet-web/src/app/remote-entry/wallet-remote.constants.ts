/** Where Rider_Web mounts this portal (app-routing-module.ts, path 'wallet'); the screens' absolute links are built on it. */
export const WALLET_HOST_BASE = '/wallet';

/** Rider_Web's sign-in page, used instead of this app's own login screen. */
export const WALLET_HOST_LOGIN_PATH = '/auth/login';

/** Where Rider_Web sends a signed-in user who holds no wallet privilege. */
export const WALLET_HOST_DENIED_PATH = '/today';

/** Languages the portal ships translations for (same set as Rider_Web). */
export const WALLET_SUPPORTED_LANGUAGES = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'] as const;
export type WalletLanguage = (typeof WALLET_SUPPORTED_LANGUAGES)[number];
export const WALLET_DEFAULT_LANGUAGE: WalletLanguage = 'en';

/** Nested translation tree as stored in the JSON bundles. */
export interface WalletTranslationTree {
  [key: string]: string | WalletTranslationTree;
}

/**
 * Per-language bundles, compiled into the remote and imported lazily: a federated remote's own asset folder is not
 * served by Rider_Web, so fetching `assets/i18n/{lang}.json` over HTTP would not work inside it.
 */
export const WALLET_TRANSLATION_LOADERS: Record<WalletLanguage, () => Promise<{ default: WalletTranslationTree }>> = {
  en: () => import('../../assets/i18n/en.json'),
  hi: () => import('../../assets/i18n/hi.json'),
  ta: () => import('../../assets/i18n/ta.json'),
  te: () => import('../../assets/i18n/te.json'),
  kn: () => import('../../assets/i18n/kn.json'),
  ml: () => import('../../assets/i18n/ml.json'),
  ar: () => import('../../assets/i18n/ar.json'),
};
