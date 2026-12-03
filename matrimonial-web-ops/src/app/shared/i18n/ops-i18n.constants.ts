/** Languages the portal ships translations for (same set as Rider_Web / Rider_AdminWeb). */
export const OPS_SUPPORTED_LANGUAGES = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'] as const;
export type OpsLanguage = (typeof OPS_SUPPORTED_LANGUAGES)[number];

export const OPS_DEFAULT_LANGUAGE: OpsLanguage = 'en';

/** localStorage key the host (Rider_Web) stores the chosen UI language under. */
export const OPS_LANGUAGE_STORAGE_KEY = 'app_language';

/** Nested translation tree as stored in the JSON bundles. */
export interface OpsTranslationTree {
  [key: string]: string | OpsTranslationTree;
}

/**
 * Per-language bundles, imported lazily so a user only downloads the language they use. They are
 * compiled into the remote on purpose: a federated remote's own asset folder is not served by the
 * host, so fetching `assets/i18n/{lang}.json` over HTTP would not work inside Rider_Web.
 */
export const OPS_TRANSLATION_LOADERS: Record<OpsLanguage, () => Promise<{ default: OpsTranslationTree }>> = {
  en: () => import('../../../assets/i18n/en.json'),
  hi: () => import('../../../assets/i18n/hi.json'),
  ta: () => import('../../../assets/i18n/ta.json'),
  te: () => import('../../../assets/i18n/te.json'),
  kn: () => import('../../../assets/i18n/kn.json'),
  ml: () => import('../../../assets/i18n/ml.json'),
  ar: () => import('../../../assets/i18n/ar.json'),
};
