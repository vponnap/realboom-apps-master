import { DebugElement } from '@angular/core';
import { ComponentFixture } from '@angular/core/testing';
import { NgModel } from '@angular/forms';
import { By } from '@angular/platform-browser';

/** Event object handed to template listeners that read `$event.target.value`, `$event.checked`, `$event.option` etc. */
export function fakeEvent(): Record<string, unknown> {
  return {
    target: Object.assign(document.createElement('input'), { value: 'v', checked: true }),
    value: 'v',
    checked: true,
    key: 'Enter',
    option: { value: 'v' },
    previousIndex: 0,
    currentIndex: 1,
    preventDefault: () => undefined,
    stopPropagation: () => undefined,
  };
}

/** Runs change detection on the component's own view (the fixture is zoneless, so `fixture.detectChanges` alone is not enough). */
export async function refresh(fixture: ComponentFixture<unknown>): Promise<void> {
  fixture.componentRef.changeDetectorRef.detectChanges();
  await fixture.whenStable();
  fixture.componentRef.changeDetectorRef.detectChanges();
}

/** Marks every ngModel control touched so the validation messages of empty or invalid fields are shown. */
export async function touchAll(fixture: ComponentFixture<unknown>): Promise<number> {
  const models = fixture.debugElement.queryAll(By.directive(NgModel));
  models.forEach((m) => {
    const model = m.injector.get(NgModel);
    model.control.markAsTouched();
    model.control.updateValueAndValidity();
  });
  await refresh(fixture);
  return models.length;
}

/** A value of the right shape for the control behind an ngModelChange output (array for multi selects, flipped boolean). */
export function modelValueFor(el: DebugElement): unknown {
  const current: unknown = el.injector.get(NgModel, null)?.model;
  if (Array.isArray(current)) return [...current];
  if (typeof current === 'boolean') return !current;
  if ((el.componentInstance as { multiple?: boolean } | null)?.multiple) return [];
  if (current !== null && typeof current === 'object') return current;
  return 'v';
}

/**
 * Invokes every listener and output subscription the rendered template registered, the way the browser would, and
 * returns how many ran plus the errors the application's own code raised (library host listeners may reject the fake event).
 */
export async function fireAll(
  fixture: ComponentFixture<unknown>,
  errors: unknown[],
  ownSource: string,
  skip: (el: DebugElement) => boolean = () => false,
): Promise<{ fired: number; own: string[] }> {
  const targets: Array<[DebugElement, string]> = [];
  fixture.debugElement.queryAll(By.all()).forEach((el) => {
    if (skip(el)) return;
    el.listeners.forEach((l) => targets.push([el, l.name]));
  });
  errors.length = 0;
  targets.forEach(([el, name]) => el.triggerEventHandler(name, name === 'ngModelChange' ? modelValueFor(el) : fakeEvent()));
  await refresh(fixture);
  const own = errors.filter((e) => String((e as Error)?.stack).includes(ownSource)).map((e) => String((e as Error).stack).slice(0, 300));
  return { fired: targets.length, own };
}
