import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, of, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { UnwrappedError } from '../../shared/models/api-envelopes.models';
import { CITY_DISPATCH_SETTINGS } from '../city-settings.constants';
import { resolveCitySetting } from '../city-settings.helpers';
import { CitySettingRow } from '../city-settings.models';
import { REASON_MAX } from '../settings/config-settings.constants';
import { ChangeOutcome, SettingPayloadValue } from '../settings/config-settings.models';
import { ConfigSettingsService } from '../settings/config-settings.service';

/**
 * City overrides of the dispatch, radius and area settings, through the existing Config settings API (no new
 * endpoint): one detail call per setting, a CITY-scope PUT to override, and the override DELETE for "use global".
 * HIGH-risk settings may answer 202 PENDING_APPROVAL (maker-checker in Config); the caller shows that outcome.
 */
@Injectable({ providedIn: 'root' })
export class CityDispatchSettingsService {
  private readonly settings = inject(ConfigSettingsService);

  /** Every row of the tab for `cityCode`. A setting the catalogue does not have yet (404) comes back with no
   *  definition; any other failure fails the load. */
  load(cityCode: string): Observable<CitySettingRow[]> {
    return forkJoin(
      CITY_DISPATCH_SETTINGS.map((def) =>
        this.settings.detail(def.key).pipe(
          map((detail) => resolveCitySetting(def, detail, cityCode)),
          catchError((err: unknown) =>
            (err as Partial<UnwrappedError> | null)?.status === 404 ? of(resolveCitySetting(def, null, cityCode)) : throwError(() => err),
          ),
        ),
      ),
    );
  }

  /** Sets the city's own value. */
  save(key: string, cityCode: string, value: SettingPayloadValue, reason: string): Observable<ChangeOutcome> {
    return this.settings.set(key, { scope: 'CITY', cityCode: cityCode.trim().toUpperCase(), value, reason: reason.trim().slice(0, REASON_MAX) });
  }

  /** Removes the city's override, so the global value (or the default) applies again. */
  useGlobal(key: string, cityCode: string, reason: string): Observable<ChangeOutcome> {
    return this.settings.removeOverride(key, cityCode, reason);
  }
}
