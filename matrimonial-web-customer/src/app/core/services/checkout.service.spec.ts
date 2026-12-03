import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CheckoutService, PurchaseCheckout } from './checkout.service';

const BASE: PurchaseCheckout = { transactionId: 't1', gatewayType: 'DEV_LOGGING', completionMode: 'AUTO_CONFIRM' };

describe('CheckoutService', () => {
  let service: CheckoutService;

  beforeEach(() => {
    service = TestBed.inject(CheckoutService);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('has nothing to do for the development gateway', async () => {
    expect((await service.run(BASE, 'Plan', {}, 'Brand')).outcome).toBe('completed');
  });

  it('opens the gateway page in a new tab for a redirect and waits for the member to confirm', async () => {
    const open = vi.spyOn(window, 'open').mockReturnValue({} as Window);
    const result = await service.run({ ...BASE, completionMode: 'REDIRECT', redirectUrl: 'https://pay.example/x' }, 'Plan', {}, 'Brand');
    expect(open).toHaveBeenCalledWith('https://pay.example/x', '_blank', 'noopener');
    expect(result.outcome).toBe('awaiting');
  });

  it('reports a blocked pop-up and a redirect with no address as failures, never as a payment', async () => {
    vi.spyOn(window, 'open').mockReturnValue(null);
    const blocked = await service.run({ ...BASE, completionMode: 'REDIRECT', redirectUrl: 'https://pay.example/x' }, 'Plan', {}, 'Brand');
    expect(blocked).toEqual({ outcome: 'failed', message: 'customerApp.store.checkout.popupBlocked' });
    const missing = await service.run({ ...BASE, completionMode: 'REDIRECT' }, 'Plan', {}, 'Brand');
    expect(missing.outcome).toBe('failed');
  });

  it('refuses an in-page checkout for a gateway it has no widget for, and one without its publishable credentials', async () => {
    const other = await service.run({ ...BASE, completionMode: 'CLIENT_SDK', gatewayType: 'PAYU' }, 'Plan', {}, 'Brand');
    expect(other.outcome).toBe('unsupported');
    const noKeys = await service.run({ ...BASE, completionMode: 'CLIENT_SDK', gatewayType: 'RAZORPAY', clientParams: {} }, 'Plan', {}, 'Brand');
    expect(noKeys).toEqual({ outcome: 'failed', message: 'customerApp.store.checkout.unavailable' });
  });
});
