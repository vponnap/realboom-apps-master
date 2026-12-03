import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { CustomerLookup } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { AgentWalletLoad } from './agent-wallet-load';

const CUSTOMER = { userId: 'c-1', displayName: 'Asha', maskedPhone: '******3210', maskedEmail: 'a***@x.io', apps: ['MATRIMONY'] } as CustomerLookup;
const SUMMARY = { available: { code: 'INR', value: 100 }, floatPerApp: [{ appCode: 'FOOD' }, { appCode: 'FOOD' }] };
const JOURNAL = { journalId: 'j', totalAmount: { code: 'INR', value: 5 }, appCode: 'MATRIMONY' };

describe('AgentWalletLoad logic', () => {
  let wallet: Record<string, ReturnType<typeof vi.fn>>;
  let dialogs: { confirm: ReturnType<typeof vi.fn> };
  let notify: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let query: Record<string, string>;

  beforeEach(() => {
    let n = 0;
    query = {};
    wallet = {
      issuingApps: vi.fn(() => of([{ appCode: 'MATRIMONY', granted: true }])),
      summary: vi.fn(() => of(SUMMARY)),
      lookupCustomers: vi.fn(() => of([CUSTOMER])),
      load: vi.fn(() => of(JOURNAL)),
      newIdempotencyKey: vi.fn(() => `key-${++n}`),
    };
    dialogs = { confirm: vi.fn(() => of(true)) };
    notify = { success: vi.fn(), error: vi.fn() };
  });
  afterEach(() => TestBed.resetTestingModule());

  function create(): AgentWalletLoad {
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot()],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouAppDialogService, useValue: dialogs },
        { provide: RouNotificationService, useValue: notify },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } },
      ],
    });
    const c = TestBed.runInInjectionContext(() => new AgentWalletLoad());
    c.ngOnInit();
    return c;
  }

  const fill = (c: AgentWalletLoad, amount = '5') => c.form.patchValue({ amount, appCode: 'MATRIMONY' });

  it('prefills the customer and the app from the customers list', () => {
    query = { customer: 'c-9', app: 'MATRIMONY' };
    const c = create();
    expect(c.selectedCustomer?.userId).toBe('c-9');
    expect(c.selectedCustomer?.apps).toEqual(['MATRIMONY']);
    expect(c.form.controls.appCode.value).toBe('MATRIMONY');
    c.ngOnDestroy();
  });

  it('prefills a customer without an app', () => {
    query = { customer: 'c-9' };
    const c = create();
    expect(c.selectedCustomer?.apps).toEqual([]);
    c.ngOnDestroy();
  });

  it('offers no app (no token or float fallback) when the registry cannot be read', () => {
    wallet['issuingApps'].mockReturnValue(throwError(() => new Error('x')));
    const c = create();
    expect(c.appOptions).toEqual([]);
    expect(c.apps).toEqual([]);
    expect(c.appsState).toBe('failed');
    expect(c.form.controls.appCode.value).toBe('');
    c.ngOnDestroy();
  });

  it('ignores a prefilled app the agent is not granted', () => {
    query = { customer: 'c-9', app: 'FOOD' };
    wallet['issuingApps'].mockReturnValue(of([{ appCode: 'MATRIMONY', granted: true }, { appCode: 'FOOD', granted: false }]));
    const c = create();
    expect(c.apps).toEqual(['MATRIMONY']);
    expect(c.form.controls.appCode.value).toBe('MATRIMONY');
    c.ngOnDestroy();
  });

  it('applies the prefilled app only once the registry has answered', () => {
    query = { customer: 'c-9', app: 'FOOD' };
    const registry = new Subject<{ appCode: string; displayName: string; granted: boolean }[]>();
    wallet['issuingApps'].mockReturnValue(registry);
    const c = create();
    expect(c.form.controls.appCode.value).toBe('');
    expect(c.appsState).toBe('loading');
    registry.next([
      { appCode: 'MATRIMONY', displayName: 'Matrimony', granted: true },
      { appCode: 'FOOD', displayName: 'Food', granted: true },
    ]);
    expect(c.form.controls.appCode.value).toBe('FOOD');
    c.ngOnDestroy();
  });

  it('copes with a failed summary and an empty registry', () => {
    wallet['summary'].mockReturnValue(throwError(() => new Error('x')));
    wallet['issuingApps'].mockReturnValue(of(null));
    const c = create();
    expect(c.summary).toBeNull();
    expect(c.appOptions).toEqual([]);
    expect(c.apps).toEqual([]);
    c.ngOnDestroy();
  });

  it('does not look up a too-short query', () => {
    const c = create();
    c.lookup();
    expect(wallet['lookupCustomers']).not.toHaveBeenCalled();
    expect(c.lookupForm.touched).toBe(true);
    c.ngOnDestroy();
  });

  it('looks up a customer and selects a single match', () => {
    const c = create();
    c.lookupForm.setValue({ query: ' 9876543210 ' });
    c.lookup();
    expect(wallet['lookupCustomers']).toHaveBeenCalledWith('9876543210');
    expect(c.lookupSearched).toBe(true);
    expect(c.selectedCustomer).toEqual(CUSTOMER);
    expect(c.lookupLoading).toBe(false);
    c.clearCustomer();
    expect(c.selectedCustomer).toBeNull();
    c.ngOnDestroy();
  });

  it('keeps several matches for the agent to choose from, and reports a failed lookup', () => {
    wallet['lookupCustomers'].mockReturnValueOnce(of([CUSTOMER, { ...CUSTOMER, userId: 'c-2' }]));
    const c = create();
    c.lookupForm.setValue({ query: '9876543210' });
    c.lookup();
    expect(c.lookupResults).toHaveLength(2);
    expect(c.selectedCustomer).toBeNull();
    wallet['lookupCustomers'].mockReturnValueOnce(throwError(() => ({ status: 500 })));
    c.lookup();
    expect(c.lookupResults).toEqual([]);
    expect(c.lookupErrorKey).toBeTruthy();
    c.ngOnDestroy();
  });

  it('labels a customer by name, then phone, email or id, and shows the contact', () => {
    const c = create();
    expect(c.customerLabel(CUSTOMER)).toBe('Asha');
    expect(c.customerLabel({ ...CUSTOMER, displayName: null })).toBe('******3210');
    expect(c.customerLabel({ ...CUSTOMER, displayName: null, maskedPhone: null })).toBe('a***@x.io');
    expect(c.customerLabel({ ...CUSTOMER, displayName: null, maskedPhone: null, maskedEmail: null })).toBe('c-1');
    expect(c.customerContact(CUSTOMER)).toBe('******3210 · a***@x.io');
    expect(c.customerContact({ ...CUSTOMER, maskedPhone: null, maskedEmail: null })).toBeTruthy();
    c.ngOnDestroy();
  });

  it('warns only for float loads above what is available', () => {
    const c = create();
    c.form.controls.amount.setValue('100.01');
    expect(c.exceedsAvailable).toBe(false);
    c.form.controls.fundingSource.setValue('AGENT_FLOAT');
    expect(c.fromFloat).toBe(true);
    expect(c.exceedsAvailable).toBe(true);
    c.form.controls.amount.setValue('100.00');
    expect(c.exceedsAvailable).toBe(false);
    c.form.controls.amount.setValue('');
    expect(c.exceedsAvailable).toBe(false);
    c.ngOnDestroy();
  });

  it('cannot submit without a customer or while submitting', () => {
    const c = create();
    fill(c);
    expect(c.canSubmit).toBe(false);
    c.submit();
    expect(dialogs.confirm).not.toHaveBeenCalled();
    c.selectCustomer(CUSTOMER);
    expect(c.canSubmit).toBe(true);
    c.submitting = true;
    expect(c.canSubmit).toBe(false);
    c.submit();
    expect(dialogs.confirm).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('confirms with the note in the message, loads, and resets the form and the key', () => {
    const c = create();
    c.selectCustomer(CUSTOMER);
    fill(c);
    c.form.controls.note.setValue(' for diwali ');
    c.submit();
    expect(dialogs.confirm).toHaveBeenCalledTimes(1);
    expect(wallet['load']).toHaveBeenCalledWith(
      { customerUserId: 'c-1', amount: { code: 'INR', value: 5 }, appCode: 'MATRIMONY', fundingSource: 'CASH_FROM_CUSTOMER', note: 'for diwali' }, 'key-1',
    );
    expect(notify.success).toHaveBeenCalled();
    expect(c.lastJournal).toBe(JOURNAL);
    expect(c.selectedCustomer).toBeNull();
    expect(c.form.controls.amount.value).toBe('');
    expect(c.form.controls.appCode.value).toBe('MATRIMONY');
    expect(wallet['summary']).toHaveBeenCalledTimes(2);
    c.selectCustomer(CUSTOMER);
    fill(c);
    c.submit();
    expect(wallet['load'].mock.calls[1][1]).toBe('key-2');
    c.ngOnDestroy();
  });

  it('uses the float message for a float load and does nothing if the dialog is declined', () => {
    const c = create();
    c.selectCustomer(CUSTOMER);
    fill(c);
    c.form.controls.fundingSource.setValue('AGENT_FLOAT');
    dialogs.confirm.mockReturnValueOnce(of(false));
    c.submit();
    expect(wallet['load']).not.toHaveBeenCalled();
    c.submit();
    expect(wallet['load']).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('reuses the key when the same request is retried after a failure', () => {
    const c = create();
    c.selectCustomer(CUSTOMER);
    fill(c);
    wallet['load'].mockReturnValueOnce(throwError(() => ({ status: 500 })));
    c.submit();
    expect(c.errorKey).toBeTruthy();
    expect(notify.error).toHaveBeenCalled();
    expect(c.submitting).toBe(false);
    c.submit();
    expect(wallet['load'].mock.calls[0][1]).toBe(wallet['load'].mock.calls[1][1]);
    c.ngOnDestroy();
  });

  it('ignores a failed summary refresh after loading', () => {
    const c = create();
    c.selectCustomer(CUSTOMER);
    fill(c);
    wallet['summary'].mockReturnValue(throwError(() => new Error('x')));
    c.submit();
    expect(notify.success).toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('picks the app shared with the customer when the agent has several', () => {
    wallet['issuingApps'].mockReturnValue(of([{ appCode: 'MATRIMONY', granted: true }, { appCode: 'FOOD', granted: true }]));
    const c = create();
    expect(c.form.controls.appCode.value).toBe('');
    c.selectCustomer(CUSTOMER);
    expect(c.form.controls.appCode.value).toBe('MATRIMONY');
    c.ngOnDestroy();
  });
});
