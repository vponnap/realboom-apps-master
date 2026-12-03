import { BrandingConfig } from '../models/branding.models';

/**
 * Last-resort branding used only when environment.configFile can't be fetched or parsed (same values as
 * src/assets/config/default/default.json, which is the source of truth).
 */
export const FALLBACK_BRANDING: BrandingConfig = {
  appName: 'Pasupu Kumkuma',
  tagline: 'Matrimony - find your life partner.',
  poweredBy: 'Powered by Heuristiq Gateway Solutions',
  logoImagePath: 'assets/pasupu-kunkuma-logo.png',
  favicon: 'assets/pasupu-kunkuma-logo.png',
};

/** Translation key of the browser tab title; `{{appName}}` is the deployment's brand name. */
export const APP_TITLE_KEY = 'customerApp.app.title';
