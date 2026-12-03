import { RouStatTone } from 'rou-shared-lib';
import { StatusTone } from '../../shared/ui/ui.constants';
import { Risk } from './config-settings.models';

export const RISK_FILTERS: readonly Risk[] = ['LOW', 'HIGH'];

export const RISK_TONES: Readonly<Record<string, StatusTone>> = { LOW: 'neutral', HIGH: 'danger' };

export const RISK_LABEL_KEYS: Readonly<Record<string, string>> = {
  LOW: 'adminConfigSettings.risk.LOW',
  HIGH: 'adminConfigSettings.risk.HIGH',
};

export const VALUE_TYPE_LABEL_KEYS: Readonly<Record<string, string>> = {
  STRING: 'adminConfigSettings.valueType.STRING',
  INT: 'adminConfigSettings.valueType.INT',
  DECIMAL: 'adminConfigSettings.valueType.DECIMAL',
  BOOLEAN: 'adminConfigSettings.valueType.BOOLEAN',
  DURATION_SECONDS: 'adminConfigSettings.valueType.DURATION_SECONDS',
  ENUM: 'adminConfigSettings.valueType.ENUM',
  JSON: 'adminConfigSettings.valueType.JSON',
};

export const HISTORY_ACTION_LABEL_KEYS: Readonly<Record<string, string>> = {
  SET: 'adminConfigSettings.history.actions.SET',
  REMOVE: 'adminConfigSettings.history.actions.REMOVE',
  ROLLBACK: 'adminConfigSettings.history.actions.ROLLBACK',
  SCHEDULED_ACTIVATED: 'adminConfigSettings.history.actions.SCHEDULED_ACTIVATED',
};

export const HISTORY_ACTION_TONES: Readonly<Record<string, StatusTone>> = {
  SET: 'info',
  REMOVE: 'warning',
  ROLLBACK: 'warning',
  SCHEDULED_ACTIVATED: 'success',
};

export const SETTINGS_PAGE_SIZE = 100;
export const HISTORY_PAGE_SIZE = 20;
export const HISTORY_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
export const REASON_MAX = 500;
export const VALUE_MAX = 20000;
export const CITY_CODE_PATTERN = /^[A-Z0-9_-]{2,20}$/;
export const JSON_PREVIEW_MAX = 60;
export const SEARCH_DEBOUNCE_MS = 300;
/** Safety cap when looping list pages. */
export const MAX_LIST_PAGES = 20;
export const BOOLEAN_OPTIONS: readonly string[] = ['true', 'false'];
export const MONEY_UNITS: readonly string[] = ['INR'];
export const HISTORY_ROUTE_SEGMENT = 'history';

/** Columns of each category table on the settings list (`rou-common-table`). */
export const SETTINGS_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'definition.key', labelKey: 'adminConfigSettings.cols.key' },
  { key: 'keyCode', labelKey: 'adminConfigSettings.cols.keyCode' },
  { key: 'definition.description', labelKey: 'adminConfigSettings.cols.description' },
  { key: 'effectiveGlobal', labelKey: 'adminConfigSettings.cols.value' },
  { key: 'source', labelKey: 'adminConfigSettings.cols.source' },
  { key: 'definition.risk', labelKey: 'adminConfigSettings.cols.risk' },
];

/** Headline tiles above the settings list (`rou-stat-cards`). */
export type SettingsStatField = 'total' | 'high' | 'pending' | 'cityOverridable';
export const SETTINGS_STAT_TILES: readonly { field: SettingsStatField; labelKey: string; icon: string; tone: RouStatTone }[] = [
  { field: 'total', labelKey: 'adminConfigSettings.stats.total', icon: 'bi-sliders', tone: 'blue' },
  { field: 'high', labelKey: 'adminConfigSettings.stats.high', icon: 'bi-shield-exclamation', tone: 'orange' },
  { field: 'pending', labelKey: 'adminConfigSettings.stats.pending', icon: 'bi-hourglass-split', tone: 'purple' },
  { field: 'cityOverridable', labelKey: 'adminConfigSettings.stats.cityOverridable', icon: 'bi-geo-alt-fill', tone: 'green' },
];

/** Columns of the city-override table on the setting detail page. */
export const SETTING_OVERRIDE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'cityCode', labelKey: 'adminConfigSettings.cols.city' },
  { key: 'value', labelKey: 'adminConfigSettings.cols.value' },
  { key: 'version', labelKey: 'adminConfigSettings.cols.version' },
  { key: 'setBy', labelKey: 'adminConfigSettings.cols.setBy' },
  { key: 'reason', labelKey: 'adminConfigSettings.cols.reason' },
  { key: 'effectiveFrom', labelKey: 'adminConfigSettings.cols.effectiveFrom' },
];

/** Columns of the recent-changes / history table on the setting detail page. */
export const SETTING_HISTORY_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'version', labelKey: 'adminConfigSettings.cols.version' },
  { key: 'action', labelKey: 'adminConfigSettings.cols.action' },
  { key: 'scopeType', labelKey: 'adminConfigSettings.history.scope' },
  { key: 'change', labelKey: 'adminConfigSettings.cols.change' },
  { key: 'reason', labelKey: 'adminConfigSettings.cols.reason' },
  { key: 'maker', labelKey: 'adminConfigSettings.cols.maker' },
  { key: 'checker', labelKey: 'adminConfigSettings.cols.checker' },
  { key: 'createdAt', labelKey: 'adminConfigSettings.cols.date' },
];
