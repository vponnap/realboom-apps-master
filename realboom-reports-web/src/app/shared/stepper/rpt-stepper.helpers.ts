import { RptStep, RptStepView } from './rpt-stepper.models';

/**
 * Resolves the state of every step.
 *
 * - The step at `activeIndex` is `current`.
 * - A step whose key is in `completedKeys` is `done`.
 * - Locking: when `lockedKeys` is given (not null) exactly those steps are locked (the parent owns the rule);
 *   otherwise every step after the first incomplete, non-optional step is locked.
 * - Anything else is `upcoming` (reachable but not done).
 * The current step is never shown as locked, and a done step is never locked by the default rule.
 */
export function resolveStepViews(
  steps: readonly RptStep[],
  activeIndex: number,
  completedKeys: readonly string[],
  lockedKeys: readonly string[] | null,
): RptStepView[] {
  const done = new Set(completedKeys);
  const firstBlocking = steps.findIndex((s, i) => !done.has(s.key) && !s.optional && i !== activeIndex);
  const isLocked = (step: RptStep, index: number): boolean => {
    if (lockedKeys) return lockedKeys.includes(step.key);
    if (done.has(step.key) || firstBlocking < 0) return false;
    return index > firstBlocking;
  };
  return steps.map((step, index) => {
    let state: RptStepView['state'];
    if (index === activeIndex) state = 'current';
    else if (isLocked(step, index)) state = 'locked';
    else if (done.has(step.key)) state = 'done';
    else state = 'upcoming';
    return { ...step, index, state };
  });
}

/** Share of done steps, 0..100, rounded (the progress bar width). */
export function stepProgressPercent(views: readonly RptStepView[], completedKeys: readonly string[]): number {
  if (!views.length) return 0;
  const done = new Set(completedKeys);
  const count = views.filter((v) => done.has(v.key)).length;
  return Math.round((count / views.length) * 100);
}
