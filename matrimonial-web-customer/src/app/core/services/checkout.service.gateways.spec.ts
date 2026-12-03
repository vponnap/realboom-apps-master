import { DOCUMENT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CheckoutService, PurchaseCheckout, RAZORPAY_SCRIPT_URL } from './checkout.service';

const RZP: PurchaseCheckout = {
  transactionId: 't1',
  gatewayType: 'RAZORPAY',
  completionMode: 'CLIENT_SDK',
  clientParams: { keyId: 'key', orderId: 'order', amountInSubunits: '19900', currency: 'USD' },
};

describe('CheckoutService gateways', () => {
  let service: CheckoutService;
  let doc: Document;
  let options: Record<string, any> | undefined;
  let widget: { on: ReturnType<typeof vi.fn>; open: ReturnType<typeof vi.fn> };
  let failHandler: ((r: { error?: { description?: string } }) => void) | undefined;

  beforeEach(() => {
    TestBed.resetTestingModule();
    service = TestBed.inject(CheckoutService);
    doc = TestBed.inject(DOCUMENT);
    options = undefined;
    failHandler = undefined;
    widget = {
      on: vi.fn((_e: string, h: typeof failHandler) => (failHandler = h)),
      open: vi.fn(),
    };
  });
  afterEach(() => {
    delete (window as unknown as { Razorpay?: unknown }).Razorpay;
    vi.restoreAllMocks();
  });

  /** Makes appending the Razorpay script resolve (or fail) immediately, as the browser would. */
  function scriptOutcome(ok: boolean): void {
    vi.spyOn(doc.head, 'appendChild').mockImplementation(<T extends Node>(node: T): T => {
      const script = node as unknown as HTMLScriptElement;
      queueMicrotask(() => (ok ? script.onload?.(new Event('load')) : script.onerror?.(new Event('error'))));
      return node;
    });
  }
  function installRazorpay(): void {
    (window as unknown as { Razorpay: unknown }).Razorpay = function (this: unknown, o: Record<string, unknown>) {
      options = o;
      return widget;
    };
  }

  it('opens the Razorpay widget with the order and the member\'s details, and completes when paid', async () => {
    scriptOutcome(true);
    installRazorpay();
    const run = service.run(RZP, 'Gold plan', { name: 'Asha', email: 'a@b.c', phone: '+91' }, 'Brand');
    await vi.waitFor(() => expect(widget.open).toHaveBeenCalled());
    expect(options).toMatchObject({
      key: 'key', order_id: 'order', amount: 19900, currency: 'USD', name: 'Brand', description: 'Gold plan',
      prefill: { name: 'Asha', email: 'a@b.c', contact: '+91' },
    });
    options?.['handler']();
    expect(await run).toEqual({ outcome: 'completed' });
  });

  it('defaults the amount and currency, and reports a dismissed widget as cancelled', async () => {
    scriptOutcome(true);
    installRazorpay();
    const run = service.run({ ...RZP, clientParams: { keyId: 'k', orderId: 'o' } }, 'P', {}, 'B');
    await vi.waitFor(() => expect(widget.open).toHaveBeenCalled());
    expect(options).toMatchObject({ amount: 0, currency: 'INR' });
    options?.['modal'].ondismiss();
    expect(await run).toEqual({ outcome: 'cancelled', message: 'customerApp.store.checkout.cancelled' });
  });

  it('reports the gateway\'s own failure text, or a generic key when it gives none', async () => {
    scriptOutcome(true);
    installRazorpay();
    const first = service.run(RZP, 'P', {}, 'B');
    await vi.waitFor(() => expect(failHandler).toBeDefined());
    failHandler?.({ error: { description: 'Card declined' } });
    expect(await first).toEqual({ outcome: 'failed', message: 'Card declined' });

    const second = service.run(RZP, 'P', {}, 'B');
    await vi.waitFor(() => expect(widget.open).toHaveBeenCalledTimes(2));
    failHandler?.({});
    expect(await second).toEqual({ outcome: 'failed', message: 'customerApp.store.checkout.failed' });
  });

  it('fails when the Razorpay script cannot be loaded, and tries again next time', async () => {
    scriptOutcome(false);
    const first = await service.run(RZP, 'P', {}, 'B');
    expect(first).toEqual({ outcome: 'failed', message: 'customerApp.store.checkout.unavailable' });
    scriptOutcome(true);
    installRazorpay();
    const second = service.run(RZP, 'P', {}, 'B');
    await vi.waitFor(() => expect(widget.open).toHaveBeenCalled());
    options?.['handler']();
    expect((await second).outcome).toBe('completed');
  });

  it('fails when the script loaded but defined no Razorpay', async () => {
    scriptOutcome(true);
    expect(await service.run(RZP, 'P', {}, 'B')).toEqual({ outcome: 'failed', message: 'customerApp.store.checkout.unavailable' });
  });

  it('asks for the hosted script from Razorpay only', async () => {
    const append = vi.spyOn(doc.head, 'appendChild');
    scriptOutcome(true);
    append.mockClear();
    await service.run(RZP, 'P', {}, 'B');
    const script = append.mock.calls[0]?.[0] as unknown as HTMLScriptElement;
    expect(script.src).toBe(RAZORPAY_SCRIPT_URL);
  });

  it('reports an unknown completion mode as unsupported', async () => {
    const result = await service.run({ ...RZP, completionMode: 'MYSTERY' as never }, 'P', {}, 'B');
    expect(result).toEqual({ outcome: 'unsupported', message: 'customerApp.store.checkout.unsupported' });
  });

  it('posts a hidden form to the gateway page in a new tab, then removes it', async () => {
    const submit = vi.spyOn(HTMLFormElement.prototype, 'submit').mockImplementation(function (this: HTMLFormElement) {
      expect(this.action).toBe('https://pay.example/post');
      expect(this.target).toBe('_blank');
      expect(Array.from(this.querySelectorAll('input')).map((i) => [i.name, i.value, i.type])).toEqual([['a', '1', 'hidden'], ['b', '2', 'hidden']]);
      expect(doc.body.contains(this)).toBe(true);
    });
    const result = await service.run(
      { transactionId: 't', gatewayType: 'PAYU', completionMode: 'FORM_POST', redirectUrl: 'https://pay.example/post', formFields: { a: '1', b: '2' } },
      'P', {}, 'B',
    );
    expect(submit).toHaveBeenCalledTimes(1);
    expect(result.outcome).toBe('awaiting');
    expect(doc.querySelector('form[action="https://pay.example/post"]')).toBeNull();
  });

  it('fails a form post that lacks an address or fields', async () => {
    const base: PurchaseCheckout = { transactionId: 't', gatewayType: 'PAYU', completionMode: 'FORM_POST' };
    expect((await service.run({ ...base, redirectUrl: 'https://x' }, 'P', {}, 'B')).outcome).toBe('failed');
    expect((await service.run({ ...base, formFields: {} }, 'P', {}, 'B')).outcome).toBe('failed');
  });
});
