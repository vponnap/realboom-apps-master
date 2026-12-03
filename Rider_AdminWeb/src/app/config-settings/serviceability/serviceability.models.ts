import { RouAmount } from 'rou-shared-lib';

/** One effective setting at the point: its value (as the service stores it) and where it comes from. */
export interface ServiceabilitySetting {
  value: unknown;
  source: string;
}

/** `GET /api/v1/config/serviceability?lat=&lng=` (Rider_ConfigService, privilege CONFIG_SERVICEABILITY_READ). */
export interface ServiceabilityView {
  serviceable: boolean;
  cityCode: string | null;
  cityName: string | null;
  tier: string | null;
  serviceStatus: string | null;
  timezone: string | null;
  /** Effective values by setting key (CITY / GLOBAL / DEFAULT). */
  settings: Record<string, ServiceabilitySetting> | null;
}

/** A settings row shaped for the table. */
export interface ServiceabilitySettingRow {
  key: string;
  label: string;
  value: string;
  source: string;
  sourceLabel: string;
}

/** Body of `POST /api/v1/pricing/estimate` (Rider_PricingService FareEstimateRequest). */
export interface PricingEstimateRequest {
  pickupLat: number;
  pickupLng: number;
  dropLat?: number;
  dropLng?: number;
  distanceKm: number;
  durationMinutes: number;
  vehicleType: string;
  cityCode?: string;
}

/**
 * Rider_PricingService FareEstimateResponse, with the city/zone/fee fields of the service-area design (section 7.6).
 * Every amount is `{ code, value }` in the rate card's currency; a field the deployed Pricing does not send yet is absent.
 */
export interface PricingEstimateView {
  vehicleType: string;
  distanceKm: number;
  durationMinutes: number;
  baseFare: RouAmount | null;
  distanceCharge: RouAmount | null;
  timeCharge: RouAmount | null;
  nightChargeAmount: RouAmount | null;
  subtotal: RouAmount | null;
  surgeMultiplier: number | null;
  surgeAmount: RouAmount | null;
  minimumFare: RouAmount | null;
  total: RouAmount | null;
  cityCode?: string | null;
  serviceable?: boolean | null;
  pickupAllowed?: boolean | null;
  dropInsideArea?: boolean | null;
  pickupZoneId?: string | null;
  pickupZoneName?: string | null;
  pickupZoneType?: string | null;
  dropZoneId?: string | null;
  dropZoneName?: string | null;
  dropZoneType?: string | null;
  zonePickupFee?: RouAmount | null;
  zoneDropFee?: RouAmount | null;
  outsideAreaKm?: number | null;
  outsideAreaFee?: RouAmount | null;
  longPickupFeeMax?: RouAmount | null;
  fareConfigCityCode?: string | null;
}

/** Which point a map click sets. */
export type ServiceabilityPickMode = 'pickup' | 'drop';
