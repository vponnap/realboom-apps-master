import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { FALLBACK_BRANDING } from '../constants/branding.constants';
import { BrandingConfig } from '../models/branding.models';

/**
 * Loads the deployment's branding JSON (environment.configFile) once at startup, from an app initializer, so every
 * component can read `branding` synchronously afterwards. Not part of i18n: brand strings are per deployment.
 */
@Injectable({ providedIn: 'root' })
export class BrandingService {
  private current: BrandingConfig = FALLBACK_BRANDING;

  get branding(): BrandingConfig {
    return this.current;
  }

  /** Never rejects: falls back to the default branding on any failure. */
  async load(): Promise<void> {
    const url = environment.configFile;
    try {
      // fetch (not HttpClient) keeps the request out of the auth interceptor; no-cache revalidates so an edited
      // JSON takes effect after a deploy.
      const response = await fetch(url, { headers: { 'Cache-Control': 'no-cache' } });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const json: unknown = await response.json();
      if (!json || typeof json !== 'object') throw new Error('branding JSON is not an object');
      // Merge over the fallback so a JSON missing a field degrades gracefully.
      this.current = { ...FALLBACK_BRANDING, ...(json as Partial<BrandingConfig>) };
    } catch (err) {
      console.warn(`[BrandingService] Failed to load branding from "${url}"; using default branding.`, err);
      this.current = FALLBACK_BRANDING;
    }
  }
}
