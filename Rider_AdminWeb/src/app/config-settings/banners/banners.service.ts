import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_BANNERS_URL } from '../../shared/constants/service-urls.constants';
import { PageView } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { BannerFilter, BannerFormValue, BannerRequest, BannerView } from './banners.models';

function blankToUndefined(value: string | null | undefined): string | undefined {
  const text = (value ?? '').trim();
  return text === '' ? undefined : text;
}

/** `datetime-local` value (browser zone) to an ISO-8601 instant, or undefined when empty/invalid. */
export function localInputToInstant(value: string | null | undefined): string | undefined {
  const text = blankToUndefined(value);
  if (!text) return undefined;
  const date = new Date(text);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

/** ISO-8601 instant to a `datetime-local` value in the browser's zone; '' when empty/invalid. */
export function instantToLocalInput(value: string | null | undefined): string {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const pad = (n: number): string => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** Form values to the request body. Blank optional text is omitted (the server reads it as "all"/"none"). */
export function toBannerRequest(form: BannerFormValue): BannerRequest {
  return {
    title: form.title.trim(),
    imageUrl: form.imageUrl.trim(),
    linkUrl: blankToUndefined(form.linkUrl),
    audience: blankToUndefined(form.audience)?.toUpperCase(),
    cityCode: blankToUndefined(form.cityCode)?.toUpperCase(),
    language: blankToUndefined(form.language)?.toLowerCase(),
    startsAt: localInputToInstant(form.startsAt),
    endsAt: localInputToInstant(form.endsAt),
    displayOrder: form.displayOrder ?? 0,
    active: form.active,
  };
}

/** A full-replace request rebuilt from a stored banner (PUT replaces every field), with optional overrides. */
export function requestFromView(view: BannerView, overrides: Partial<BannerRequest> = {}): BannerRequest {
  return {
    title: view.title,
    imageUrl: view.imageUrl,
    linkUrl: view.linkUrl ?? undefined,
    audience: view.audience,
    cityCode: view.cityCode ?? undefined,
    language: view.language ?? undefined,
    startsAt: view.startsAt ?? undefined,
    endsAt: view.endsAt ?? undefined,
    displayOrder: view.displayOrder,
    active: view.active,
    ...overrides,
  };
}

/** Rider_ConfigService banners (`/config/banners`, privilege manage_content). */
@Injectable({ providedIn: 'root' })
export class ConfigBannersService {
  private readonly api = inject(EnvelopeHttpService);

  list(page: number, pageSize: number, filter: BannerFilter): Observable<PageView<BannerView>> {
    return this.api.getPage<BannerView>('config', CONFIG_BANNERS_URL, page, pageSize, {
      q: filter.q,
      audience: filter.audience,
      cityCode: filter.cityCode.toUpperCase(),
      language: filter.language,
      active: filter.active === null ? undefined : filter.active,
    });
  }

  create(form: BannerFormValue): Observable<BannerView> {
    return this.api.post<BannerView, BannerRequest>('config', CONFIG_BANNERS_URL, toBannerRequest(form));
  }

  update(id: number, form: BannerFormValue): Observable<BannerView> {
    return this.api.put<BannerView, BannerRequest>('config', `${CONFIG_BANNERS_URL}/${id}`, toBannerRequest(form));
  }

  /** Enable or disable: a PUT with every field of the stored banner and only `active` changed. */
  setActive(view: BannerView, active: boolean): Observable<BannerView> {
    return this.api.put<BannerView, BannerRequest>('config', `${CONFIG_BANNERS_URL}/${view.id}`, requestFromView(view, { active }));
  }

  remove(id: number): Observable<void> {
    return this.api.delete<void>('config', `${CONFIG_BANNERS_URL}/${id}`);
  }
}
