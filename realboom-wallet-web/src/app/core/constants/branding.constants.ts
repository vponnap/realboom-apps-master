import { BrandingConfig } from '../models/branding.models';

/**
 * Last-resort branding used only when environment.configFile can't be fetched or parsed (same values as
 * src/assets/config/default/default.json, which is the source of truth).
 */
export const FALLBACK_BRANDING: BrandingConfig = {
  appName: 'RailCab',
  tagline: 'Your ride, on track.',
  poweredBy: 'Powered by Heuristiq Gateway Solutions',
  logoImagePath: 'assets/config/realboom/logo.png',
  favicon: 'assets/config/realboom/logo.png',
};

/** Translation key of the browser tab title; `{{appName}}` is the deployment's brand name. */
export const APP_TITLE_KEY = 'walletApp.app.title';
