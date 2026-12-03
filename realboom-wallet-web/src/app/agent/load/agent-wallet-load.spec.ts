import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService, RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { Subject, of, throwError } from 'rxjs';
import { AGENT_WALLET_PRIVILEGES } from '../agent-wallet.constants';
import { AgentLoadRequest, AgentSummary, CustomerLookup, JournalView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { WalletAmountPipe } from '../wallet-amount.pipe';
import { WalletCurrencyPipe, WalletMoneyPipe } from '../../shared/ui/money.pipes';
import { offeredValues } from '../../shared/testing/searchable-select.testing';
import { AgentWalletLoad } from './agent-wallet-load';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';

const SUMMARY: AgentSummary = {
  userId: 'agent-1',
  floatAccountId: 'fa-1',
  floatBalance: { code: 'INR', value: 10000.1 },
  creditLimit: { code: 'INR', value: 5000 },
  available: { code: 'INR', value: 15000.1 },
  earningsAccountId: 'ea-1',
  earningsBalance: { code: 'INR', value: 0.3 },
  status: 'ACTIVE',
  floatPerApp: [],
  earningsPerApp: [],
};

const CUSTOMER: CustomerLookup = {
  userId: 'c-1',
  displayName: 'Asha',
  maskedPhone: '******3210',
  maskedEmail: null,
  apps: ['MATRIMONY'],
};

const JOURNAL = { journalId: 'j-1', totalAmount: { code: 'INR', value: 500 }, appCode: 'MATRIMONY' } as JournalView;

const REQUEST: AgentLoadRequest = { customerUserId: 'c-1', amount: { code: 'INR', value: 500 }, appCode: 'MATRIMONY', fundingSource: 'CASH_FROM_CUSTOMER' };

/** Stand-in for RouPrivilegeAccessService (what `*rouHasPrivilege` asks): grants exactly {@code granted}. */
function privilegeAccess(granted: readonly string[]) {
  return {
    changes$: new Subject<void>(),
    can: (codes: string | readonly string[] | null | undefined): boolean => {
      const wanted = typeof codes === 'string' ? [codes] : [...(codes ?? [])];
      return wanted.length === 0 || wanted.some((code) => granted.includes(code));
    },
  };
}

const httpError = (status: number, body: unknown) => new HttpErrorResponse({ status, error: body });

describe('AgentWalletLoad', () => {
  let fixture: ComponentFixture<AgentWalletLoad>;
  let component: AgentWalletLoad;
  let keyCounter: number;
  let wallet: {
    summary: Mock;
    issuingApps: Mock;
    lookupCustomers: Mock;
    load: Mock;
    newIdempotencyKey: Mock;
  };
  let dialogs: { confirm: Mock };
  let notify: { success: Mock; error: Mock };

  const page = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const loadKeys = (): unknown[] => wallet.load.mock.calls.map((call) => call[1]);

  async function setup(granted: readonly string[]): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        ReactiveFormsModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletLoad, WalletAmountPipe, WalletMoneyPipe, WalletCurrencyPipe, ScreenHelp],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouPrivilegeAccessService, useValue: privilegeAccess(granted) },
        { provide: RouAppDialogService, useValue: dialogs },
        { provide: RouNotificationService, useValue: notify },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AgentWalletLoad);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    keyCounter = 0;
    wallet = {
      summary: vi.fn(() => of(SUMMARY)),
      issuingApps: vi.fn(() => of([{ appCode: 'MATRIMONY', displayName: 'Matrimony', granted: true }, { appCode: 'FOOD', displayName: 'Food', granted: false }])),
      lookupCustomers: vi.fn(() => of([] as CustomerLookup[])),
      load: vi.fn(() => of(JOURNAL)),
      newIdempotencyKey: vi.fn(() => `key-${++keyCounter}`),
    };
    dialogs = { confirm: vi.fn(() => of(true)) };
    notify = { success: vi.fn(), error: vi.fn() };
  });

  describe('privileges', () => {
    it(`hides the submit button without ${AGENT_WALLET_PRIVILEGES.load}`, async () => {
      await setup([AGENT_WALLET_PRIVILEGES.lookup]);

      expect(page().querySelector('button.load-submit')).toBeNull();
    });

    it(`shows the submit button with ${AGENT_WALLET_PRIVILEGES.load}`, async () => {
      await setup(['WALLET_AGENT_LOAD_CREATE']);

      expect(page().querySelector('button.load-submit')).not.toBeNull();
    });

    it(`shows the customer search only with ${AGENT_WALLET_PRIVILEGES.lookup}`, async () => {
      await setup([AGENT_WALLET_PRIVILEGES.load]);

      expect(page().querySelector('.lookup-row button[type="submit"]')).toBeNull();
    });
  });

  describe('idempotency key', () => {
    beforeEach(async () => setup([AGENT_WALLET_PRIVILEGES.load, AGENT_WALLET_PRIVILEGES.lookup]));

    it('reuses the same key when the same request is retried after a failure', () => {
      wallet.load.mockReturnValueOnce(throwError(() => httpError(0, null))).mockReturnValueOnce(of(JOURNAL));

      component.send(REQUEST);
      component.send({ ...REQUEST });

      expect(wallet.load).toHaveBeenCalledTimes(2);
      expect(wallet.newIdempotencyKey).toHaveBeenCalledTimes(1);
      expect(loadKeys()).toEqual(['key-1', 'key-1']);
    });

    it('generates a new key when the request changes after a failure', () => {
      wallet.load.mockReturnValueOnce(throwError(() => httpError(0, null)));

      component.send(REQUEST);
      component.send({ ...REQUEST, amount: { code: 'INR', value: 600 } });
      component.send({ ...REQUEST, amount: { code: 'INR', value: 600 }, note: 'cash' });

      expect(loadKeys()).toEqual(['key-1', 'key-2', 'key-3']);
    });

    it('starts a new key after a successful load, even for an identical request', () => {
      component.send(REQUEST);
      component.send(REQUEST);

      expect(loadKeys()).toEqual(['key-1', 'key-2']);
    });
  });

  describe('error messages', () => {
    beforeEach(async () => {
      await setup([AGENT_WALLET_PRIVILEGES.load]);
      const translate = TestBed.inject(TranslateService);
      translate.setTranslation('en', {
        agentWallet: {
          errors: {
            INSUFFICIENT_BALANCE: 'Not enough float to load this amount',
            GENERIC: 'Something went wrong',
          },
        },
      });
      translate.use('en');
    });

    it('shows the translated message for INSUFFICIENT_BALANCE', () => {
      wallet.load.mockReturnValueOnce(throwError(() => httpError(422, { success: false, errorCode: 'INSUFFICIENT_BALANCE' })));

      component.send(REQUEST);
      fixture.detectChanges();

      expect(component.errorKey).toBe('agentWallet.errors.INSUFFICIENT_BALANCE');
      expect(notify.error).toHaveBeenCalledWith('Not enough float to load this amount');
      expect(page().textContent).toContain('Not enough float to load this amount');
      expect(component.submitting).toBe(false);
    });

    it('falls back to the generic message for an unknown error code', () => {
      wallet.load.mockReturnValueOnce(throwError(() => httpError(400, { success: false, errorCode: 'SOMETHING_NEW' })));

      component.send(REQUEST);
      fixture.detectChanges();

      expect(component.errorKey).toBe('agentWallet.errors.GENERIC');
      expect(notify.error).toHaveBeenCalledWith('Something went wrong');
      expect(page().textContent).toContain('Something went wrong');
    });
  });

  describe('submitting', () => {
    beforeEach(async () => setup([AGENT_WALLET_PRIVILEGES.load, AGENT_WALLET_PRIVILEGES.lookup]));

    it('selects the only lookup result and preselects the only granted app', () => {
      wallet.lookupCustomers.mockReturnValueOnce(of([CUSTOMER]));
      component.lookupForm.controls.query.setValue(' 9876543210 ');

      component.lookup();

      expect(wallet.lookupCustomers).toHaveBeenCalledWith('9876543210');
      expect(component.selectedCustomer).toEqual(CUSTOMER);
      expect(component.form.controls.appCode.value).toBe('MATRIMONY');
    });

    it('confirms, then loads the normalized amount and resets the form on success', () => {
      component.selectCustomer(CUSTOMER);
      component.form.controls.amount.setValue('500');
      fixture.detectChanges();

      expect(component.canSubmit).toBe(true);
      expect((page().querySelector('button.load-submit') as HTMLButtonElement).disabled).toBe(false);

      component.submit();

      expect(dialogs.confirm).toHaveBeenCalledTimes(1);
      expect(wallet.load).toHaveBeenCalledWith(REQUEST, 'key-1');
      expect(notify.success).toHaveBeenCalled();
      expect(component.lastJournal).toEqual(JOURNAL);
      expect(component.selectedCustomer).toBeNull();
      expect(component.form.controls.amount.value).toBe('');
    });

    it('defaults to cash received from the customer, which needs no float', () => {
      expect(component.form.controls.fundingSource.value).toBe('CASH_FROM_CUSTOMER');
      expect(component.fromFloat).toBe(false);
      component.selectCustomer(CUSTOMER);
      component.form.controls.amount.setValue('999999');
      expect(component.exceedsAvailable).toBe(false);
    });

    it('sends the chosen funding source and only warns about float when paying from float', () => {
      component.selectCustomer(CUSTOMER);
      component.form.controls.amount.setValue('500');
      component.form.controls.fundingSource.setValue('AGENT_FLOAT');

      component.submit();

      expect(wallet.load).toHaveBeenCalledWith({ ...REQUEST, fundingSource: 'AGENT_FLOAT' }, 'key-1');
      expect(component.fromFloat).toBe(true);
    });

    it('does not reuse an idempotency key when only the funding source changes', () => {
      component.send(REQUEST);
      component.send({ ...REQUEST, fundingSource: 'AGENT_FLOAT' });
      expect(wallet.load.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-2']);
    });

    it('does not load when the confirmation is cancelled', () => {
      dialogs.confirm.mockReturnValueOnce(of(false));
      component.selectCustomer(CUSTOMER);
      component.form.controls.amount.setValue('500');

      component.submit();

      expect(wallet.load).not.toHaveBeenCalled();
    });

    it('does not submit an invalid amount', () => {
      component.selectCustomer(CUSTOMER);
      component.form.controls.amount.setValue('0.001');

      component.submit();

      expect(component.canSubmit).toBe(false);
      expect(dialogs.confirm).not.toHaveBeenCalled();
    });

    it('warns when the amount exceeds what is available, compared exactly', () => {
      component.form.controls.fundingSource.setValue('AGENT_FLOAT');
      component.form.controls.amount.setValue('15000.10');
      expect(component.exceedsAvailable).toBe(false);

      component.form.controls.amount.setValue('15000.11');
      expect(component.exceedsAvailable).toBe(true);
    });
  });

  describe('app list', () => {
    const appOptionValues = (): string[] => offeredValues(fixture, 'rou-searchable-select') as string[];

    it('lists only the registered apps granted to the agent; ungranted ones are not listed at all', async () => {
      await setup([AGENT_WALLET_PRIVILEGES.load]);

      expect(component.appOptions.map((a) => a.appCode)).toEqual(['MATRIMONY']);
      expect(component.apps).toEqual(['MATRIMONY']);
      expect(appOptionValues()).toEqual(['MATRIMONY']);
      expect(JSON.stringify(offeredValues(fixture, 'rou-searchable-select'))).not.toContain('FOOD');
      expect(component.form.controls.appCode.value).toBe('MATRIMONY');
      expect(page().querySelector('.no-apps')).toBeNull();
    });

    it('shows the empty state and offers nothing when no registered app is granted', async () => {
      wallet.issuingApps.mockReturnValue(of([{ appCode: 'FOOD', displayName: 'Food', granted: false }]));
      await setup([AGENT_WALLET_PRIVILEGES.load]);

      expect(appOptionValues()).toEqual([]);
      expect(component.appsState).toBe('loaded');
      const empty = page().querySelector('.no-apps')?.textContent ?? '';
      expect(empty).toContain('agentWallet.load.details.noApps');
      expect(empty).toContain('agentWallet.load.details.noAppsHint');
      expect(page().querySelector('.apps-failed')).toBeNull();
    });

    it('never falls back to the token apps when the registry cannot be read, and says so', async () => {
      wallet.issuingApps.mockReturnValue(throwError(() => httpError(503, {})));
      await setup([AGENT_WALLET_PRIVILEGES.load]);

      expect(appOptionValues()).toEqual([]);
      expect(component.appsState).toBe('failed');
      expect(page().querySelector('.apps-failed')?.textContent).toContain('agentWallet.load.details.appsLoadFailed');
      expect(page().querySelector('.no-apps')).toBeNull();
    });

    it('shows no empty state while the registry is still loading', async () => {
      wallet.issuingApps.mockReturnValue(new Subject());
      await setup([AGENT_WALLET_PRIVILEGES.load]);

      expect(component.appsState).toBe('loading');
      expect(page().querySelector('.no-apps')).toBeNull();
      expect(page().querySelector('.apps-failed')).toBeNull();
    });

    it('keeps the app required', async () => {
      wallet.issuingApps.mockReturnValue(of([]));
      await setup([AGENT_WALLET_PRIVILEGES.load]);
      component.form.controls.appCode.markAsTouched();
      fixture.detectChanges();

      expect(component.form.controls.appCode.hasError('required')).toBe(true);
      expect(page().textContent).toContain('agentWallet.load.details.appRequired');
    });
  });
});
