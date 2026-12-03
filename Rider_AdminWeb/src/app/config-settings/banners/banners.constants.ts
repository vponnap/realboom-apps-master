import { DEFAULT_PAGE_SIZE_OPTIONS } from '../../shared/ui/ui.constants';
import { BannerFilter } from './banners.models';

/** Limits mirror BannerDtos.BannerRequest in Rider_ConfigService. */
export const BANNER_TITLE_MAX = 200;
export const BANNER_URL_MAX = 500;
export const BANNER_ORDER_MIN = 0;

/** ContentSupport.url: an http(s) URL or an app-relative path starting with a slash. */
export const BANNER_URL_PATTERN = /^(https?:\/\/\S+|\/\S*)$/i;
/** SettingConstants.CITY_CODE. */
export const CONTENT_CITY_CODE_PATTERN = /^[A-Z0-9_-]{2,20}$/;

/**
 * The server accepts any upper-case audience code; the screen offers these three. A code outside the list that
 * already exists on a row is added to the choices when that row is edited.
 */
export const BANNER_AUDIENCES: readonly string[] = ['ALL', 'CUSTOMER', 'DRIVER'];
export const BANNER_AUDIENCE_LABEL_KEYS: Readonly<Record<string, string>> = {
  ALL: 'adminConfigContent.audience.ALL',
  CUSTOMER: 'adminConfigContent.audience.CUSTOMER',
  DRIVER: 'adminConfigContent.audience.DRIVER',
};

/** Language tags the apps ship (empty on a banner means every language). */
export const BANNER_LANGUAGES: readonly string[] = ['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar'];
export const BANNER_LANGUAGE_LABEL_KEYS: Readonly<Record<string, string>> = {
  en: 'adminConfigContent.language.en',
  hi: 'adminConfigContent.language.hi',
  ta: 'adminConfigContent.language.ta',
  te: 'adminConfigContent.language.te',
  kn: 'adminConfigContent.language.kn',
  ml: 'adminConfigContent.language.ml',
  ar: 'adminConfigContent.language.ar',
};

/** Values of the active filter select. */
export const BANNER_ACTIVE_FILTERS: readonly { value: 'all' | 'true' | 'false'; labelKey: string }[] = [
  { value: 'all', labelKey: 'adminConfigContent.filters.statusAll' },
  { value: 'true', labelKey: 'adminConfigContent.active' },
  { value: 'false', labelKey: 'adminConfigContent.inactive' },
];

export const BANNER_PAGE_SIZE = 20;

export const EMPTY_BANNER_FILTER: BannerFilter = { q: '', audience: '', cityCode: '', language: '', active: null };

/** Page sizes offered by the list footer (shared by banners, FAQs and app versions). */
export const CONTENT_PAGE_SIZE_OPTIONS: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];

/** Columns of the banner list (`rou-common-table`); `title` also carries the link, `audience` the city and language. */
export const BANNER_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'title', labelKey: 'adminConfigBanners.bannerTitle' },
  { key: 'audience', labelKey: 'adminConfigContent.fields.audience' },
  { key: 'window', labelKey: 'adminConfigContent.window' },
  { key: 'displayOrder', labelKey: 'adminConfigContent.order' },
  { key: 'active', labelKey: 'adminShared.fields.status' },
];
