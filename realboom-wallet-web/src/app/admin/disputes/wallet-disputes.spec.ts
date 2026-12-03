import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletDisputes } from './wallet-disputes';

const DISPUTE = { id: 'd1', journalId: 'j1', subjectUserId: 'u1', amount: { code: 'INR', value: 50 }, reason: 'why', status: 'OPEN', outcome: null, outcomeNote: null, raisedBy: 'a1', raisedAt: '2026-10-01T00:00:00Z', resolvedBy: null, resolvedAt: null, resolutionJournalId: null };
const APPS = [{ appCode: 'MATRIMONY', displayName: 'Matrimony', enabled: true, canIssue: true, canConsume: true, version: 1 }];

describe('WalletDisputes', () => {
  let can: boolean;
  let confirmed: boolean;
  let service: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    can = true;
    confirmed = true;
    service = {
      disputes: vi.fn(() => of([DISPUTE])),
      apps: vi.fn(() => of(APPS)),
      raiseDispute: vi.fn(() => of(DISPUTE)),
      resolveDispute: vi.fn(() => of(DISPUTE)),
    };
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: vi.fn(() => 'failed'), notify: vi.fn() } },
        { provide: RouNotificationService, useValue: { success: vi.fn() } },
        { provide: ConfirmDialogService, useValue: { confirm: vi.fn(() => of(confirmed)) } },
        { provide: RouPrivilegeAccessService, useValue: { can: () => can } },
      ],
    });
  });

  function create(): WalletDisputes {
    const c = TestBed.runInInjectionContext(() => new WalletDisputes());
    c.ngOnInit();
    return c;
  }

  it('loads the open disputes and the apps', () => {
    const c = create();
    expect(service['disputes']).toHaveBeenCalledWith('OPEN');
    expect(c.disputes).toHaveLength(1);
    expect(c.apps).toHaveLength(1);
    c.ngOnDestroy();
  });

  it('needs a posting or a person, and a reason, to raise', () => {
    const c = create();
    c.reason = 'x';
    expect(c.canRaiseNow).toBe(false);
    c.subjectUserId = 'u9';
    expect(c.canRaiseNow).toBe(true);
    c.amount = '1.234';
    expect(c.canRaiseNow).toBe(false);
    c.ngOnDestroy();
  });

  it('raises with one key per unchanged request and clears the form', () => {
    const c = create();
    c.subjectUserId = 'u9';
    c.reason = 'lost';
    c.raise();
    const [body, key] = service['raiseDispute'].mock.calls[0];
    expect(body).toEqual({ journalId: '', subjectUserId: 'u9', amount: null, reason: 'lost' });
    expect(key).toBeTruthy();
    expect(c.reason).toBe('');
    c.ngOnDestroy();
  });

  it('asks what each outcome needs before it can be sent', () => {
    const c = create();
    c.startResolve(c.disputes[0]);
    expect(c.canResolveNow).toBe(false);
    c.note = 'ok';
    expect(c.canResolveNow).toBe(true);
    c.outcome = 'WRITTEN_OFF';
    expect(c.canResolveNow).toBe(true);
    c.writeOffApp = '';
    expect(c.canResolveNow).toBe(false);
    c.writeOffApp = 'MATRIMONY';
    c.writeOffAmount = '0';
    expect(c.canResolveNow).toBe(false);
    c.ngOnDestroy();
  });

  it('rejects without a confirmation and asks before moving money', () => {
    const c = create();
    c.startResolve(c.disputes[0]);
    c.note = 'not valid';
    c.resolve();
    expect(service['resolveDispute']).toHaveBeenCalledWith('d1', { outcome: 'REJECTED', note: 'not valid', appCode: '', amount: null });

    service['resolveDispute'].mockClear();
    confirmed = false;
    c.startResolve(c.disputes[0]);
    c.note = 'reverse it';
    c.outcome = 'REVERSED';
    c.resolve();
    expect(service['resolveDispute']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });
});
