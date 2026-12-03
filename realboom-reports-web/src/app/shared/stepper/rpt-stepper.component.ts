import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { RPT_STEP_STATE_KEYS, RPT_STEPPER_ACTIVATION_KEYS, RPT_STEPPER_TEXT_KEYS } from './rpt-stepper.constants';
import { resolveStepViews, stepProgressPercent } from './rpt-stepper.helpers';
import { RptStep, RptStepperLayout, RptStepSelectEvent, RptStepView } from './rpt-stepper.models';

let nextStepperId = 0;

/**
 * Presentational step navigation for multi-step forms: a vertical rail of numbered circles joined by a line that fills
 * as steps are completed, a "Step X of N" header with a progress bar, and an optional save-status line at the bottom.
 * On a narrow layout it collapses into a compact bar ("Step X of N: <title>", progress bar and a "go to step" select).
 * It holds no form state: the parent decides what is done, what is locked and what happens on selection.
 *
 * ## Adopting it in another form (e.g. the report configuration form)
 *
 * ```html
 * <form class="my-layout">                      <!-- container-type: inline-size; container-name: rpt-stepper -->
 *   <rpt-stepper [steps]="steps" [activeIndex]="step" [completedKeys]="doneKeys" [lockedKeys]="lockedKeys"
 *                [statusText]="'…' | translate" (stepSelect)="goToStep($event.index)"></rpt-stepper>
 *   <section>…the current step…</section>
 * </form>
 * ```
 *
 * Inputs
 * - `steps` (required): `RptStep[]` — `key`, `title` and optional `summary` (translation keys, or plain text),
 *   optional `icon` (bootstrap-icons class) and `optional` (does not lock later steps). Keep it a constant array.
 * - `activeIndex`: index of the step being shown (default 0).
 * - `completedKeys`: keys of the steps that are done (green check, clickable).
 * - `lockedKeys`: keys of the steps the user may not open yet. Leave it `null` (default) to use the built-in rule:
 *   every step after the first incomplete, non-optional step is locked. Pass your own list when the form already has
 *   its own "may this step be opened" logic, so the rail never offers a step the form would refuse.
 * - `statusText`: short text at the bottom of the rail, e.g. "Draft saved at 10:42" (already translated); hidden when null.
 * - `ariaLabel`: accessible name of the navigation (defaults to the translated "Configuration steps").
 * - `layout`: `'auto'` (default), `'vertical'` or `'compact'`.
 *
 * Output
 * - `stepSelect`: `{ index, key }` when the user picks a done/reachable step other than the current one (never for a
 *   locked one). The parent still validates and changes `activeIndex` itself.
 *
 * What the parent provides for the `auto` layout
 * - An ancestor element with `container-type: inline-size; container-name: rpt-stepper` around the stepper and the form
 *   (use the `rpt-stepper-container` mixin of `_rpt-stepper-layout.scss`), and its own two-column grid from the same
 *   breakpoint (`rpt-stepper-wide` mixin). Without that container the stepper stays in the compact layout (or falls back
 *   to a viewport media query on browsers without container queries).
 *
 * Texts come from `reports.stepper.*` in the 7 language files.
 */
@Component({
  selector: 'rpt-stepper',
  templateUrl: './rpt-stepper.component.html',
  styleUrl: './rpt-stepper.component.scss',
  standalone: false,
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'rpt-stepper-host',
    '[class.rpt-layout-vertical]': "layout() === 'vertical'",
    '[class.rpt-layout-compact]': "layout() === 'compact'",
  },
})
export class RptStepper {
  readonly steps = input.required<readonly RptStep[]>();
  readonly activeIndex = input<number>(0);
  readonly completedKeys = input<readonly string[]>([]);
  readonly lockedKeys = input<readonly string[] | null>(null);
  readonly statusText = input<string | null>(null);
  readonly ariaLabel = input<string | null>(null);
  readonly layout = input<RptStepperLayout>('auto');

  readonly stepSelect = output<RptStepSelectEvent>();

  readonly text = RPT_STEPPER_TEXT_KEYS;
  readonly stateKeys = RPT_STEP_STATE_KEYS;
  /** Unique id prefix, so two steppers on one page never share element ids. */
  readonly uid = `rpt-stepper-${nextStepperId++}`;

  readonly views = computed<RptStepView[]>(() =>
    resolveStepViews(this.steps(), this.activeIndex(), this.completedKeys(), this.lockedKeys()),
  );
  readonly current = computed<RptStepView | undefined>(() => this.views()[this.activeIndex()]);
  readonly total = computed(() => this.views().length);
  /** 1-based number of the current step, clamped to the list. */
  readonly currentNumber = computed(() => Math.min(Math.max(this.activeIndex() + 1, 1), Math.max(this.total(), 1)));
  readonly percent = computed(() => stepProgressPercent(this.views(), this.completedKeys()));

  /** Emits the selection of a step unless it is the current one, locked or out of range. */
  select(index: number): void {
    const view = this.views()[index];
    if (!view || view.state === 'current' || view.state === 'locked') return;
    this.stepSelect.emit({ index, key: view.key });
  }

  /** Enter / Space on a step (preventDefault also stops the button's synthetic click, so it fires once). */
  onKeydown(event: KeyboardEvent, index: number): void {
    if (!RPT_STEPPER_ACTIVATION_KEYS.includes(event.key)) return;
    event.preventDefault();
    this.select(index);
  }

  /** Change of the compact bar's select; a refused choice puts the select back on the current step. */
  onJump(event: Event): void {
    const target = event.target as HTMLSelectElement | null;
    if (!target) return;
    const index = Number(target.value);
    const view = this.views()[index];
    if (!view || view.state === 'locked' || view.state === 'current') {
      target.value = String(this.activeIndex());
      return;
    }
    this.select(index);
  }
}
