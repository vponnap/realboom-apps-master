import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { build, setupWallet } from '../../../testing/wallet-spec';
import { WalletDepartmentFunding } from './wallet-department-funding';

const HEADS = [
  { userId: 'h1', unitId: 'u1' },
  { userId: 'h2', unitId: 'u2' },
];
const APP = { appCode: 'M', enabled: true, canIssue: true };

describe('WalletDepartmentFunding more behaviour', () => {
  afterEach(() => TestBed.resetTestingModule());

  function create(methods: Record<string, unknown> = {}) {
    const h = setupWallet({ departmentHeads: HEADS, apps: [APP, { ...APP, appCode: 'OFF', enabled: false }], grant: {}, ...methods });
    const c = build(WalletDepartmentFunding);
    c.ngOnInit();
    return { c, h };
  }

  it('loads the heads as unselected rows and preselects the only issuing app', () => {
    const { c } = create();
    expect(c.rows.map((r) => [r.head.userId, r.selected, r.status])).toEqual([['h1', false, 'idle'], ['h2', false, 'idle']]);
    expect(c.appCode).toBe('M');
    expect(c.trackByUnit(0, c.rows[1])).toBe('u2');
    c.ngOnDestroy();
  });

  it('shows a load error', () => {
    const { c } = create({ departmentHeads: throwError(() => new Error('x')) });
    expect(c.errorMessage).toBe('failed');
    expect(c.loading).toBe(false);
    c.ngOnDestroy();
  });

  it('selects all heads, except those already done, and totals exactly', () => {
    const { c } = create();
    c.rows[1].status = 'done';
    c.toggleAll(true);
    expect(c.selected.map((r) => r.head.userId)).toEqual(['h1']);
    c.toggleAll(false);
    expect(c.selected).toEqual([]);
    c.rows.forEach((r) => (r.selected = true));
    c.rows[0].amount = '0.10';
    c.rows[1].amount = '0.20';
    expect(c.total).toEqual({ code: 'INR', value: 0.3 });
    c.ngOnDestroy();
  });

  it('applies the same amount to selected heads only when it is valid', () => {
    const { c } = create();
    c.rows[0].selected = true;
    c.sameAmount = 'abc';
    c.applySameAmount();
    expect(c.rows[0].amount).toBe('');
    c.sameAmount = '5';
    c.applySameAmount();
    expect(c.rows[0].amount).toBe('5.00');
    expect(c.rows[1].amount).toBe('');
    c.ngOnDestroy();
  });

  it('cannot submit until every selected head has an amount, plus an app and a reason', () => {
    const { c } = create();
    expect(c.canSubmit).toBe(false);
    c.rows[0].selected = true;
    c.reason = 'bonus';
    expect(c.canSubmit).toBe(false);
    c.rows[0].amount = '3';
    expect(c.amountValid(c.rows[0])).toBe(true);
    expect(c.canSubmit).toBe(true);
    c.appCode = '';
    expect(c.canSubmit).toBe(false);
    c.submit();
    c.ngOnDestroy();
  });

  it('funds each selected head in turn and reports success', () => {
    const { c, h } = create();
    c.rows.forEach((r) => ((r.selected = true), (r.amount = '2')));
    c.reason = ' bonus ';
    c.submit();
    expect(h.service['grant']).toHaveBeenCalledTimes(2);
    expect(h.service['grant']).toHaveBeenCalledWith({ userId: 'h1', amount: { code: 'INR', value: 2 }, appCode: 'M', reason: 'bonus' }, expect.any(String));
    expect(c.rows.every((r) => r.status === 'done' && !r.selected)).toBe(true);
    expect(c.sending).toBe(false);
    expect(h.notifier.success).toHaveBeenCalled();
    c.ngOnDestroy();
  });

  it('marks a failing head, carries on with the others and reports a partial result', () => {
    const { c, h } = create();
    h.service['grant'].mockImplementation((req: { userId: string }) => (req.userId === 'h1' ? throwError(() => new Error('x')) : of({})));
    c.rows.forEach((r) => ((r.selected = true), (r.amount = '2')));
    c.reason = 'bonus';
    c.submit();
    expect(c.rows[0].status).toBe('failed');
    expect(c.rows[0].error).toBe('failed');
    expect(c.rows[1].status).toBe('done');
    expect(h.notifier.success).toHaveBeenCalledTimes(1);
    c.ngOnDestroy();
  });

  it('reuses the idempotency key when a failed head is retried', () => {
    const { c, h } = create();
    h.service['grant'].mockReturnValueOnce(throwError(() => new Error('x')));
    c.rows[0].selected = true;
    c.rows[0].amount = '2';
    c.reason = 'bonus';
    c.submit();
    c.submit();
    expect(h.service['grant'].mock.calls[0][1]).toBe(h.service['grant'].mock.calls[1][1]);
    c.ngOnDestroy();
  });

  it('sends nothing when the confirmation is declined', () => {
    const { c, h } = create();
    h.confirm.confirm.mockReturnValue(of(false));
    c.rows[0].selected = true;
    c.rows[0].amount = '2';
    c.reason = 'bonus';
    c.submit();
    expect(h.service['grant']).not.toHaveBeenCalled();
    c.ngOnDestroy();
  });
});
