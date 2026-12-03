import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

/** How a purchase says it must be finished (matrimonial-api CheckoutCompletionMode). */
export type CheckoutCompletionMode = 'AUTO_CONFIRM' | 'REDIRECT' | 'FORM_POST' | 'CLIENT_SDK';

/** What the server returns when a purchase starts (PurchaseCheckoutResponse). */
export interface PurchaseCheckout {
  transactionId: string;
  redirectUrl?: string | null;
  formFields?: Record<string, string> | null;
  clientParams?: Record<string, string> | null;
  gatewayType: string;
  completionMode: CheckoutCompletionMode;
}

/**
 * Where a checkout attempt stands. It says nothing about whether the money moved: only the server knows that, and it
 * re-checks with the gateway when the purchase is confirmed.
 * - `completed`: the member got through the gateway; confirm now.
 * - `awaiting`: the gateway's own page was opened in another tab; confirm once the member says they are done.
 * - `cancelled` / `failed` / `unsupported`: nothing to confirm; `message` says why (a translation key or gateway text).
 */
export type CheckoutOutcome = 'completed' | 'awaiting' | 'cancelled' | 'failed' | 'unsupported';

export interface CheckoutResult {
  outcome: CheckoutOutcome;
  /** A translation key, or the gateway's own text for `failed`. */
  message?: string;
}

/** What the gateway's own screen is told about the member (best effort; a missing value never blocks a purchase). */
export interface CheckoutCustomer {
  name?: string;
  email?: string;
  phone?: string;
}

/** Razorpay's hosted script, loaded only when a Razorpay checkout is actually started. */
export const RAZORPAY_SCRIPT_URL = 'https://checkout.razorpay.com/v1/checkout.js';
export const RAZORPAY_GATEWAY = 'RAZORPAY';

/** The slice of Razorpay's checkout object this service uses. */
interface RazorpayCheckout {
  open(): void;
  on(event: 'payment.failed', handler: (response: { error?: { description?: string } }) => void): void;
}
type RazorpayConstructor = new (options: Record<string, unknown>) => RazorpayCheckout;

/**
 * Finishes a purchase's gateway leg: nothing to do (development gateway), Razorpay's checkout widget, or the gateway's
 * own page in a new tab (redirect or form post). It never calls the purchase or confirm endpoints: the feature that
 * started the purchase does, so this stays free of the API layer.
 */
@Injectable({ providedIn: 'root' })
export class CheckoutService {
  private readonly document = inject(DOCUMENT);
  private scriptLoading?: Promise<void>;

  async run(checkout: PurchaseCheckout, description: string, customer: CheckoutCustomer, brandName: string): Promise<CheckoutResult> {
    switch (checkout.completionMode) {
      case 'AUTO_CONFIRM':
        return { outcome: 'completed' };
      case 'CLIENT_SDK':
        return this.runRazorpay(checkout, description, customer, brandName);
      case 'REDIRECT':
        return this.runRedirect(checkout);
      case 'FORM_POST':
        return this.runFormPost(checkout);
      default:
        return { outcome: 'unsupported', message: 'customerApp.store.checkout.unsupported' };
    }
  }

  private async runRazorpay(checkout: PurchaseCheckout, description: string, customer: CheckoutCustomer, brandName: string): Promise<CheckoutResult> {
    if (checkout.gatewayType !== RAZORPAY_GATEWAY) {
      return { outcome: 'unsupported', message: 'customerApp.store.checkout.unsupported' };
    }
    const params = checkout.clientParams;
    if (!params?.['keyId'] || !params['orderId']) {
      // The gateway is active but its publishable credentials are not set server-side: an operations problem.
      return { outcome: 'failed', message: 'customerApp.store.checkout.unavailable' };
    }
    try {
      await this.loadRazorpay();
    } catch {
      return { outcome: 'failed', message: 'customerApp.store.checkout.unavailable' };
    }
    const Razorpay = (this.document.defaultView as unknown as { Razorpay?: RazorpayConstructor } | null)?.Razorpay;
    if (!Razorpay) {
      return { outcome: 'failed', message: 'customerApp.store.checkout.unavailable' };
    }
    return new Promise<CheckoutResult>((resolve) => {
      const widget = new Razorpay({
        key: params['keyId'],
        order_id: params['orderId'],
        amount: Number(params['amountInSubunits']) || 0,
        currency: params['currency'] || 'INR',
        name: brandName,
        description,
        prefill: { name: customer.name, email: customer.email, contact: customer.phone },
        handler: () => resolve({ outcome: 'completed' }),
        modal: { ondismiss: () => resolve({ outcome: 'cancelled', message: 'customerApp.store.checkout.cancelled' }) },
      });
      widget.on('payment.failed', (response) => resolve({ outcome: 'failed', message: response.error?.description ?? 'customerApp.store.checkout.failed' }));
      widget.open();
    });
  }

  private runRedirect(checkout: PurchaseCheckout): CheckoutResult {
    if (!checkout.redirectUrl) {
      return { outcome: 'failed', message: 'customerApp.store.checkout.unavailable' };
    }
    const opened = this.document.defaultView?.open(checkout.redirectUrl, '_blank', 'noopener');
    return opened === null ? { outcome: 'failed', message: 'customerApp.store.checkout.popupBlocked' } : { outcome: 'awaiting' };
  }

  private runFormPost(checkout: PurchaseCheckout): CheckoutResult {
    if (!checkout.redirectUrl || !checkout.formFields) {
      return { outcome: 'failed', message: 'customerApp.store.checkout.unavailable' };
    }
    const form = this.document.createElement('form');
    form.method = 'POST';
    form.action = checkout.redirectUrl;
    form.target = '_blank';
    form.rel = 'noopener';
    for (const [name, value] of Object.entries(checkout.formFields)) {
      const input = this.document.createElement('input');
      input.type = 'hidden';
      input.name = name;
      input.value = value;
      form.appendChild(input);
    }
    this.document.body.appendChild(form);
    form.submit();
    form.remove();
    return { outcome: 'awaiting' };
  }

  private loadRazorpay(): Promise<void> {
    this.scriptLoading ??= new Promise<void>((resolve, reject) => {
      const script = this.document.createElement('script');
      script.src = RAZORPAY_SCRIPT_URL;
      script.async = true;
      script.onload = () => resolve();
      script.onerror = () => {
        this.scriptLoading = undefined;
        reject(new Error('Razorpay checkout could not be loaded'));
      };
      this.document.head.appendChild(script);
    });
    return this.scriptLoading;
  }
}
