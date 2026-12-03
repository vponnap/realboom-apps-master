import { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Provider } from '@angular/core';
import { ROU_CONFIG, RouDocumentService, RouSharedLibConfig } from 'rou-shared-lib';
import { Observable, Subject, of } from 'rxjs';
import { PageView } from '../app/shared/models/api-envelopes.models';

/** Builds a component class without rendering its template (constructor-injected / inject() fields work). */
export function createInContext<T>(type: Type<T>): T {
  return TestBed.runInInjectionContext(() => new type());
}

/** A typed fixture from a partial object (specs only fill the fields the code under test reads). */
export function partial<T>(value: Partial<T>): T {
  return value as T;
}

/** One-based page view of `items` (single page unless `total` says otherwise). */
export function pageOf<T>(items: T[], total = items.length, page = 1, pageSize = 20): PageView<T> {
  return { items, total, page, pageSize, totalPages: Math.max(1, Math.ceil(total / pageSize)) };
}

/** Stand-in for RouPrivilegeAccessService: grants exactly the codes set through `grant`, and emits like the real one. */
export class PrivilegeStub {
  private readonly subject = new Subject<void>();
  private granted: string[];
  readonly changes$: Observable<void> = this.subject.asObservable();

  constructor(initial: string[] = []) {
    this.granted = [...initial];
  }

  grant(codes: string[]): void {
    this.granted = [...codes];
    this.subject.next();
  }

  can = (codes: string | readonly string[] | null | undefined): boolean => {
    if (codes === null || codes === undefined) return true;
    return (Array.isArray(codes) ? (codes as readonly string[]) : [codes as string]).some((c) => this.granted.includes(c));
  };
}

/** Providers a screen needs when its template renders rou-doc-upload (document service and library config stubs). */
export const ROU_DOC_UPLOAD_TEST_PROVIDERS: Provider[] = [
  { provide: ROU_CONFIG, useValue: { currentUserId: () => '' } as unknown as RouSharedLibConfig },
  { provide: RouDocumentService, useValue: { list: () => of([]), upload: () => of({}), getMetadata: () => of({}), delete: () => of(undefined) } },
];
