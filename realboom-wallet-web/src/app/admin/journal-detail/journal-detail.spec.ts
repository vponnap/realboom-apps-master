import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { JournalDetail, JournalStatus, JournalType } from '../shared/wallet.models';
import { WalletJournalDetail } from './journal-detail';

function journal(over: { journalId?: string; status?: JournalStatus; journalType?: JournalType } = {}): JournalDetail {
  return {
    journalId: 'j1', journalType: 'ADMIN_GRANT', status: 'POSTED', appCode: 'MATRIMONY', idempotencyKey: 'k', initiatedByUserId: 'admin',
    initiatedByRole: 'SUPER_ADMIN', subjectUserId: 'u1', referenceType: null, referenceId: null, reversalOfJournalId: null,
    description: null, correlationId: null, postedAt: '2026-01-01T00:00:00Z', totalAmount: { code: 'INR', value: 10 }, replayed: false,
    entries: [], lots: [], allocations: [], ...over,
  };
}

describe('WalletJournalDetail', () => {
  let privileges: Set<string>;
  let service: { journal: ReturnType<typeof vi.fn>; reverse: ReturnType<typeof vi.fn> };
  let confirm: { confirmWithReason: ReturnType<typeof vi.fn> };
  let errors: { messageFor: ReturnType<typeof vi.fn>; notify: ReturnType<typeof vi.fn> };
  let notifier: { success: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    privileges = new Set(['WALLET_ADMIN_JOURNAL_READ', 'WALLET_ADMIN_JOURNAL_REVERSE']);
    service = { journal: vi.fn(() => of(journal())), reverse: vi.fn(() => of(journal({ journalId: 'j2', journalType: 'REVERSAL' }))) };
    confirm = { confirmWithReason: vi.fn(() => of('wrong amount')) };
    errors = { messageFor: vi.fn(() => 'load failed'), notify: vi.fn() };
    notifier = { success: vi.fn() };
    router = { navigate: vi.fn(() => Promise.resolve(true)) };
  });

  function create(): WalletJournalDetail {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: errors },
        { provide: RouNotificationService, useValue: notifier },
        { provide: ConfirmDialogService, useValue: confirm },
        { provide: RouPrivilegeAccessService, useValue: { can: (code: string) => privileges.has(code) } },
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ journalId: 'j1' })), snapshot: { data: {} } } },
        { provide: Router, useValue: router },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new WalletJournalDetail());
    c.ngOnInit();
    return c;
  }

  it('loads the journal from the route', () => {
    const c = create();

    expect(service.journal).toHaveBeenCalledWith('j1');
    expect(c.journal?.journalId).toBe('j1');
    c.ngOnDestroy();
  });

  it('does not fetch the detail without WALLET_ADMIN_JOURNAL_READ', () => {
    privileges.delete('WALLET_ADMIN_JOURNAL_READ');
    const c = create();

    expect(c.canRead).toBe(false);
    expect(service.journal).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('offers reverse on a posted journal with WALLET_ADMIN_JOURNAL_REVERSE', () => {
    const c = create();

    expect(c.canReverse(journal())).toBe(true);
    c.ngOnDestroy();
  });

  it('hides reverse without WALLET_ADMIN_JOURNAL_REVERSE', () => {
    privileges.delete('WALLET_ADMIN_JOURNAL_REVERSE');
    const c = create();

    expect(c.canReverse(journal())).toBe(false);
    c.reverse();
    expect(confirm.confirmWithReason).not.toHaveBeenCalled();
    expect(service.reverse).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('hides reverse on a REVERSED journal and on a REVERSAL journal', () => {
    const c = create();

    expect(c.canReverse(journal({ status: 'REVERSED' }))).toBe(false);
    expect(c.canReverse(journal({ journalType: 'REVERSAL' }))).toBe(false);
    expect(c.canReverse(null)).toBe(false);
    c.ngOnDestroy();
  });

  it('reverses with the reason, then opens the new reversal journal', () => {
    const c = create();

    c.reverse();

    expect(service.reverse).toHaveBeenCalledTimes(1);
    const [id, body, key] = service.reverse.mock.calls[0];
    expect(id).toBe('j1');
    expect(body).toEqual({ reason: 'wrong amount' });
    expect(typeof key).toBe('string');
    expect(notifier.success).toHaveBeenCalledTimes(1);
    expect(router.navigate).toHaveBeenCalledWith(['..', 'j2'], expect.anything());
    c.ngOnDestroy();
  });

  it('reuses the Idempotency-Key when the same reversal is retried after a failure', () => {
    service.reverse.mockReturnValueOnce(throwError(() => new Error('timeout')));
    const c = create();

    c.reverse();
    c.reverse();

    expect(errors.notify).toHaveBeenCalledTimes(1);
    expect(service.reverse).toHaveBeenCalledTimes(2);
    expect(service.reverse.mock.calls[1][2]).toBe(service.reverse.mock.calls[0][2]);
    c.ngOnDestroy();
  });

  it('does nothing when the reason dialog is cancelled', () => {
    confirm.confirmWithReason.mockReturnValue(of(null));
    const c = create();

    c.reverse();

    expect(service.reverse).not.toHaveBeenCalled();
    expect(c.reversing).toBe(false);
    c.ngOnDestroy();
  });
});
