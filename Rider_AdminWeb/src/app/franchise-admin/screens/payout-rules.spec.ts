import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { buttonsLabelled, configureScreen, franchiseDirectoryStub, pageOf, scope, texts } from '../../../testing/franchise-admin.testing';
import { FranchiseDirectory } from '../components/franchise-directory.service';
import { PayoutRuleRow } from '../franchise-admin.models';
import { PayoutRulesScreen } from './payout-rules';

const service = { listPayoutRules: vi.fn(), createPayoutRule: vi.fn(), updatePayoutRule: vi.fn() };
const notifier = { success: vi.fn(), error: vi.fn() };

const rule = (over: Partial<PayoutRuleRow> = {}): PayoutRuleRow => ({
  id: 'rule-1',
  scope: scope('PLATFORM'),
  minimumAmount: { code: 'INR', value: 100 },
  fee: { feeType: 'PERCENTAGE', fixedAmount: null, percentageBp: 200, percentageBase: 'PAYOUT_AMOUNT', minAmount: null, maxAmount: null, gstTreatment: 'EXCLUSIVE', gstRateBp: 1800 },
  ruleVersion: 1,
  effectiveFrom: '2026-01-01',
  effectiveTo: null,
  version: 1,
  ...over,
});

async function create(privileges = ['PAYOUT_RULE_CREATE', 'PAYOUT_RULE_UPDATE']) {
  await configureScreen(PayoutRulesScreen, service, privileges, notifier);
  const fixture = TestBed.createComponent(PayoutRulesScreen);
  const screen = fixture.componentInstance;
  screen.today.set('2026-10-31');
  fixture.detectChanges();
  return { fixture, screen, el: fixture.nativeElement as HTMLElement };
}

describe('PayoutRulesScreen', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    service.listPayoutRules.mockReturnValue(of(pageOf([rule(), rule({ id: 'rule-2', fee: null, effectiveFrom: '2026-12-01' })])));
    service.createPayoutRule.mockReturnValue(of(rule()));
    service.updatePayoutRule.mockReturnValue(of(rule()));
  });

  it('lists the smallest payout and the fee of each rule', async () => {
    const { el } = await create();
    expect(texts(el, 'tbody tr td:nth-child(2)')[0]).toContain('100.00');
    expect(texts(el, 'tbody tr td:nth-child(3)')[0]).toContain('2%');
    // A rule that takes no fee says so instead of leaving the cell blank; a rule with a fee does not carry the label.
    expect(texts(el, 'tbody tr td:nth-child(3)')[1]).toContain('adminFranchise.payoutRules.noFee');
    expect(el.querySelectorAll('[data-testid="no-payout-fee"]')).toHaveLength(1);
    expect(texts(el, 'tbody tr td:nth-child(3)')[0]).not.toContain('adminFranchise.payoutRules.noFee');
  });

  it('shows the rule of a franchise by the franchise code, not by its id, and falls back to the id when the franchise is not known', async () => {
    service.listPayoutRules.mockReturnValue(of(pageOf([
      rule({ id: 'a', scope: scope('FRANCHISE', { franchiseId: 'uuid-1' }) }),
      rule({ id: 'b', scope: scope('FRANCHISE', { franchiseId: 'uuid-unknown' }) }),
    ])));
    await configureScreen(PayoutRulesScreen, service, [], notifier,
      [{ provide: FranchiseDirectory, useValue: franchiseDirectoryStub([{ unitId: 'uuid-1', code: 'RBM-00002', label: 'RBM-00002' }]) }]);
    const fixture = TestBed.createComponent(PayoutRulesScreen);
    fixture.detectChanges();

    const cells = texts(fixture.nativeElement as HTMLElement, 'tbody tr td:nth-child(1)');
    expect(cells[0]).toContain('RBM-00002');
    expect(cells[0]).not.toContain('uuid-1');
    expect(cells[1]).toContain('uuid-unknown');
  });

  it('shows a fixed fee as an amount', async () => {
    service.listPayoutRules.mockReturnValue(of(pageOf([rule({ fee: { ...rule().fee!, feeType: 'FIXED', fixedAmount: { code: 'INR', value: 7 }, percentageBp: null, gstTreatment: 'NOT_APPLICABLE', gstRateBp: null } })])));
    const { el } = await create();
    expect(texts(el, 'tbody tr td:nth-child(3)')[0]).toContain('7.00');
  });

  it('shows add, edit, close and new version only with the privileges', async () => {
    const full = await create();
    expect(buttonsLabelled(full.el, 'adminFranchise.payoutRules.add')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminShared.buttons.edit')).toHaveLength(1);
    expect(buttonsLabelled(full.el, 'adminFranchise.close.action')).toHaveLength(1);
    TestBed.resetTestingModule();
    const none = await create([]);
    expect(buttonsLabelled(none.el, 'adminFranchise.payoutRules.add')).toHaveLength(0);
    expect(buttonsLabelled(none.el, 'adminShared.buttons.edit')).toHaveLength(0);
  });

  it('needs a minimum, a fee or both', async () => {
    const { screen, fixture } = await create();
    screen.openCreate();
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    screen.submit();
    fixture.detectChanges();
    expect(screen.form.errors).toEqual({ minimumOrFee: true });
    expect(service.createPayoutRule).not.toHaveBeenCalled();
  });

  it('creates a rule with only a minimum', async () => {
    const { screen } = await create();
    screen.openCreate();
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    screen.form.patchValue({ minimumAmount: '100', currency: 'inr' });
    screen.submit();
    expect(service.createPayoutRule).toHaveBeenCalledWith({
      scopeLevel: 'PLATFORM', effectiveFrom: '2026-11-01', minimumAmount: { code: 'INR', value: 100 },
    });
  });

  it('turns the fee on and checks it, with a percentage that can only be of the payout amount', async () => {
    const { screen, fixture } = await create();
    screen.openCreate();
    screen.period.patchValue({ effectiveFrom: '2026-11-01' });
    expect(screen.fee.disabled).toBe(true);
    screen.form.controls.hasFee.setValue(true);
    fixture.detectChanges();
    expect(screen.fee.enabled).toBe(true);
    screen.submit();
    expect(screen.fee.errors).toEqual({ fixedAmount: true });
    expect(service.createPayoutRule).not.toHaveBeenCalled();
    screen.fee.patchValue({ feeType: 'PERCENTAGE', percentageBp: 150, gstTreatment: 'INCLUSIVE' });
    screen.submit();
    expect(service.createPayoutRule).toHaveBeenCalledWith(expect.objectContaining({
      fee: { feeType: 'PERCENTAGE', percentageBp: 150, percentageBase: 'PAYOUT_AMOUNT', gstTreatment: 'INCLUSIVE' },
    }));
    screen.form.controls.hasFee.setValue(false);
    expect(screen.fee.disabled).toBe(true);
  });

  it('edits a rule that has not started and reads its fee back', async () => {
    const { screen } = await create();
    screen.openEdit(rule({ effectiveFrom: '2026-12-01', version: 4 }));
    expect(screen.form.controls.hasFee.value).toBe(true);
    expect(screen.fee.controls.percentageBp.value).toBe(200);
    screen.submit();
    expect(service.updatePayoutRule).toHaveBeenCalledWith('rule-1', expect.objectContaining({
      version: 4, minimumAmount: { code: 'INR', value: 100 }, fee: expect.objectContaining({ percentageBp: 200, gstRateBp: 1800 }),
    }));
    expect(service.updatePayoutRule.mock.calls[0][1].currency).toBe('INR');
  });

  it('reads the rule currency back from its amounts and sends the amounts in it', async () => {
    const { screen } = await create();
    screen.openEdit(rule({ minimumAmount: { code: 'USD', value: 50 }, fee: null, effectiveFrom: '2026-12-01' }));
    expect(screen.form.controls.currency.value).toBe('USD');
    expect(screen.form.controls.minimumAmount.value).toBe('50');
    screen.submit();
    expect(service.updatePayoutRule).toHaveBeenCalledWith('rule-1', expect.objectContaining({ minimumAmount: { code: 'USD', value: 50 } }));
  });

  it('keeps the currency of a percentage-only rule, which has no amount to carry it', async () => {
    const { screen } = await create();
    screen.openEdit(rule({ currency: 'AED', minimumAmount: null, effectiveFrom: '2026-12-01' }));
    expect(screen.form.controls.currency.value).toBe('AED');
    screen.submit();
    expect(service.updatePayoutRule.mock.calls[0][1].currency).toBe('AED');
  });

  it('opens a rule without a fee with the fee off', async () => {
    const { screen } = await create();
    screen.openEdit(rule({ fee: null, effectiveFrom: '2026-12-01' }));
    expect(screen.form.controls.hasFee.value).toBe(false);
    screen.submit();
    expect(service.updatePayoutRule).toHaveBeenCalledWith('rule-1', expect.not.objectContaining({ fee: expect.anything() }));
  });

  it('closes a rule in force with its fee unchanged', async () => {
    const { screen } = await create();
    screen.openClose(rule());
    screen.closeDay.setValue('2026-11-30');
    screen.confirmClose();
    expect(service.updatePayoutRule).toHaveBeenCalledWith('rule-1', expect.objectContaining({
      effectiveTo: '2026-11-30', version: 1, fee: expect.objectContaining({ feeType: 'PERCENTAGE' }),
    }));
  });

  it('starts blank again after a rule was opened', async () => {
    const { screen } = await create();
    screen.openNewVersion(rule());
    expect(screen.form.controls.hasFee.value).toBe(true);
    screen.openCreate();
    expect(screen.form.controls.hasFee.value).toBe(false);
    expect(screen.form.controls.minimumAmount.value).toBe('');
    expect(screen.fee.controls.percentageBase.value).toBe('PAYOUT_AMOUNT');
  });
});
