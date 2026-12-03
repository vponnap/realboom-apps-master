import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_APP_VERSIONS_URL } from '../../shared/constants/service-urls.constants';
import { PageView } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { AppVersionFilter, AppVersionFormValue, AppVersionRequest, AppVersionView } from './app-versions.models';

function blankToUndefined(value: string | null | undefined): string | undefined {
  const text = (value ?? '').trim();
  return text === '' ? undefined : text;
}

function segments(version: string): number[] {
  return version
    .split(/[-+]/, 1)[0]
    .split('.')
    .map((p) => {
      const n = parseInt(p, 10);
      return Number.isNaN(n) ? 0 : n;
    });
}

/** Numeric segment-by-segment comparison (missing segments are 0, suffixes ignored); same rule as the server. */
export function compareVersions(a: string, b: string): number {
  const x = segments(a.trim());
  const y = segments(b.trim());
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    const p = x[i] ?? 0;
    const q = y[i] ?? 0;
    if (p !== q) return p < q ? -1 : 1;
  }
  return 0;
}

export function toAppVersionRequest(form: AppVersionFormValue): AppVersionRequest {
  return {
    app: form.app.trim().toUpperCase(),
    platform: form.platform.trim().toUpperCase(),
    minVersion: form.minVersion.trim(),
    latestVersion: form.latestVersion.trim(),
    forceUpdate: form.forceUpdate,
    message: blankToUndefined(form.message),
    cityCode: blankToUndefined(form.cityCode)?.toUpperCase(),
    active: form.active,
  };
}

export function appVersionRequestFromView(view: AppVersionView, overrides: Partial<AppVersionRequest> = {}): AppVersionRequest {
  return {
    app: view.app,
    platform: view.platform,
    minVersion: view.minVersion,
    latestVersion: view.latestVersion,
    forceUpdate: view.forceUpdate,
    message: view.message ?? undefined,
    cityCode: view.cityCode ?? undefined,
    active: view.active,
    ...overrides,
  };
}

/** Rider_ConfigService app versions (`/config/app-versions`, privilege manage_content). */
@Injectable({ providedIn: 'root' })
export class ConfigAppVersionsService {
  private readonly api = inject(EnvelopeHttpService);

  list(page: number, pageSize: number, filter: AppVersionFilter): Observable<PageView<AppVersionView>> {
    return this.api.getPage<AppVersionView>('config', CONFIG_APP_VERSIONS_URL, page, pageSize, {
      app: filter.app,
      platform: filter.platform,
      cityCode: filter.cityCode.toUpperCase(),
      active: filter.active === null ? undefined : filter.active,
    });
  }

  create(form: AppVersionFormValue): Observable<AppVersionView> {
    return this.api.post<AppVersionView, AppVersionRequest>('config', CONFIG_APP_VERSIONS_URL, toAppVersionRequest(form));
  }

  update(id: number, form: AppVersionFormValue): Observable<AppVersionView> {
    return this.api.put<AppVersionView, AppVersionRequest>('config', `${CONFIG_APP_VERSIONS_URL}/${id}`, toAppVersionRequest(form));
  }

  setActive(view: AppVersionView, active: boolean): Observable<AppVersionView> {
    return this.api.put<AppVersionView, AppVersionRequest>(
      'config',
      `${CONFIG_APP_VERSIONS_URL}/${view.id}`,
      appVersionRequestFromView(view, { active }),
    );
  }

  remove(id: number): Observable<void> {
    return this.api.delete<void>('config', `${CONFIG_APP_VERSIONS_URL}/${id}`);
  }
}
