import { environment } from '../../../environments/environment';

/**
 * Base URLs of the services added for the train / change-request / settings screens, as the gateway exposes
 * them (each is /api/v1/<service>, which the service itself serves unchanged -- the gateway does not
 * rewrite). Screen services append their resource path, e.g. `${TRAIN_ADMIN_URL}/bookings`.
 */

/** Rider_TrainService controllers live under `/api/v1/train/...`. */
export const TRAIN_URL = environment.trainApiUrl;
/** Admin-only train endpoints (gateway privileges TRAIN_ADMIN_*). */
export const TRAIN_ADMIN_URL = `${TRAIN_URL}/admin`;

/** Rider_WorkflowService controllers live under `/api/v1/workflow/...`. */
export const WORKFLOW_URL = environment.workflowApiUrl;
/** Maker-checker change requests (privileges WORKFLOW_CHANGE_REQUEST_*). */
export const CHANGE_REQUESTS_URL = `${WORKFLOW_URL}/change-requests`;

/** Rider_ConfigService controllers live under `/api/v1/config/...`. */
export const CONFIG_URL = environment.configApiUrl;
export const CONFIG_SETTINGS_URL = `${CONFIG_URL}/settings`;
export const CONFIG_CITIES_URL = `${CONFIG_URL}/cities`;
export const CONFIG_VEHICLE_TYPES_URL = `${CONFIG_URL}/vehicle-types`;
export const CONFIG_BANNERS_URL = `${CONFIG_URL}/banners`;
export const CONFIG_FAQS_URL = `${CONFIG_URL}/faqs`;
export const CONFIG_APP_VERSIONS_URL = `${CONFIG_URL}/app-versions`;
/** Which city, area and settings apply at a point (privilege CONFIG_SERVICEABILITY_READ). */
export const CONFIG_SERVICEABILITY_URL = `${CONFIG_URL}/serviceability`;

/** Rider_PricingService through the gateway (/api/v1/pricing/**). It answers {status, object, errorMsg}, the same envelope as Workflow. */
export const PRICING_URL = environment.pricingApiUrl;
export const PRICING_ENVELOPE = 'workflow' as const;
/** Fare estimate (privilege PRICING_ESTIMATE). */
export const PRICING_ESTIMATE_URL = `${PRICING_URL}/estimate`;
/** Rate cards (privileges PRICING_FARE_CONFIG_LIST / _CREATE / _ACTIVATE). */
export const PRICING_FARE_CONFIGS_URL = `${PRICING_URL}/fare-configs`;

/** Rider_RideService serves `/api/v1/ride/...`. */
export const RIDE_URL = environment.rideApiUrl;
/** SOS alert handling (privileges RIDE_SOS_SEARCH, RIDE_SOS_READ, RIDE_SOS_STATUS_UPDATE). */
export const SOS_URL = `${RIDE_URL}/sos`;

/** Rider_LocationService controllers live under `/api/v1/location/...`; the gateway URL is /api/v1/location/... */
export const LOCATION_URL = environment.locationApiUrl;
/** Live fleet map (privilege LOCATION_DRIVERS_LIVE_READ). */
export const LOCATION_LIVE_DRIVERS_URL = `${LOCATION_URL}/drivers/live`;
/** Place search (privilege LOCATION_GEOCODE_READ): the zone map turns a zone name into a position with it. */
export const LOCATION_GEOCODE_URL = `${LOCATION_URL}/geocode`;

/** Rider_CustomerService serves `/api/v1/customer/...`. */
export const CUSTOMER_URL = environment.customerApiUrl;
/** Staff customer administration (privileges CUSTOMER_ADMIN_LIST, _READ, _BLOCK, _UNBLOCK). */
export const CUSTOMERS_ADMIN_URL = `${CUSTOMER_URL}/admin/customers`;

/** Header Rider_WorkflowService puts the list total in. */
export const TOTAL_COUNT_HEADER = 'X-Total-Count';
