import { RptStepState } from './rpt-stepper.models';

/** Prefix of the stepper's translation keys. */
export const RPT_STEPPER_I18N = 'reports.stepper';

/** Translation key of the screen-reader text of each state (used inside each step's aria-label). */
export const RPT_STEP_STATE_KEYS: Record<RptStepState, string> = {
  done: `${RPT_STEPPER_I18N}.states.done`,
  current: `${RPT_STEPPER_I18N}.states.current`,
  upcoming: `${RPT_STEPPER_I18N}.states.upcoming`,
  locked: `${RPT_STEPPER_I18N}.states.locked`,
};

/** Translation keys of the stepper's own texts. */
export const RPT_STEPPER_TEXT_KEYS = {
  navLabel: `${RPT_STEPPER_I18N}.navLabel`,
  stepOf: `${RPT_STEPPER_I18N}.stepOf`,
  itemLabel: `${RPT_STEPPER_I18N}.itemLabel`,
  lockedHint: `${RPT_STEPPER_I18N}.lockedHint`,
  jumpTo: `${RPT_STEPPER_I18N}.jumpTo`,
  progress: `${RPT_STEPPER_I18N}.progress`,
} as const;

/** Keys that activate a step from the keyboard (the element is a button, so this mirrors the native behaviour). */
export const RPT_STEPPER_ACTIVATION_KEYS: readonly string[] = ['Enter', ' ', 'Spacebar'];
