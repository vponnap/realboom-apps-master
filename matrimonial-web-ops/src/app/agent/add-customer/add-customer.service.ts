import { Injectable, inject } from '@angular/core';
import { RouOnboardingStep } from 'rou-shared-lib';
import { Observable, catchError, forkJoin, map, of } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AgentCustomer, AgentCustomerRequest, OnboardingFee, Page, PlatformConfigOption } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { OnboardingSchemaService } from '../../shared/services/onboarding-schema-service';
import { GeoOptions, toGeoOptions } from './add-customer.geo';
import {
  ADD_CUSTOMER_CONFIG_CATEGORIES,
  ADD_CUSTOMER_CONFIG_OPTIONS_PAGE_SIZE,
  ADD_CUSTOMER_ONBOARDING_TYPE,
} from './add-customer.constants';

/** The calls behind the agent's Add customer screen: the onboarding form, the dropdown options, the fee and the create. */
@Injectable({ providedIn: 'root' })
export class AddCustomerService {
  private readonly api = inject(ApiService);
  private readonly schemas = inject(OnboardingSchemaService);

  loadSteps(): Observable<RouOnboardingStep[]> {
    return this.schemas.getActiveSteps(ADD_CUSTOMER_ONBOARDING_TYPE);
  }

  /**
   * The values Ops configured per category, de-duplicated and in the order Ops set. A category that cannot be read comes
   * back empty, so its field keeps the form's own definition and the agent can still onboard the customer.
   */
  loadConfigOptions(): Observable<Record<string, string[]>> {
    return forkJoin(
      ADD_CUSTOMER_CONFIG_CATEGORIES.map((category) =>
        this.api
          .get<Page<PlatformConfigOption>>('/config/options', { category, size: ADD_CUSTOMER_CONFIG_OPTIONS_PAGE_SIZE })
          .pipe(
            map((page) => distinctValues(page.content)),
            catchError(() => of<string[]>([])),
          ),
      ),
    ).pipe(
      map((lists) => {
        const byCategory: Record<string, string[]> = {};
        ADD_CUSTOMER_CONFIG_CATEGORIES.forEach((category, i) => (byCategory[category] = lists[i]));
        return byCategory;
      }),
    );
  }

  /** The states (under their country) and cities (under their state) Ops configured; a list that cannot be read comes back empty. */
  loadGeoOptions(): Observable<GeoOptions> {
    const read = (category: 'STATE' | 'CITY') =>
      this.api
        .get<Page<PlatformConfigOption>>('/config/options', { category, size: ADD_CUSTOMER_CONFIG_OPTIONS_PAGE_SIZE })
        .pipe(
          map((page) => toGeoOptions(page.content)),
          catchError(() => of([])),
        );
    return forkJoin({ states: read('STATE'), cities: read('CITY') });
  }

  loadFee(): Observable<OnboardingFee> {
    return this.api.get<OnboardingFee>('/agent/onboarding-fee');
  }

  create(request: AgentCustomerRequest): Observable<AgentCustomer> {
    return this.api.post<AgentCustomer>('/agent/customers', { ...request, applicationCode: environment.applicationCodes[0] });
  }
}

function distinctValues(options: PlatformConfigOption[]): string[] {
  const seen = new Set<string>();
  return options
    .map((option) => option.value.trim())
    .filter((value) => value && !seen.has(value.toLowerCase()) && !!seen.add(value.toLowerCase()));
}
