import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouNotificationService, RouPrivilegeAccessService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ConfirmDialogService } from '../../shared/services/confirm-dialog.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletPeriodCloseScreen } from './wallet-period-close';
import { latestClosableDay } from './wallet-period-close.helpers';

const CLOSE = { id: 'c1', periodEnd: '2026-09-30', closedBy: 'u1', closedAt: '2026-10-01T01:00:00Z', note: null, summary: [] };

describe('latestClosableDay', () => {
  it('is yesterday in UTC', () => {
    expect(latestClosableDay(new Date('2026-10-17T00:30:00Z'))).toBe('2026-10-16');
    expect(latestClosableDay(new Date('2026-03-01T23:59:00Z'))).toBe('2026-02-28');
  });
});

describe('WalletPeriodCloseScreen', () => {
  let can: boolean;
  let confirmed: boolean;
  let service: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    can = true;
    confirmed = true;
    service = { periodCloses: vi.fn(() => of([CLOSE])), closePeriod: vi.fn(() => of(CLOSE)) };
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

  function create(): WalletPeriodCloseScreen {
    const c = TestBed.runInInjectionContext(() => new WalletPeriodCloseScreen());
    c.ngOnInit();
    return c;
  }

  it('lists the closes and proposes yesterday', () => {
    const c = create();
    expect(c.closes).toHaveLength(1);
    expect(c.periodEnd).toBe(c.maxDay);
    c.ngOnDestroy();
  });

  it('refuses a day that is not over or a missing privilege', () => {
    const c = create();
    c.periodEnd = '2999-01-01';
    expect(c.canSubmit).toBe(false);
    c.periodEnd = c.maxDay;
    expect(c.canSubmit).toBe(true);
    can = false;
    const noRights = create();
    expect(noRights.canSubmit).toBe(false);
    c.ngOnDestroy();
    noRights.ngOnDestroy();
  });

  it('closes after confirmation and reloads', () => {
    const c = create();
    c.note = ' month end ';
    c.submit();
    expect(service['closePeriod']).toHaveBeenCalledWith({ periodEnd: c.maxDay, note: 'month end' });
    expect(service['periodCloses']).toHaveBeenCalledTimes(2);
    c.ngOnDestroy();
  });

  it('does nothing when the confirmation is declined', () => {
    confirmed = false;
    const c = create();
    c.submit();
    expect(service['closePeriod']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });
});
