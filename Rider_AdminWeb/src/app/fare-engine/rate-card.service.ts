import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { PRICING_ENVELOPE, PRICING_FARE_CONFIGS_URL } from '../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { RateCardCreateRequest, RateCardView } from './rate-card.models';

/** Same city code on both sides; null, undefined and '' all mean the organisation default card. */
export function sameRateCardCity(a: string | null | undefined, b: string | null | undefined): boolean {
  return (a ?? '').trim().toUpperCase() === (b ?? '').trim().toUpperCase();
}

/** The active card of `cityCode` among `cards` (the newest when several claim it), or null. */
export function activeRateCard(cards: readonly RateCardView[], cityCode: string): RateCardView | null {
  const active = cards.filter((c) => c.active && sameRateCardCity(c.cityCode, cityCode));
  return active.sort((a, b) => (b.effectiveFrom ?? '').localeCompare(a.effectiveFrom ?? ''))[0] ?? null;
}

/**
 * City rate cards in Rider_PricingService (`/api/v1/pricing/fare-configs`, privileges PRICING_FARE_CONFIG_LIST /
 * _CREATE / _ACTIVATE). One active card per (organisation, city); the organisation default card keeps going through
 * AdminAPI `/admin/fare/config` as before.
 */
@Injectable({ providedIn: 'root' })
export class RateCardService {
  private readonly api = inject(EnvelopeHttpService);

  /** Cards of one city (newest first). The filter is applied here too, in case Pricing ignores the parameter. */
  list(cityCode: string): Observable<RateCardView[]> {
    return this.api.get<RateCardView[] | null>(PRICING_ENVELOPE, PRICING_FARE_CONFIGS_URL, { cityCode: cityCode || undefined }).pipe(
      map((cards) => (Array.isArray(cards) ? cards : []).filter((c) => sameRateCardCity(c.cityCode, cityCode))),
      map((cards) => [...cards].sort((a, b) => (b.effectiveFrom ?? '').localeCompare(a.effectiveFrom ?? ''))),
    );
  }

  create(request: RateCardCreateRequest): Observable<RateCardView> {
    return this.api.post<RateCardView, RateCardCreateRequest>(PRICING_ENVELOPE, PRICING_FARE_CONFIGS_URL, request);
  }

  activate(id: string): Observable<RateCardView> {
    return this.api.put<RateCardView>(PRICING_ENVELOPE, `${PRICING_FARE_CONFIGS_URL}/${encodeURIComponent(id)}/activate`);
  }
}
