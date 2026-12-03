import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { RouAmount } from 'rou-shared-lib';
import { environment } from '../../../environments/environment';

/** A geo zone as Rider_PricingService returns it. Flat amounts are `{ code, value }`; perKmOverride stays a plain number (money per km). */
export interface GeoZoneDto {
  id: string;
  name: string;
  city?: string | null;
  /** [[lat, lng], ...] */
  polygonCoordinates: number[][];
  baseFareOverride: RouAmount | null;
  perKmOverride: number | null;
  active: boolean;
  createdAt?: string;
  updatedAt?: string;
  /** Service-area fields (Pricing geo_zones, design section 7.6); absent from older Pricing builds. */
  zoneType?: string | null;
  pickupFee?: RouAmount | null;
  dropFee?: RouAmount | null;
  /** Vehicle types the zone applies to (empty = all); a comma list is accepted too. */
  vehicleTypes?: string[] | string | null;
  pickupAllowed?: boolean | null;
  priority?: number | null;
  queueEnabled?: boolean | null;
  surgeMultiplier?: number | null;
  surgeExpiresAt?: string | null;
}

/** Create / update body; omitted fields keep the server defaults. */
export interface GeoZoneRequest {
  name: string;
  city?: string;
  polygonCoordinates: number[][];
  baseFareOverride: RouAmount;
  perKmOverride: number | null;
  active: boolean;
  zoneType?: string;
  pickupFee?: RouAmount;
  dropFee?: RouAmount;
  /** Empty = every vehicle type. */
  vehicleTypes?: string[];
  pickupAllowed?: boolean;
  priority?: number;
  queueEnabled?: boolean;
}

/** Rider_PricingService's envelope (dto/ResponseObject). */
interface PricingResponse<T> {
  status: boolean;
  object?: T;
  errorMsg?: string;
}

/**
 * Geo zones are owned by Rider_PricingService (table geo_zones), next to the fare configs they
 * adjust: GET/POST/PUT/DELETE {pricingApiUrl}/geo-zones through the gateway.
 */
@Injectable({ providedIn: 'root' })
export class GeoZoneService {
  private readonly base = `${environment.pricingApiUrl}/geo-zones`;

  constructor(private http: HttpClient) {}

  list(): Observable<GeoZoneDto[]> {
    return this.http.get<PricingResponse<GeoZoneDto[]>>(this.base).pipe(this.unwrap(), map((zones) => zones ?? []));
  }

  create(body: GeoZoneRequest): Observable<GeoZoneDto> {
    return this.http.post<PricingResponse<GeoZoneDto>>(this.base, body).pipe(this.unwrap());
  }

  update(id: string, body: GeoZoneRequest): Observable<GeoZoneDto> {
    return this.http.put<PricingResponse<GeoZoneDto>>(`${this.base}/${encodeURIComponent(id)}`, body).pipe(this.unwrap());
  }

  delete(id: string): Observable<void> {
    return this.http.delete<PricingResponse<unknown>>(`${this.base}/${encodeURIComponent(id)}`).pipe(this.unwrap(), map(() => undefined));
  }

  /**
   * Opens the envelope and reshapes failures to { error: { message, detail } }, which is what the
   * screens' error handlers read.
   */
  private unwrap<T>() {
    return (source: Observable<PricingResponse<T>>): Observable<T> =>
      source.pipe(
        map((res) => {
          if (res && res.status === false) {
            throw { error: { message: res.errorMsg, detail: res.errorMsg } };
          }
          return res?.object as T;
        }),
        catchError((err) => {
          const message = err?.error?.errorMsg || err?.error?.message || err?.message;
          return throwError(() => (err?.error?.detail ? err : { ...err, error: { message, detail: message } }));
        }),
      );
  }
}
