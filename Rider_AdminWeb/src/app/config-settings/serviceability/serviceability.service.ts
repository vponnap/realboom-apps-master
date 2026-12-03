import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_SERVICEABILITY_URL, PRICING_ENVELOPE, PRICING_ESTIMATE_URL } from '../../shared/constants/service-urls.constants';
import { roundCoordinate } from '../../shared/map/geo-area.helpers';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { PricingEstimateRequest, PricingEstimateView, ServiceabilityView } from './serviceability.models';

/** The two calls of the Serviceability check: what Config resolves at a point, and what Pricing would charge there. */
@Injectable({ providedIn: 'root' })
export class ServiceabilityService {
  private readonly api = inject(EnvelopeHttpService);

  /** City, booking status and effective settings at the point (coordinates rounded to 6 decimals). */
  check(lat: number, lng: number): Observable<ServiceabilityView> {
    return this.api.get<ServiceabilityView>('config', CONFIG_SERVICEABILITY_URL, { lat: roundCoordinate(lat), lng: roundCoordinate(lng) });
  }

  /** Fare estimate for a trip starting at the pickup point (the body is sent plain, not wrapped). */
  estimate(request: PricingEstimateRequest): Observable<PricingEstimateView> {
    return this.api.post<PricingEstimateView, PricingEstimateRequest>(PRICING_ENVELOPE, PRICING_ESTIMATE_URL, request);
  }
}
