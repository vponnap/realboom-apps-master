const NS = 'matrimonyOps.agent.funnel';

/** Privilege behind the funnel report. */
export const FUNNEL_PRIVILEGE = 'MATRIMONY_FRANCHISE_FUNNEL_READ';

/** The periods offered, in days, and the one shown first. */
export const FUNNEL_PERIODS: readonly number[] = [30, 90, 365];
export const FUNNEL_DEFAULT_DAYS = 90;

/** Translation key of each funnel step; a code with no key is shown as it is. */
export const FUNNEL_STEP_KEYS: Readonly<Record<string, string>> = {
  REQUESTED: `${NS}.steps.REQUESTED`,
  SHOWN_TO_FIRST: `${NS}.steps.SHOWN_TO_FIRST`,
  FIRST_LIKED: `${NS}.steps.FIRST_LIKED`,
  SHOWN_TO_SECOND: `${NS}.steps.SHOWN_TO_SECOND`,
  SECOND_LIKED: `${NS}.steps.SECOND_LIKED`,
  MET: `${NS}.steps.MET`,
  FAMILIES_AGREED: `${NS}.steps.FAMILIES_AGREED`,
  MARRIAGE_FIXED: `${NS}.steps.MARRIAGE_FIXED`,
  CONFIRMED: `${NS}.steps.CONFIRMED`,
};

export const FUNNEL_LOAD_FAILED_KEY = `${NS}.errors.loadFailed`;
