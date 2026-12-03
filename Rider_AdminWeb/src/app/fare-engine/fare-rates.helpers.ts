import { RouAmount, RouAmountLike, rouAmount, rouAmountCode, rouAmountValue } from 'rou-shared-lib';
import { RateCardVehicleRate } from './rate-card.models';

/**
 * Money mapping of the fare screen. The screen edits rates as plain numbers in one currency; on the wire every flat amount is
 * `{ code, value }`. Both Rider_PricingService rate cards and Rider_AdminAPI's organisation card keep the per-km and per-minute
 * rates as plain numbers (money per unit, not amounts). Reading tolerates either shape for each.
 */

/** One vehicle type's rates as the screen edits them (numbers in the card's currency). */
export interface EditableVehicleRate {
  base_fare: number | null;
  per_km_rate: number | null;
  per_minute_rate: number | null;
  minimum_fare: number | null;
}

/** One vehicle type's rates as either API sends them (camelCase; amounts as objects or legacy numbers). */
export interface ApiVehicleRate {
  baseFare?: RouAmountLike;
  perKmRate?: RouAmountLike;
  perMinuteRate?: RouAmountLike;
  minimumFare?: RouAmountLike;
}

/** Rider_AdminAPI's organisation card rates: base and minimum fare as `{ code, value }`, the per-unit rates as numbers. */
export interface AdminFareVehicleRate {
  baseFare: RouAmount;
  perKmRate: number;
  perMinuteRate: number;
  minimumFare: RouAmount;
}

/** A rate read as the number the screen edits (0 when missing or unreadable, as before). */
export function rateNumber(amount: RouAmountLike): number {
  return rouAmountValue(amount) ?? 0;
}

/** The editable rates of one vehicle type from the API. */
export function vehicleRateFromApi(rate: ApiVehicleRate | null | undefined): EditableVehicleRate {
  return {
    base_fare: rateNumber(rate?.baseFare),
    per_km_rate: rateNumber(rate?.perKmRate),
    per_minute_rate: rateNumber(rate?.perMinuteRate),
    minimum_fare: rateNumber(rate?.minimumFare),
  };
}

/** The currency of a card: the first rate that names one (flat amounts first), else {@code fallback}. */
export function currencyOfRates(rates: Record<string, ApiVehicleRate | null | undefined> | null | undefined, fallback: string): string {
  for (const rate of Object.values(rates ?? {})) {
    for (const amount of [rate?.baseFare, rate?.minimumFare, rate?.perKmRate, rate?.perMinuteRate]) {
      const code = rouAmountCode(amount);
      if (code) {
        return code;
      }
    }
  }
  return fallback;
}

/** A Pricing rate card's rates: base and minimum fare as `{ code, value }`, the per-unit rates as numbers. */
export function vehicleRateToPricing(rate: EditableVehicleRate, currency: string): RateCardVehicleRate {
  return {
    baseFare: rouAmount(rate.base_fare ?? 0, currency),
    perKmRate: rate.per_km_rate ?? 0,
    perMinuteRate: rate.per_minute_rate ?? 0,
    minimumFare: rouAmount(rate.minimum_fare ?? 0, currency),
  };
}

/** Rider_AdminAPI's organisation card rates: the same shape as a Pricing rate card. */
export function vehicleRateToAdminApi(rate: EditableVehicleRate, currency: string): AdminFareVehicleRate {
  return {
    baseFare: rouAmount(rate.base_fare ?? 0, currency),
    perKmRate: rate.per_km_rate ?? 0,
    perMinuteRate: rate.per_minute_rate ?? 0,
    minimumFare: rouAmount(rate.minimum_fare ?? 0, currency),
  };
}
