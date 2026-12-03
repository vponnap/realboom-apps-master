/** Visual state of one step of {@link RptStepper}. */
export type RptStepState = 'done' | 'current' | 'upcoming' | 'locked';

/**
 * How the stepper lays itself out:
 * - `auto` (default): a vertical rail when the `rpt-stepper` container is wide enough, otherwise a compact bar
 *   (the parent declares that container, see the RptStepper doc comment);
 * - `vertical` / `compact`: always that layout.
 */
export type RptStepperLayout = 'auto' | 'vertical' | 'compact';

/** One step as the parent describes it. */
export interface RptStep {
  /** Stable id of the step (not shown). */
  key: string;
  /** Translation key (or plain text) of the step title. */
  title: string;
  /** Translation key (or plain text) of the one-line summary under the title. */
  summary?: string;
  /** Optional bootstrap-icons class of the step (e.g. `bi-database`); shown in the compact bar only. */
  icon?: string;
  /** An optional step never locks the steps after it in the default lock rule. */
  optional?: boolean;
}

/** A step with its resolved state, as the template renders it. */
export interface RptStepView extends RptStep {
  index: number;
  state: RptStepState;
}

/** Payload of the `stepSelect` output. */
export interface RptStepSelectEvent {
  index: number;
  key: string;
}
