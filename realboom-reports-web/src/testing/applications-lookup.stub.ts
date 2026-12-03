import { signal } from '@angular/core';
import { RouApplication } from 'rou-shared-lib';
import { BehaviorSubject, Observable, of, throwError } from 'rxjs';

/** An application as UAM's lookup returns it. */
export function testApplication(code: string, name: string, displayOrder = 1): RouApplication {
  return { code, name, type: 'WEB', displayOrder };
}

/** A stand-in for rou-shared-lib's RouApplicationsService (no HTTP): the list, or a failing load. */
export function applicationsLookupStub(list: RouApplication[] = [], failing = false) {
  const state = new BehaviorSubject<RouApplication[]>(list);
  const loadFailed = signal(failing);
  const answer = (): Observable<RouApplication[]> => (failing ? throwError(() => new Error('lookup down')) : of(list));
  return {
    applications$: state.asObservable(),
    applications: signal(list),
    loadFailed,
    loading: signal(false),
    load: vi.fn(answer),
    refresh: vi.fn(answer),
    clear: vi.fn(),
    find: (code: string | null | undefined) => list.find((a) => a.code === code),
    nameOf: (code: string | null | undefined) => (code ? (list.find((a) => a.code === code)?.name ?? code) : ''),
  };
}
