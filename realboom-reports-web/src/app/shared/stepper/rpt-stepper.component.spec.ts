import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonModule } from '@angular/common';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RptStepper } from './rpt-stepper.component';
import { resolveStepViews, stepProgressPercent } from './rpt-stepper.helpers';
import { RptStep, RptStepSelectEvent } from './rpt-stepper.models';

const STEPS: RptStep[] = [
  { key: 'a', title: 'steps.a', summary: 'steps.a.sum', icon: 'bi-gear' },
  { key: 'b', title: 'steps.b' },
  { key: 'c', title: 'steps.c', summary: 'steps.c.sum' },
  { key: 'd', title: 'steps.d' },
];

describe('resolveStepViews / stepProgressPercent', () => {
  it('marks the active step current, completed ones done and locks after the first incomplete step', () => {
    const views = resolveStepViews(STEPS, 1, ['a'], null);
    expect(views.map((v) => v.state)).toEqual(['done', 'current', 'upcoming', 'locked']);
    expect(views.map((v) => v.index)).toEqual([0, 1, 2, 3]);
  });

  it('keeps a done step reachable when the user went back to an earlier step', () => {
    expect(resolveStepViews(STEPS, 0, ['a', 'b'], null).map((v) => v.state)).toEqual(['current', 'done', 'upcoming', 'locked']);
  });

  it('does not lock anything when every other step is done', () => {
    expect(resolveStepViews(STEPS, 3, ['a', 'b', 'c'], null).map((v) => v.state)).toEqual(['done', 'done', 'done', 'current']);
  });

  it('skips optional steps in the default lock rule', () => {
    const steps = [STEPS[0], { ...STEPS[1], optional: true }, STEPS[2], STEPS[3]];
    expect(resolveStepViews(steps, 0, [], null).map((v) => v.state)).toEqual(['current', 'upcoming', 'upcoming', 'locked']);
  });

  it('uses the parent lock list when given, even for done steps, but never locks the current step', () => {
    expect(resolveStepViews(STEPS, 1, ['a', 'c'], ['b', 'c']).map((v) => v.state)).toEqual(['done', 'current', 'locked', 'upcoming']);
  });

  it('computes the share of done steps', () => {
    const views = resolveStepViews(STEPS, 0, ['a', 'b'], null);
    expect(stepProgressPercent(views, ['a', 'b'])).toBe(50);
    expect(stepProgressPercent(views, ['x'])).toBe(0);
    expect(stepProgressPercent([], ['a'])).toBe(0);
  });
});

describe('RptStepper', () => {
  let fixture: ComponentFixture<RptStepper>;
  let emitted: RptStepSelectEvent[];
  const el = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const items = (): HTMLButtonElement[] => Array.from(el().querySelectorAll<HTMLButtonElement>('.rpt-step'));

  async function render(inputs: Partial<Record<string, unknown>> = {}): Promise<void> {
    const values: Record<string, unknown> = { steps: STEPS, activeIndex: 1, completedKeys: ['a'], ...inputs };
    Object.entries(values).forEach(([k, v]) => fixture.componentRef.setInput(k, v));
    fixture.detectChanges();
    await fixture.whenStable();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [CommonModule, TranslateModule.forRoot()],
      declarations: [RptStepper],
    });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      reports: {
        stepper: {
          navLabel: 'Configuration steps',
          stepOf: 'Step {{current}} of {{total}}',
          itemLabel: 'Step {{number}}: {{title}}, {{state}}',
          lockedHint: 'Finish the earlier steps first',
          progress: '{{percent}}% complete',
          states: { done: 'completed', current: 'current step', upcoming: 'not started', locked: 'locked' },
        },
      },
      steps: { a: 'Application', b: 'Data source', c: 'Storage', d: 'Review' },
    });
    translate.use('en');
    fixture = TestBed.createComponent(RptStepper);
    emitted = [];
    fixture.componentInstance.stepSelect.subscribe((e) => emitted.push(e));
  });

  afterEach(() => TestBed.resetTestingModule());

  it('renders an ordered list inside a labelled nav with one item per step and its state class', async () => {
    await render();
    const nav = el().querySelector('nav')!;
    expect(nav.getAttribute('aria-label')).toBe('Configuration steps');
    expect(el().querySelectorAll('ol.rpt-list > li').length).toBe(4);
    const classes = Array.from(el().querySelectorAll('.rpt-item')).map((li) => ['is-done', 'is-current', 'is-upcoming', 'is-locked'].find((c) => li.classList.contains(c)));
    expect(classes).toEqual(['is-done', 'is-current', 'is-upcoming', 'is-locked']);
    expect(el().querySelectorAll('.rpt-item.is-last').length).toBe(1);
    expect(el().querySelector('.rpt-item.is-last')).toBe(el().querySelectorAll('.rpt-item')[3]);
  });

  it('uses a custom navigation label when one is given', async () => {
    await render({ ariaLabel: 'Report steps' });
    expect(el().querySelector('nav')!.getAttribute('aria-label')).toBe('Report steps');
  });

  it('shows a check on done steps, the number on current/upcoming ones and a lock on locked ones', async () => {
    await render();
    const markers = items().map((b) => b.querySelector('.rpt-marker')!);
    expect(markers[0].querySelector('.bi-check-lg')).toBeTruthy();
    expect(markers[1].textContent!.trim()).toBe('2');
    expect(markers[2].textContent!.trim()).toBe('3');
    expect(markers[3].querySelector('.bi-lock-fill')).toBeTruthy();
  });

  it('shows the title and the one-line summary when there is one', async () => {
    await render();
    expect(items()[0].querySelector('.rpt-title')!.textContent).toContain('Application');
    expect(items()[0].querySelector('.rpt-summary')).toBeTruthy();
    expect(items()[1].querySelector('.rpt-summary')).toBeNull();
  });

  it('sets aria-current on the current step and aria-disabled, tabindex and a tooltip on locked steps', async () => {
    await render();
    const [done, current, upcoming, locked] = items();
    expect(current.getAttribute('aria-current')).toBe('step');
    expect(done.getAttribute('aria-current')).toBeNull();
    expect(locked.getAttribute('aria-disabled')).toBe('true');
    expect(locked.getAttribute('tabindex')).toBe('-1');
    expect(locked.getAttribute('title')).toBe('Finish the earlier steps first');
    expect(upcoming.getAttribute('aria-disabled')).toBeNull();
    expect(upcoming.getAttribute('tabindex')).toBeNull();
    expect(upcoming.getAttribute('title')).toBeNull();
    expect(items().every((b) => b.type === 'button')).toBe(true);
  });

  it('gives every step an aria-label with its number, translated title and translated state', async () => {
    await render();
    expect(items().map((b) => b.getAttribute('aria-label'))).toEqual([
      'Step 1: Application, completed',
      'Step 2: Data source, current step',
      'Step 3: Storage, not started',
      'Step 4: Review, locked',
    ]);
  });

  it('emits stepSelect for done and upcoming steps only', async () => {
    await render();
    items()[0].click();
    items()[1].click();
    items()[2].click();
    items()[3].click();
    expect(emitted).toEqual([
      { index: 0, key: 'a' },
      { index: 2, key: 'c' },
    ]);
  });

  it('activates a step with Enter or Space once, ignores other keys and locked steps', async () => {
    await render();
    const enter = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    items()[0].dispatchEvent(enter);
    expect(enter.defaultPrevented).toBe(true);
    const space = new KeyboardEvent('keydown', { key: ' ', cancelable: true });
    items()[2].dispatchEvent(space);
    expect(space.defaultPrevented).toBe(true);
    const tab = new KeyboardEvent('keydown', { key: 'Tab', cancelable: true });
    items()[0].dispatchEvent(tab);
    expect(tab.defaultPrevented).toBe(false);
    items()[3].dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', cancelable: true }));
    expect(emitted).toEqual([
      { index: 0, key: 'a' },
      { index: 2, key: 'c' },
    ]);
  });

  it('ignores a selection outside the list', async () => {
    await render();
    fixture.componentInstance.select(9);
    expect(emitted).toEqual([]);
  });

  it('shows "Step X of N" and a progress bar of the done share', async () => {
    await render({ activeIndex: 2, completedKeys: ['a', 'b'] });
    expect(el().querySelector('.rpt-count')!.textContent!.trim()).toBe('Step 3 of 4');
    const bar = el().querySelector('[role="progressbar"]')!;
    expect(bar.getAttribute('aria-valuenow')).toBe('50');
    expect(bar.getAttribute('aria-valuetext')).toBe('50% complete');
    expect(bar.getAttribute('aria-labelledby')).toBe(el().querySelector('.rpt-count')!.id);
    expect((el().querySelector('.rpt-progress-bar') as HTMLElement).style.width).toBe('50%');
  });

  it('clamps the step number to the list', async () => {
    await render({ activeIndex: 7 });
    expect(el().querySelector('.rpt-count')!.textContent!.trim()).toBe('Step 4 of 4');
    expect(fixture.componentInstance.current()).toBeUndefined();
  });

  it('follows the parent lock list', async () => {
    await render({ activeIndex: 0, completedKeys: ['a', 'b'], lockedKeys: ['c', 'd'] });
    expect(items().map((b) => b.getAttribute('aria-disabled'))).toEqual([null, null, 'true', 'true']);
  });

  it('shows the save status only when there is one', async () => {
    await render();
    expect(el().querySelector('.rpt-status')).toBeNull();
    await render({ statusText: 'Draft saved at 10:42' });
    const status = el().querySelector('.rpt-status')!;
    expect(status.getAttribute('role')).toBe('status');
    expect(status.textContent).toContain('Draft saved at 10:42');
  });

  describe('compact bar', () => {
    it('shows the current step title with its icon and a select of every step, locked ones disabled', async () => {
      await render();
      expect(el().querySelector('.rpt-compact-title')!.textContent).toContain('Data source');
      await render({ activeIndex: 0, completedKeys: [] });
      expect(el().querySelector('.rpt-compact-icon.bi-gear')).toBeTruthy();
      await render();
      const select = el().querySelector<HTMLSelectElement>('select.rpt-jump')!;
      const label = el().querySelector<HTMLLabelElement>('label[for="' + select.id + '"]');
      expect(label).toBeTruthy();
      const options = Array.from(select.options);
      expect(options.length).toBe(4);
      expect(options.map((o) => o.disabled)).toEqual([false, false, false, true]);
      expect(options[1].selected).toBe(true);
      expect(options[0].textContent).toContain('✓');
    });

    it('emits for a reachable choice and puts the select back for a locked or current one', async () => {
      await render();
      const select = el().querySelector<HTMLSelectElement>('select.rpt-jump')!;
      select.value = '0';
      select.dispatchEvent(new Event('change'));
      expect(emitted).toEqual([{ index: 0, key: 'a' }]);
      Array.from(select.options)[3].disabled = false;
      select.value = '3';
      select.dispatchEvent(new Event('change'));
      expect(select.value).toBe('1');
      select.value = '1';
      select.dispatchEvent(new Event('change'));
      expect(emitted.length).toBe(1);
      fixture.componentInstance.onJump({ target: null } as unknown as Event);
      expect(emitted.length).toBe(1);
    });
  });

  it('reflects the layout input as host classes', async () => {
    await render();
    const host = el();
    expect(host.classList.contains('rpt-stepper-host')).toBe(true);
    expect(host.classList.contains('rpt-layout-vertical')).toBe(false);
    await render({ layout: 'vertical' });
    expect(host.classList.contains('rpt-layout-vertical')).toBe(true);
    await render({ layout: 'compact' });
    expect(host.classList.contains('rpt-layout-compact')).toBe(true);
    expect(host.classList.contains('rpt-layout-vertical')).toBe(false);
  });

  it('gives each instance unique element ids', () => {
    const other = TestBed.createComponent(RptStepper);
    expect(other.componentInstance.uid).not.toBe(fixture.componentInstance.uid);
  });
});
