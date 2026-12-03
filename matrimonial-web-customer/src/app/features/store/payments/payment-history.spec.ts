import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh } from '../../../testing/component-test.utils';
import { PaymentTransaction } from '../store.models';
import { StoreService } from '../store.service';
import { PaymentHistory } from './payment-history';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const payment = (id: string, over: Partial<PaymentTransaction> = {}): PaymentTransaction => ({
  id, type: 'SUBSCRIPTION', productName: `Gold ${id}`, amount: { code: 'INR', value: 1999 }, status: 'SUCCEEDED', gatewayType: 'RAZORPAY',
  createdAt: '2026-02-03T10:00:00Z', ...over,
});

describe('PaymentHistory', () => {
  const store = { payments: vi.fn() };
  let fixture: ComponentFixture<PaymentHistory>;
  let cmp: PaymentHistory;

  function open(): void {
    fixture = createComponent(PaymentHistory, { providers: [{ provide: StoreService, useValue: store }] });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }
  const cell = (row: PaymentTransaction, key: string) => cmp.columns.find((c) => c.key === key)?.render?.(row);

  beforeEach(() => {
    TestBed.resetTestingModule();
    store.payments.mockReset();
    store.payments.mockReturnValue(of({ content: [payment('1')], last: true, totalElements: 1 }));
  });

  it('builds translated columns whose cells format date, money and status', () => {
    open();
    expect(cmp.columns.map((c) => c.label)).toEqual(['Date', 'Item', 'Amount', 'Status']);
    const row = payment('1');
    expect(cell(row, 'createdAt')).toContain('2026');
    expect(cell(row, 'amount')).toBe('₹1,999.00');
    expect(cell(row, 'status')).toBe('Paid');
  });

  it('rebuilds the columns when the language changes', () => {
    open();
    const before = cmp.columns;
    TestBed.inject(TranslateService).setTranslation('en', { extra: 'x' }, true);
    expect(cmp.columns).not.toBe(before);
  });

  it('shows the loaded rows', () => {
    open();
    expect(cmp.rows).toHaveLength(1);
    expect(host(fixture).querySelector('rou-common-table')).not.toBeNull();
    expect(store.payments).toHaveBeenCalledWith(0);
  });

  it('flags a failed load', () => {
    store.payments.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.failed).toBe(true);
    expect(cmp.loading).toBe(false);
  });

  it('pages when there is more', () => {
    store.payments.mockReturnValue(of({ content: [payment('1')], last: false, totalElements: 30 }));
    open();
    const [prev, next] = Array.from(host(fixture).querySelectorAll('.cu-pager button')) as HTMLButtonElement[];
    expect(prev.disabled).toBe(true);
    expect(next.disabled).toBe(false);
    next.click();
    expect(store.payments).toHaveBeenLastCalledWith(1);
    expect(cmp.page).toBe(1);
  });

  it('stops listening for language changes on destroy', () => {
    open();
    fixture.destroy();
    const before = cmp.columns;
    TestBed.inject(TranslateService).setTranslation('en', { extra: 'x' }, true);
    expect(cmp.columns).toBe(before);
  });
});
