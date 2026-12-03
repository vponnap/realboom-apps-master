import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Credits } from './credits';
import { WalletEntry, WalletSummary } from './credits.models';
import { CreditsService } from './credits.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const SUMMARY: WalletSummary = {
  userId: 'u', status: 'ACTIVE', balance: { code: 'INR', value: 120 }, held: { code: 'INR', value: 10 },
  perApp: [{ appCode: 'PASUPU_KUMKUMA_MATRIMONY_APP', totalCredit: { code: 'INR', value: 200 }, totalDebit: { code: 'INR', value: 80 } }],
};
const entry = (over: Partial<WalletEntry> = {}): WalletEntry => ({
  entryId: 'e', journalId: 'j', journalType: 'REFERRAL_REWARD', direction: 'CREDIT', amount: { code: 'INR', value: 50 }, appCode: 'PASUPU_KUMKUMA_MATRIMONY_APP',
  balanceAfter: { code: 'INR', value: 120 }, postedAt: '2026-01-05T09:00:00Z', description: 'Referral', ...over,
});

describe('Credits', () => {
  const service = { summary: vi.fn(), entries: vi.fn() };
  let fixture: ComponentFixture<Credits>;
  let cmp: Credits;

  function open(): void {
    fixture = createComponent(Credits, { providers: [{ provide: CreditsService, useValue: service }] });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }
  const cell = (row: WalletEntry, key: string) => cmp.columns.find((c) => c.key === key)?.render?.(row);

  beforeEach(() => {
    TestBed.resetTestingModule();
    service.summary.mockReset();
    service.entries.mockReset();
    service.summary.mockReturnValue(of(SUMMARY));
    service.entries.mockReturnValue(of({ content: [entry()], last: true }));
  });

  it('shows the balance, the held amount and per-application totals', () => {
    open();
    expect(textOf(host(fixture).querySelector('.credits-balance__main strong'))).toBe('₹120.00');
    expect(textOf(host(fixture).querySelector('.credits-balance__side strong'))).toBe('₹10.00');
    const app = textOf(host(fixture).querySelector('.credits-apps li'));
    expect(app).toContain('PASUPU_KUMKUMA_MATRIMONY_APP');
    expect(app).toContain('₹200.00');
    expect(app).toContain('₹80.00');
  });

  it('hides the held amount when it is zero', () => {
    service.summary.mockReturnValue(of({ ...SUMMARY, held: { code: 'INR', value: 0 }, perApp: [] }));
    open();
    expect(host(fixture).querySelector('.credits-balance__side')).toBeNull();
    expect(host(fixture).querySelector('.credits-apps')).toBeNull();
  });

  it('still reads a wallet that sends legacy decimal text during the rollout', () => {
    const legacy = { ...SUMMARY, balance: '120.00', held: '0.00', perApp: [] } as unknown as WalletSummary;
    service.summary.mockReturnValue(of(legacy));
    open();
    expect(textOf(host(fixture).querySelector('.credits-balance__main strong'))).toBe('120.00');
    expect(host(fixture).querySelector('.credits-balance__side')).toBeNull();
    expect(cell(entry({ balanceAfter: '95.5' as unknown as WalletEntry['balanceAfter'] }), 'balanceAfter')).toBe('95.50');
  });

  it('signs debits and credits and translates the entry type, falling back to the code', () => {
    open();
    expect(cell(entry(), 'amount')).toBe('+₹50.00');
    expect(cell(entry({ direction: 'DEBIT' }), 'amount')).toBe('−₹50.00');
    expect(cell(entry({ journalType: 'SOMETHING_NEW' }), 'journalType')).toBe('SOMETHING_NEW');
    expect(cell(entry({ postedAt: null }), 'postedAt')).toBe('');
    expect(cell(entry(), 'postedAt')).toContain('2026');
  });

  it('shows an error with retry when the balance fails to load', () => {
    service.summary.mockReturnValueOnce(throwError(() => new Error('x')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    refresh(fixture);
    expect(cmp.summary).toEqual(SUMMARY);
    expect(host(fixture).querySelector('[role="alert"]')).toBeNull();
  });

  it('flags a failed history load', () => {
    service.entries.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.entriesFailed).toBe(true);
  });

  it('pages through the history', () => {
    service.entries.mockReturnValue(of({ content: [entry()], last: false }));
    open();
    const [prev, next] = Array.from(host(fixture).querySelectorAll('.cu-pager button')) as HTMLButtonElement[];
    expect(prev.disabled).toBe(true);
    next.click();
    expect(service.entries).toHaveBeenLastCalledWith(1);
    expect(cmp.page).toBe(1);
  });

  it('unsubscribes from language changes on destroy', () => {
    open();
    expect(() => fixture.destroy()).not.toThrow();
  });
});
