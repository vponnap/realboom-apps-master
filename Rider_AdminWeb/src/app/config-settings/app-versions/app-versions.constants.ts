import { BANNER_ACTIVE_FILTERS, CONTENT_CITY_CODE_PATTERN, CONTENT_PAGE_SIZE_OPTIONS } from '../banners/banners.constants';
import { AppVersionFilter } from './app-versions.models';

/** ContentSupport.VERSION in Rider_ConfigService: dotted numeric, optional suffix. */
export const APP_VERSION_PATTERN = /^[0-9]+(\.[0-9]+){0,3}([-+][0-9A-Za-z.-]+)?$/;
export const APP_VERSION_MESSAGE_MAX = 500;
export const APP_VERSION_PAGE_SIZE = 20;
export const APP_VERSION_CITY_PATTERN = CONTENT_CITY_CODE_PATTERN;
export const APP_VERSION_ACTIVE_FILTERS = BANNER_ACTIVE_FILTERS;

/** The server accepts any upper-case app code; these are the two apps that exist. */
export const APP_CODES: readonly string[] = ['CUSTOMER', 'DRIVER'];
export const APP_LABEL_KEYS: Readonly<Record<string, string>> = {
  CUSTOMER: 'adminConfigAppVersions.apps.CUSTOMER',
  DRIVER: 'adminConfigAppVersions.apps.DRIVER',
};

/** The server accepts exactly ANDROID or IOS. */
export const PLATFORM_CODES: readonly string[] = ['ANDROID', 'IOS'];
export const PLATFORM_LABEL_KEYS: Readonly<Record<string, string>> = {
  ANDROID: 'adminConfigAppVersions.platforms.ANDROID',
  IOS: 'adminConfigAppVersions.platforms.IOS',
};

export const EMPTY_APP_VERSION_FILTER: AppVersionFilter = { app: '', platform: '', cityCode: '', active: null };

/** Page sizes offered by the list footer. */
export const APP_VERSION_PAGE_SIZE_OPTIONS = CONTENT_PAGE_SIZE_OPTIONS;

/** Columns of the app-version list (`rou-common-table`); `app` also carries the platform and city. */
export const APP_VERSION_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'app', labelKey: 'adminConfigAppVersions.app' },
  { key: 'minVersion', labelKey: 'adminConfigAppVersions.minVersion' },
  { key: 'latestVersion', labelKey: 'adminConfigAppVersions.latestVersion' },
  { key: 'forceUpdate', labelKey: 'adminConfigAppVersions.forceUpdate' },
  { key: 'active', labelKey: 'adminShared.fields.status' },
];
