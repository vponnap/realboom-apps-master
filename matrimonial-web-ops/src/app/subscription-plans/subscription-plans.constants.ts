import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';

import { PlanTier, SubscriptionPlan } from '../shared/models/models';
import { cellAmount } from '../shared/utils/table-cells';

/** Prefix of every translation key owned by this screen. */
export const SUBSCRIPTION_PLANS_I18N = 'matrimonyOps.subscriptionPlans';

export const PLAN_DEFAULT_DURATION_DAYS = 90;
export const PLAN_DEFAULT_PRICE = 0;
export const PLAN_DEFAULT_CURRENCY = 'INR';
/** A plan whose length is a whole number of these is shown in months. */
export const PLAN_DAYS_PER_MONTH = 30;
/** Most extra benefit lines the server accepts on a plan. */
export const PLAN_MAX_BENEFIT_LINES = 12;
/** How many plans one page of the screen reads (a deployment has a handful of tiers and durations). */
export const SUBSCRIPTION_PLANS_PAGE_SIZE = 100;

export const SUBSCRIPTION_PLANS_EMPTY_MESSAGE_KEY = `${SUBSCRIPTION_PLANS_I18N}.empty`;
export const SUBSCRIPTION_PLANS_LOAD_ERROR_KEY = `${SUBSCRIPTION_PLANS_I18N}.loadError`;

/** The tiers a plan can belong to, lowest first. */
export const PLAN_TIERS: readonly PlanTier[] = ['SILVER', 'GOLD', 'PLATINUM'];

/** How the "contact views" choice maps to the number the server stores (-1 unlimited, 0 none, n a cap). */
export const CONTACT_VIEW_MODES = ['UNLIMITED', 'LIMITED', 'NONE'] as const;
export type ContactViewMode = (typeof CONTACT_VIEW_MODES)[number];
export const CONTACT_VIEWS_UNLIMITED = -1;
export const CONTACT_VIEWS_DEFAULT_CAP = 25;

/** The two ways the plans are laid out. */
export const PLAN_VIEWS = ['cards', 'table', 'members'] as const;
export type PlanView = (typeof PLAN_VIEWS)[number];

/** Table columns with headings and cell text resolved through the translate service at render time. */
export function buildSubscriptionPlansColumns(translate: TranslateService): RouCommonTableColumn<SubscriptionPlan>[] {
  const t = (key: string, params?: Record<string, unknown>): string => translate.instant(key, params) as string;
  return [
    { key: 'name', label: t(`${SUBSCRIPTION_PLANS_I18N}.columns.name`) },
    {
      key: 'tier',
      label: t(`${SUBSCRIPTION_PLANS_I18N}.columns.tier`),
      render: (plan) => (plan.tier ? t(`${SUBSCRIPTION_PLANS_I18N}.tiers.${plan.tier}`) : t(`${SUBSCRIPTION_PLANS_I18N}.tiers.none`)),
    },
    {
      key: 'durationDays',
      label: t(`${SUBSCRIPTION_PLANS_I18N}.columns.duration`),
      render: (plan) => t(`${SUBSCRIPTION_PLANS_I18N}.durationDays`, { count: plan.durationDays }),
    },
    {
      key: 'price',
      label: t(`${SUBSCRIPTION_PLANS_I18N}.columns.price`),
      render: (plan) => cellAmount(plan.price),
    },
    {
      key: 'active',
      label: t(`${SUBSCRIPTION_PLANS_I18N}.columns.status`),
      render: (plan) =>
        t(plan.active ? `${SUBSCRIPTION_PLANS_I18N}.active` : `${SUBSCRIPTION_PLANS_I18N}.inactive`),
    },
  ];
}

/** Privilege codes (privilege.json) behind the actions on this screen. */
export const SUBSCRIPTION_PLANS_PRIVILEGES = {
  create: 'MATRIMONY_SUBSCRIPTION_PLAN_CREATE',
  update: 'MATRIMONY_SUBSCRIPTION_PLAN_UPDATE',
  activate: 'MATRIMONY_SUBSCRIPTION_PLAN_ACTIVATE',
  deactivate: 'MATRIMONY_SUBSCRIPTION_PLAN_DEACTIVATE',
  summary: 'MATRIMONY_SUBSCRIPTION_PLAN_SUMMARY_READ',
  members: 'MATRIMONY_SUBSCRIPTION_MEMBERS_LIST',
} as const;

/**
 * Starting points for the three tiers, so an empty screen is one click from a sensible first plan. They only pre-fill the
 * editor: nothing is saved until Ops reviews the figures (the prices are placeholders to change) and presses Save.
 */
export interface PlanTemplate {
  tier: PlanTier;
  durationDays: number;
  price: number;
  contactViews: number;
  unlimitedInterests: boolean;
  premiumSearchFilters: boolean;
  profileHighlight: boolean;
  relationshipManager: boolean;
  recommended: boolean;
  sortOrder: number;
}

export const PLAN_TEMPLATES: readonly PlanTemplate[] = [
  { tier: 'SILVER', durationDays: 90, price: 999, contactViews: 10, unlimitedInterests: false, premiumSearchFilters: false, profileHighlight: false, relationshipManager: false, recommended: false, sortOrder: 0 },
  { tier: 'GOLD', durationDays: 180, price: 1999, contactViews: 30, unlimitedInterests: true, premiumSearchFilters: true, profileHighlight: false, relationshipManager: false, recommended: true, sortOrder: 1 },
  { tier: 'PLATINUM', durationDays: 365, price: 3999, contactViews: -1, unlimitedInterests: true, premiumSearchFilters: true, profileHighlight: true, relationshipManager: true, recommended: false, sortOrder: 2 },
];

/** How many member subscriptions one page of the members view reads. */
export const SUBSCRIPTION_MEMBERS_PAGE_SIZE = 50;

/** The icon of each view in the switch. */
export const PLAN_VIEW_ICONS: Record<'cards' | 'table' | 'members', string> = {
  cards: 'bi-grid-3x2-gap',
  table: 'bi-table',
  members: 'bi-clock-history',
};
