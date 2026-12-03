import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { Paged } from '../../core/models/paged.models';
import { ApiService } from '../../core/services/api.service';
import { PurchaseCheckout } from '../../core/services/checkout.service';
import { PAYMENTS_PAGE_SIZE, PLANS_PAGE_SIZE } from './store.constants';
import { PaymentTransaction, PlanHistoryEntry, Plan, Subscription } from './store.models';

/** Membership plans, the member's subscription, buying one and the payment history. */
@Injectable({ providedIn: 'root' })
export class StoreService {
  private readonly api = inject(ApiService);

  plans(): Observable<Plan[]> {
    return this.api
      .get<Paged<Plan>>('/subscription-plans', { page: 0, size: PLANS_PAGE_SIZE })
      .pipe(map((page) => page.content.filter((plan) => plan.active)));
  }

  /** The member's current subscription, or null when they have none (the API answers 204). */
  mine(): Observable<Subscription | null> {
    return this.api.get<Subscription | null>('/subscriptions/me').pipe(map((body) => body ?? null));
  }

  /** Starts a purchase: the answer says how the gateway leg is finished. */
  purchase(planId: string): Observable<PurchaseCheckout> {
    return this.api.post<PurchaseCheckout>(`/subscriptions/purchase/${encodeURIComponent(planId)}`);
  }

  /** After the gateway leg: the server checks with the gateway and activates the subscription. */
  confirm(transactionId: string): Observable<Subscription> {
    return this.api.post<Subscription>(`/subscriptions/confirm/${encodeURIComponent(transactionId)}`);
  }

  /** Every plan the member has had, newest first, with what they used during each. */
  history(): Observable<PlanHistoryEntry[]> {
    return this.api.get<PlanHistoryEntry[]>('/subscriptions/history');
  }

  cancel(): Observable<Subscription> {
    return this.api.post<Subscription>('/subscriptions/cancel');
  }

  payments(page: number): Observable<Paged<PaymentTransaction>> {
    return this.api.get<Paged<PaymentTransaction>>('/payments/me', { page, size: PAYMENTS_PAGE_SIZE });
  }
}
