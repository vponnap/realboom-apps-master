import { RouCommonTableColumn } from 'rou-shared-lib';

import { EMPTY_CELL } from '../../shared/constants/table-cell.constants';
import { AgentReferral } from '../../shared/models/models';
import { cellDate, cellText } from '../../shared/utils/table-cells';

/** Resolves a translation key (TranslateService.instant) - a function type so these constants stay framework-free. */
export type AgentTranslate = (key: string, params?: Record<string, unknown>) => string;

const NS = 'matrimonyOps.agent.dashboard';

export const AGENT_REFERRAL_NO_PROFILE_KEY = `${NS}.noProfile`;

/** A customer who registered but has not paid shows as "awaiting payment" rather than the raw code. Values are translation keys. */
export const AGENT_REFERRAL_STATUS_LABEL_KEYS: Record<string, string> = {
  PENDING_ACTIVATION: `${NS}.statusLabels.PENDING_ACTIVATION`,
};

export const AGENT_REFERRAL_EMPTY_MESSAGE_KEY = `${NS}.empty`;

/** Privilege behind the work numbers (leads, meetings, overdue requests, marriages). */
export const AGENT_WORK_PRIVILEGE = 'MATRIMONY_AGENT_DASHBOARD_READ';

/** Translation keys of the work numbers. */
export const AGENT_WORK_KEYS = {
  customers: `${NS}.work.customers`,
  openLeads: `${NS}.work.openLeads`,
  meetings: `${NS}.work.meetings`,
  overdue: `${NS}.work.overdue`,
  successes: `${NS}.work.successes`,
} as const;

/** The account status of a customer an agent added who has not paid yet: the only one a fee can be collected for. */
/** HTTP status for a record that does not exist (the account has no agent record). */
export const HTTP_NOT_FOUND = 404;

export const AGENT_AWAITING_PAYMENT_STATUS = 'PENDING_ACTIVATION';

/** Privileges of the collect-fee action and of the policy it reads (which plans and modes are open). */
export const AGENT_COLLECT_PRIVILEGES = {
  collect: 'MATRIMONY_AGENT_CUSTOMER_FEE_CREATE',
  policy: 'MATRIMONY_AGENT_ONBOARDING_FEE_READ',
} as const;

/** Translation keys of the collect-fee panel. */
export const AGENT_COLLECT_KEYS = {
  choosePlan: `${NS}.collect.errors.choosePlan`,
  chooseMode: `${NS}.collect.errors.chooseMode`,
  chooseConsent: `${NS}.collect.errors.chooseConsent`,
  failed: `${NS}.collect.errors.failed`,
  recordedActive: `${NS}.collect.toast.recordedActive`,
  recordedPending: `${NS}.collect.toast.recordedPending`,
  modeNamespace: 'matrimonyOps.agent.addCustomer.paymentMode',
} as const;

/** Column headings are translation keys; `createAgentReferralColumns` resolves them for the active language. */
export const AGENT_REFERRAL_COLUMN_LABEL_KEYS = {
  fullName: `${NS}.columns.customer`,
  accountStatus: `${NS}.columns.status`,
  rewardCredits: `${NS}.columns.credits`,
  createdAt: `${NS}.columns.added`,
} as const;

export function createAgentReferralColumns(t: AgentTranslate): RouCommonTableColumn<AgentReferral>[] {
  return [
    {
      key: 'fullName',
      label: t(AGENT_REFERRAL_COLUMN_LABEL_KEYS.fullName),
      render: (referral) =>
        [referral.fullName ?? t(AGENT_REFERRAL_NO_PROFILE_KEY), referral.email].filter((part) => !!part).join(' · '),
    },
    {
      key: 'accountStatus',
      label: t(AGENT_REFERRAL_COLUMN_LABEL_KEYS.accountStatus),
      render: (referral) => {
        if (!referral.accountStatus) return EMPTY_CELL;
        const key = AGENT_REFERRAL_STATUS_LABEL_KEYS[referral.accountStatus];
        return key ? t(key) : referral.accountStatus;
      },
    },
    {
      key: 'rewardCredits',
      label: t(AGENT_REFERRAL_COLUMN_LABEL_KEYS.rewardCredits),
      render: (referral) => cellText(referral.rewardCredits),
    },
    {
      key: 'createdAt',
      label: t(AGENT_REFERRAL_COLUMN_LABEL_KEYS.createdAt),
      render: (referral) => cellDate(referral.createdAt),
    },
  ];
}
