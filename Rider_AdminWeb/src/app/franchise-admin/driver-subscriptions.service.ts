import { Injectable, inject } from '@angular/core';
import { FranchiseSearchApiService } from '../shared/services/franchise-search-api.service';
import { Observable } from 'rxjs';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { DRIVER_SUBSCRIPTION_PATHS } from './driver-subscriptions.constants';
import {
  DriverSubscription, DriverSubscriptionCharge, DriverSubscriptionFilter, DriverSubscriptionPlan, DriverSubscriptionPlanCreate,
  DriverSubscriptionPlanUpdate, SubscriptionPage,
} from './driver-subscriptions.models';
import { FRANCHISE_URL } from './franchise-admin.constants';

/**
 * The administrator endpoints of the driver subscription (Rider_FranchiseService): the organization's plans and the drivers'
 * subscriptions with their charges. The organization and the person come from the sign-in token and are never sent. Bodies are
 * wrapped as { requestObject } by the envelope client; blank query values are dropped by it.
 */
@Injectable({ providedIn: 'root' })
export class DriverSubscriptionsService {
  private readonly http = inject(EnvelopeHttpService);
  private readonly search = inject(FranchiseSearchApiService);

  listPlans(franchiseId: string, includeInactive: boolean): Observable<DriverSubscriptionPlan[]> {
    return this.search.readSource<DriverSubscriptionPlan[]>(`${FRANCHISE_URL}${DRIVER_SUBSCRIPTION_PATHS.plans}`, {
      franchiseId: franchiseId.trim(), includeInactive,
    })!;
  }

  createPlan(request: DriverSubscriptionPlanCreate): Observable<DriverSubscriptionPlan> {
    return this.http.post<DriverSubscriptionPlan, DriverSubscriptionPlanCreate>('config', `${FRANCHISE_URL}${DRIVER_SUBSCRIPTION_PATHS.plans}`, request);
  }

  updatePlan(id: string, request: DriverSubscriptionPlanUpdate): Observable<DriverSubscriptionPlan> {
    return this.http.put<DriverSubscriptionPlan, DriverSubscriptionPlanUpdate>('config',
      `${FRANCHISE_URL}${DRIVER_SUBSCRIPTION_PATHS.plans}/${encodeURIComponent(id)}`, request);
  }

  listSubscriptions(filter: DriverSubscriptionFilter, page: number, size: number): Observable<SubscriptionPage<DriverSubscription>> {
    return this.search.readSource<SubscriptionPage<DriverSubscription>>(`${FRANCHISE_URL}${DRIVER_SUBSCRIPTION_PATHS.subscriptions}`, {
      status: filter.status, franchiseId: filter.franchiseId.trim(), driverUserId: filter.driverUserId.trim(), page: Math.max(page, 0), size,
    })!;
  }

  listCharges(subscriptionId: string, page: number, size: number): Observable<SubscriptionPage<DriverSubscriptionCharge>> {
    return this.search.readSource<SubscriptionPage<DriverSubscriptionCharge>>(`${FRANCHISE_URL}${DRIVER_SUBSCRIPTION_PATHS.charges(subscriptionId)}`, {
      page: Math.max(page, 0), size,
    })!;
  }
}
