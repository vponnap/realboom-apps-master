import { Provider, Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { Observable, of } from 'rxjs';
import { vi } from 'vitest';
import { WalletAdminService } from '../app/admin/shared/wallet-admin.service';
import { WalletErrorService } from '../app/admin/shared/wallet-error.service';
import { ConfirmDialogService } from '../app/shared/services/confirm-dialog.service';

export type Spy = ReturnType<typeof vi.fn>;

/** Everything a wallet screen spec needs to drive and observe a component built in an injection context. */
export interface WalletHarness {
  /** Mutable: set `access.granted` to a Set of privilege codes, or 'all'. */
  access: { granted: Set<string> | 'all' };
  service: Record<string, Spy>;
  notifier: { success: Spy; error: Spy; warning: Spy; info: Spy };
  errors: { messageFor: Spy; notify: Spy; codeOf: Spy };
  confirm: { confirm: Spy; confirmWithReason: Spy };
}

/** A page envelope as the admin service returns it. */
export function pageOf<T>(items: T[], total = items.length): { items: T[]; total: number } {
  return { items, total } as { items: T[]; total: number };
}

/**
 * Configures TestBed with doubles for the services every wallet screen injects. `serviceMethods` maps a
 * WalletAdminService method name to the value (or observable factory) it returns.
 */
export function setupWallet(
  serviceMethods: Record<string, unknown> = {},
  granted: Set<string> | 'all' = 'all',
  extra: Provider[] = [],
): WalletHarness {
  TestBed.resetTestingModule();
  const access: WalletHarness['access'] = { granted };
  const service: Record<string, Spy> = {};
  for (const [name, value] of Object.entries(serviceMethods)) {
    service[name] = vi.fn(() => (isObservable(value) ? value : of(value)));
  }
  const notifier = { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() };
  const errors = { messageFor: vi.fn(() => 'failed'), notify: vi.fn(() => 'failed'), codeOf: vi.fn(() => undefined) };
  const confirm = { confirm: vi.fn(() => of(true)), confirmWithReason: vi.fn(() => of('because')) };
  TestBed.configureTestingModule({
    imports: [TranslateModule.forRoot()],
    providers: [
      { provide: WalletAdminService, useValue: service },
      { provide: WalletErrorService, useValue: errors },
      { provide: RouNotificationService, useValue: notifier },
      {
        provide: RouPrivilegeAccessService,
        useValue: {
          can: (codes: string | readonly string[] | null | undefined) =>
            access.granted === 'all' || [codes ?? []].flat().some((c) => (access.granted as Set<string>).has(c)),
        },
      },
      { provide: ConfirmDialogService, useValue: confirm },
      ...extra,
    ],
  });
  return { access, service, notifier, errors, confirm };
}

function isObservable(value: unknown): value is Observable<unknown> {
  return !!value && typeof (value as Observable<unknown>).subscribe === 'function';
}

/** Builds a component class in an injection context (no template), the way the existing wallet specs do. */
export function build<T>(type: Type<T>): T {
  return TestBed.runInInjectionContext(() => new type());
}
