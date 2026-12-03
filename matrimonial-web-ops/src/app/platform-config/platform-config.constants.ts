import { RouCommonTableColumn } from 'rou-shared-lib';

import { ACTIVE_LABEL_KEY, INACTIVE_LABEL_KEY } from '../shared/constants/status-label.constants';
import { ConfigCategory, PlatformConfigOption } from '../shared/models/models';

/** Config categories shown as tabs; the category code goes to the API, the label is a translation key. */
export const CONFIG_CATEGORIES: { value: ConfigCategory; labelKey: string; icon: string }[] = [
  { value: 'COMMUNITY', labelKey: 'matrimonyOps.platformConfig.categories.COMMUNITY', icon: 'bi-people' },
  { value: 'RELIGION', labelKey: 'matrimonyOps.platformConfig.categories.RELIGION', icon: 'bi-building' },
  { value: 'EDUCATION', labelKey: 'matrimonyOps.platformConfig.categories.EDUCATION', icon: 'bi-mortarboard' },
  { value: 'PROFESSION', labelKey: 'matrimonyOps.platformConfig.categories.PROFESSION', icon: 'bi-briefcase' },
  { value: 'MOTHER_TONGUE', labelKey: 'matrimonyOps.platformConfig.categories.MOTHER_TONGUE', icon: 'bi-translate' },
  { value: 'GOTHRAM', labelKey: 'matrimonyOps.platformConfig.categories.GOTHRAM', icon: 'bi-diagram-3' },
  { value: 'NAKSHATRA', labelKey: 'matrimonyOps.platformConfig.categories.NAKSHATRA', icon: 'bi-stars' },
  { value: 'COUNTRY', labelKey: 'matrimonyOps.platformConfig.categories.COUNTRY', icon: 'bi-globe' },
  { value: 'STATE', labelKey: 'matrimonyOps.platformConfig.categories.STATE', icon: 'bi-map' },
  { value: 'CITY', labelKey: 'matrimonyOps.platformConfig.categories.CITY', icon: 'bi-geo-alt' },
];

/** The lists whose options sit under an option of another list: a state under its country, a city under its state. */
export const CONFIG_PARENT_CATEGORY: Readonly<Partial<Record<ConfigCategory, ConfigCategory>>> = {
  STATE: 'COUNTRY',
  CITY: 'STATE',
};

/** Page size when reading the parent list that backs the "belongs to" suggestions. */
export const CONFIG_PARENT_PAGE_SIZE = 1000;

export const CONFIG_DEFAULT_CATEGORY: ConfigCategory = 'COMMUNITY';
export const CONFIG_DEFAULT_DISPLAY_ORDER = 0;

/** Translation keys used by the screen's TypeScript (templates reference their keys directly). */
export const CONFIG_I18N = {
  columnValue: 'matrimonyOps.platformConfig.columns.value',
  columnDisplayOrder: 'matrimonyOps.platformConfig.columns.displayOrder',
  columnStatus: 'matrimonyOps.platformConfig.columns.status',
  columnParent: 'matrimonyOps.platformConfig.columns.parent',
  parentPlaceholderPrefix: 'matrimonyOps.platformConfig.parentPlaceholder.',
  parentRequired: 'matrimonyOps.platformConfig.errors.parentRequired',
  loadFailed: 'matrimonyOps.platformConfig.errors.loadFailed',
  addFailed: 'matrimonyOps.platformConfig.errors.addFailed',
  updateFailed: 'matrimonyOps.platformConfig.errors.updateFailed',
  added: 'matrimonyOps.platformConfig.toast.added',
  deactivateTitle: 'matrimonyOps.platformConfig.deactivateDialog.title',
  deactivateMessage: 'matrimonyOps.platformConfig.deactivateDialog.message',
  deactivateConfirm: 'matrimonyOps.platformConfig.deactivateDialog.confirm',
  activateTitle: 'matrimonyOps.platformConfig.activateDialog.title',
  activateMessage: 'matrimonyOps.platformConfig.activateDialog.message',
  activateConfirm: 'matrimonyOps.platformConfig.activateDialog.confirm',
  emptyMessage: 'matrimonyOps.platformConfig.empty',
} as const;

/** Columns of the options table; `t` translates a key in the active language. */
export function buildConfigOptionsColumns(
  t: (key: string) => string,
  category: ConfigCategory = CONFIG_DEFAULT_CATEGORY,
): RouCommonTableColumn<PlatformConfigOption>[] {
  const parentColumn: RouCommonTableColumn<PlatformConfigOption>[] = CONFIG_PARENT_CATEGORY[category]
    ? [{ key: 'parentValue', label: t(CONFIG_I18N.columnParent), render: (option) => option.parentValue ?? '' }]
    : [];
  return [
    { key: 'value', label: t(CONFIG_I18N.columnValue) },
    ...parentColumn,
    { key: 'displayOrder', label: t(CONFIG_I18N.columnDisplayOrder) },
    {
      key: 'active',
      label: t(CONFIG_I18N.columnStatus),
      render: (option) => t(option.active ? ACTIVE_LABEL_KEY : INACTIVE_LABEL_KEY),
    },
  ];
}

/** Privilege codes (privilege.json) behind the change actions on this screen. */
export const PLATFORM_CONFIG_PRIVILEGES = {
  create: 'MATRIMONY_CONFIG_OPTION_CREATE',
  activate: 'MATRIMONY_CONFIG_OPTION_ACTIVATE',
  deactivate: 'MATRIMONY_CONFIG_OPTION_DEACTIVATE',
} as const;
