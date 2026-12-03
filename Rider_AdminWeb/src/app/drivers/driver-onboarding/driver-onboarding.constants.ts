import { DriverOnboardingMode } from './onboarding-schema.models';

/** Route data key naming the onboarding mode; absent means staff. */
export const DRIVER_ONBOARDING_MODE_DATA = 'onboardingMode';
export const DRIVER_ONBOARDING_MODE_STAFF: DriverOnboardingMode = 'staff';
export const DRIVER_ONBOARDING_MODE_OWNER: DriverOnboardingMode = 'owner';

/** Query parameters of the owner route: the franchise to onboard into (required) and its code (display only). */
export const DRIVER_ONBOARDING_FRANCHISE_ID_PARAM = 'franchiseId';
export const DRIVER_ONBOARDING_FRANCHISE_CODE_PARAM = 'franchiseCode';

/** Optional query parameters of `GET {type}/active-schema` that fit the form to an organization and a city (by name). */
export const ACTIVE_SCHEMA_ORGANIZATION_PARAM = 'organizationCode';
export const ACTIVE_SCHEMA_CITY_PARAM = 'city';

/** Rider_OnboardingService admin calls, under onboardingApiUrl. */
export const DRIVER_FRANCHISE_OPTIONS_PATH = '/admin/driver-franchise-options';
export const ADMIN_DRIVER_SUBMISSIONS_PATH = '/admin/driver-submissions';
export const FRANCHISE_DRIVER_SUBMISSIONS_PATH = '/admin/franchise-driver-submissions';

/** Privileges (privilege.json) behind the franchise picker and the staff and owner create calls. */
export const DRIVER_ONBOARDING_PRIVILEGES = {
  franchiseList: 'DRIVER_ONBOARDING_FRANCHISE_LIST',
  submissionCreate: 'DRIVER_ONBOARDING_SUBMISSION_CREATE',
  franchiseCreate: 'FRANCHISE_DRIVER_ONBOARDING_CREATE',
} as const;

/** Screen permission key of the franchise owner's onboarding route (mapped in rou-shared-lib's privilege map). */
export const FRANCHISE_DRIVER_ONBOARD_PERMISSION = 'onboard_franchise_drivers';

/** Rider_Web's franchise owner screens (AdminWeb runs inside Rider_Web, so one router serves both). */
export const FRANCHISE_OWNER_DRIVERS_URL_PREFIX = '/access-management/franchises';
export const FRANCHISE_OWNER_DRIVERS_URL_SUFFIX = 'drivers';
export const FRANCHISE_OWNER_HOME_URL = '/access-management/my-franchises';
