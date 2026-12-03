import { Injectable, inject } from '@angular/core';
import { Observable, of } from 'rxjs';
import { catchError, map, shareReplay } from 'rxjs/operators';
import { COUNTRY_CODE_KEY, DEFAULT_COUNTRY_CODE, FEATURES_PATH, FEATURE_FALLBACK, FEATURE_KEYS, ORGANIZATION_CODE_KEY } from '../constants/self-registration.constants';
import { SelfRegistrationFeatures } from '../models/self-registration.models';
import { ApiService } from './api.service';

/**
 * Reads the deployment's self-registration and plan settings once. The call needs no token, so the login page can use it before
 * sign-in. When it cannot be read the safe answer is used (no sign-up offered, nothing purchasable): hiding a control is only
 * a hint, the server refuses the call anyway.
 */
@Injectable({ providedIn: 'root' })
export class SelfRegistrationConfigService {
  private readonly api = inject(ApiService);
  private features$?: Observable<SelfRegistrationFeatures>;

  /** The settings, fetched on first use and shared by every caller. */
  features(): Observable<SelfRegistrationFeatures> {
    this.features$ ??= this.api.get<Record<string, unknown>>(FEATURES_PATH).pipe(
      map((flags) => ({
        registrationEnabled: flag(flags, FEATURE_KEYS.registrationEnabled, FEATURE_FALLBACK.registrationEnabled),
        passwordAtSignup: flag(flags, FEATURE_KEYS.passwordAtSignup, FEATURE_FALLBACK.passwordAtSignup),
        plansVisible: flag(flags, FEATURE_KEYS.plansVisible, FEATURE_FALLBACK.plansVisible),
        selfPurchase: flag(flags, FEATURE_KEYS.selfPurchase, FEATURE_FALLBACK.selfPurchase),
        organizationCode: text(flags, ORGANIZATION_CODE_KEY),
        defaultCountryCode: text(flags, COUNTRY_CODE_KEY) ?? DEFAULT_COUNTRY_CODE,
      })),
      catchError(() => of({ ...FEATURE_FALLBACK, organizationCode: null, defaultCountryCode: DEFAULT_COUNTRY_CODE })),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.features$;
  }
}

function flag(flags: Record<string, unknown> | null | undefined, key: string, fallback: boolean): boolean {
  const value = flags?.[key];
  return typeof value === 'boolean' ? value : fallback;
}

function text(flags: Record<string, unknown> | null | undefined, key: string): string | null {
  const value = flags?.[key];
  return typeof value === 'string' && value.trim() ? value.trim() : null;
}
