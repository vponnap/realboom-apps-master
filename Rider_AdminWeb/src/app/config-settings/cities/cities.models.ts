/** Service tier of a city (`config_city.tier`); only drives default suggestions in this screen. */
export type CityTier = 'METRO' | 'TIER_2' | 'TIER_3' | 'TOWN';

/** Whether bookings are taken in a city (`config_city.service_status`), separate from `active` (row exists). */
export type CityServiceStatus = 'LIVE' | 'PAUSED' | 'COMING_SOON';

/** What the user is doing with a click on the city map. */
export type CityMapMode = 'boundary' | 'centre';

/** The tabs of the city editor; the dispatch tab exists only for a saved city. */
export type CityFormTab = 'details' | 'dispatch';

/**
 * City master as returned by Rider_ConfigService `GET /config/cities` (CityRequests.CityView). The service-area fields
 * are null on cities saved before they existed. `boundary` is `[[lat, lng], ...]`; it is read as JSON text too.
 */
export interface CityView {
  code: string;
  name: string;
  timezone: string;
  active: boolean;
  createdBy: string | null;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
  tier?: string | null;
  serviceStatus?: string | null;
  centerLat?: number | null;
  centerLng?: number | null;
  serviceRadiusKm?: number | null;
  boundary?: number[][] | string | null;
  locationId?: string | null;
}

/** Service-area fields of a create or update body. An empty `boundary` removes the drawn area. */
export interface CityServiceAreaFields {
  tier: CityTier | null;
  serviceStatus: CityServiceStatus;
  centerLat: number | null;
  centerLng: number | null;
  serviceRadiusKm: number | null;
  boundary: number[][];
  locationId: string | null;
}

/** Body of `POST /config/cities` (CreateCityRequest); the service-area fields are optional. */
export interface CreateCityRequest extends Partial<CityServiceAreaFields> {
  code: string;
  name: string;
  timezone: string;
}

/** Body of `PATCH /config/cities/{code}`; omitted fields stay unchanged. */
export interface UpdateCityRequest extends Partial<CityServiceAreaFields> {
  name?: string;
  timezone?: string;
  active?: boolean;
}

/** Values of the create/edit form (numbers are null when the input is empty). */
export interface CityFormValue {
  code: string;
  name: string;
  timezone: string;
  tier: string;
  serviceStatus: string;
  centerLat: number | null;
  centerLng: number | null;
  serviceRadiusKm: number | null;
  locationId: string;
}
