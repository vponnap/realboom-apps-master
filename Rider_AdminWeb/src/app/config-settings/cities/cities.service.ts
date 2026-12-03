import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_CITIES_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { FALLBACK_TIMEZONES } from './cities.constants';
import { CityView, CreateCityRequest, UpdateCityRequest } from './cities.models';

/** True when the browser knows `zone` as an IANA time zone (the backend rejects unknown zones too). */
export function isValidTimezone(zone: string): boolean {
  if (!zone || !zone.trim()) return false;
  try {
    new Intl.DateTimeFormat('en', { timeZone: zone.trim() });
    return true;
  } catch {
    return false;
  }
}

/** IANA zone names for the time-zone suggestions. */
export function timezoneOptions(): string[] {
  const intl = Intl as unknown as { supportedValuesOf?: (key: string) => string[] };
  try {
    const zones = intl.supportedValuesOf?.('timeZone');
    if (zones?.length) return zones;
  } catch {
    // fall through to the static list
  }
  return [...FALLBACK_TIMEZONES];
}

/** Rider_ConfigService city master (`/config/cities`, needs the system_config privilege). */
@Injectable({ providedIn: 'root' })
export class ConfigCitiesService {
  private readonly api = inject(EnvelopeHttpService);

  /** The service answers a plain array (not paged). */
  list(activeOnly = false): Observable<CityView[]> {
    return this.api.get<CityView[]>('config', CONFIG_CITIES_URL, { activeOnly: activeOnly ? true : undefined });
  }

  /** Code upper-cased, text trimmed; the optional service-area fields are sent only when given. */
  create(request: CreateCityRequest): Observable<CityView> {
    const { code, name, timezone, ...area } = request;
    const body: CreateCityRequest = {
      code: code.trim().toUpperCase(),
      name: name.trim(),
      timezone: timezone.trim(),
      ...Object.fromEntries(Object.entries(area).filter(([, v]) => v !== undefined)),
    };
    return this.api.post<CityView, CreateCityRequest>('config', CONFIG_CITIES_URL, body);
  }

  update(code: string, patch: UpdateCityRequest): Observable<CityView> {
    return this.api.patch<CityView, UpdateCityRequest>('config', `${CONFIG_CITIES_URL}/${encodeURIComponent(code)}`, patch);
  }

  deactivate(code: string): Observable<CityView> {
    return this.api.patch<CityView>('config', `${CONFIG_CITIES_URL}/${encodeURIComponent(code)}/deactivate`);
  }

  activate(code: string): Observable<CityView> {
    return this.update(code, { active: true });
  }

  /** Client-side text filter on code and name (the endpoint has no search parameter). */
  static filter(cities: readonly CityView[], query: string): CityView[] {
    const q = query.trim().toLowerCase();
    if (!q) return [...cities];
    return cities.filter((c) => c.code.toLowerCase().includes(q) || c.name.toLowerCase().includes(q));
  }
}
