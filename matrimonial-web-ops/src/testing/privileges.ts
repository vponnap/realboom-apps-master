import { Provider } from '@angular/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { Subject } from 'rxjs';

/** Test double of RouPrivilegeAccessService: holds exactly the given privilege codes, or everything for 'all'. */
export class PrivilegeStub {
  readonly changes$ = new Subject<void>();

  constructor(public granted: Set<string> | 'all' = 'all') {}

  can(codes: string | readonly string[] | null | undefined): boolean {
    if (this.granted === 'all') return true;
    return [codes ?? []].flat().some((code) => (this.granted as Set<string>).has(code));
  }

  canOpen(): boolean | null {
    return null;
  }

  grant(...codes: string[]): void {
    this.granted = new Set(codes);
    this.changes$.next();
  }
}

export function providePrivileges(stub: PrivilegeStub): Provider {
  return { provide: RouPrivilegeAccessService, useValue: stub };
}
