import { RouAmount } from 'rou-shared-lib';

/**
 * Rates of one vehicle type on a Pricing rate card (FareConfigRequest.VehicleRateDto): the flat fares are `{ code, value }`, the
 * per-km and per-minute rates stay plain numbers (money per unit, in the same currency).
 */
export interface RateCardVehicleRate {
  baseFare: RouAmount;
  perKmRate: number;
  perMinuteRate: number;
  minimumFare: RouAmount;
}

/** Surge part of a rate card (FareConfigRequest.SurgeSettingsDto). */
export interface RateCardSurgeSettings {
  maxSurgeMultiplier: number;
  triggerDriverCountBelow: number;
  triggerRideRequestsAbove: number;
}

/** A Pricing rate card (`/api/v1/pricing/fare-configs`, FareConfigResponse). `cityCode` null = organisation default. */
export interface RateCardView {
  id: string;
  active: boolean;
  effectiveFrom: string | null;
  createdBy: string | null;
  cityCode: string | null;
  vehicleRates: Record<string, Partial<RateCardVehicleRate>> | null;
  surgeSettings: Partial<RateCardSurgeSettings> | null;
}

/** Body of `POST /api/v1/pricing/fare-configs`. */
export interface RateCardCreateRequest {
  cityCode: string;
  vehicleRates: Record<string, RateCardVehicleRate>;
  surgeSettings: RateCardSurgeSettings;
  active: boolean;
}
