/** Where Rider_Web sends a signed-in user who may not open a screen of this portal. */
export const REPORTS_HOST_DENIED_PATH = '/today';

/** Translation key of the toast shown when a screen is refused for a missing privilege; `{{codes}}` lists them. */
export const REPORTS_NO_ACCESS_KEY = 'reports.shared.errors.noAccess';

/** Languages the portal ships translations for (same set as Rider_Web). */
export const REPORTS_SUPPORTED_LANGUAGES = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'] as const;
export type ReportsLanguage = (typeof REPORTS_SUPPORTED_LANGUAGES)[number];
export const REPORTS_DEFAULT_LANGUAGE: ReportsLanguage = 'en';

/** Nested translation tree as stored in the JSON bundles. */
export interface ReportsTranslationTree {
  [key: string]: string | ReportsTranslationTree;
}

/**
 * Per-language bundles, compiled into the remote and imported lazily: a federated remote's own asset folder is not
 * served by Rider_Web, so fetching `assets/i18n/{lang}.json` over HTTP would not work inside it.
 */
export const REPORTS_TRANSLATION_LOADERS: Record<ReportsLanguage, () => Promise<{ default: ReportsTranslationTree }>> = {
  en: () => import('../../assets/i18n/en.json'),
  hi: () => import('../../assets/i18n/hi.json'),
  ta: () => import('../../assets/i18n/ta.json'),
  te: () => import('../../assets/i18n/te.json'),
  kn: () => import('../../assets/i18n/kn.json'),
  ml: () => import('../../assets/i18n/ml.json'),
  ar: () => import('../../assets/i18n/ar.json'),
};

/** Class that scopes the portal's styles (reports-shell.scss); also put on every dialog panel the portal opens. */
export const REPORTS_STYLE_SCOPE_CLASS = 'rpt-host';
