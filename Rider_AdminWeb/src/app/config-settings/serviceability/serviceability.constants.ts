import { ADMIN_SUB_SCREEN_KEYS } from '../../shared/constants/screen-keys';

/** Audit screen key of the Serviceability check (never renamed or translated: audit history is queried by it). */
export const SERVICEABILITY_SCREEN_KEY = ADMIN_SUB_SCREEN_KEYS.configServiceability;

/** Screen permission key (rou-shared-lib ROU_PERMISSION_PRIVILEGES → CONFIG_SERVICEABILITY_READ). */
export const SERVICEABILITY_PERMISSION = 'view_serviceability';

/** Privilege of the fare estimate call (Rider_PricingService `POST /api/v1/pricing/estimate`). */
export const PRICING_ESTIMATE_PRIVILEGE = 'PRICING_ESTIMATE';

/** Defaults of the estimate inputs (a short city trip). */
export const ESTIMATE_DEFAULT_VEHICLE = 'CAB_ECONOMY';
export const ESTIMATE_DEFAULT_DISTANCE_KM = 5;
export const ESTIMATE_DEFAULT_DURATION_MIN = 15;
export const ESTIMATE_MAX_DISTANCE_KM = 500;
export const ESTIMATE_MAX_DURATION_MIN = 1440;

export const SERVICEABILITY_MAP_HEIGHT_PX = 460;

