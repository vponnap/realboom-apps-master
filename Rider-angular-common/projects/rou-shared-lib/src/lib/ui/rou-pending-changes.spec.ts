import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { of } from 'rxjs';
import { RouPendingChangesAware, rouPendingChangesGuard } from './rou-pending-changes';

describe('rouPendingChangesGuard', () => {
  const route = {} as ActivatedRouteSnapshot;
  const state = {} as RouterStateSnapshot;

  function component(pending: boolean, answer: ReturnType<RouPendingChangesAware['confirmDiscardChanges']>) {
    return { hasPendingChanges: vi.fn(() => pending), confirmDiscardChanges: vi.fn(() => answer) };
  }

  it('lets navigation through without asking when nothing is pending', () => {
    const c = component(false, false);
    expect(rouPendingChangesGuard(c, route, state, state)).toBe(true);
    expect(c.confirmDiscardChanges).not.toHaveBeenCalled();
  });

  it('returns the component answer when there are pending changes', () => {
    expect(rouPendingChangesGuard(component(true, false), route, state, state)).toBe(false);
    expect(rouPendingChangesGuard(component(true, true), route, state, state)).toBe(true);
  });

  it('passes a promise or observable answer through unchanged', () => {
    const promise = Promise.resolve(true);
    const observable = of(false);
    expect(rouPendingChangesGuard(component(true, promise), route, state, state)).toBe(promise);
    expect(rouPendingChangesGuard(component(true, observable), route, state, state)).toBe(observable);
  });
});
