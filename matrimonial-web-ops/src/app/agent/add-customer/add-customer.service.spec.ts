import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { environment } from '../../../environments/environment';
import { ApiService } from '../../shared/services/api-service';
import { OnboardingSchemaService } from '../../shared/services/onboarding-schema-service';
import { AddCustomerService } from './add-customer.service';
import { ADD_CUSTOMER_CONFIG_CATEGORIES, ADD_CUSTOMER_ONBOARDING_TYPE } from './add-customer.constants';

describe('AddCustomerService', () => {
  const get = vi.fn();
  const post = vi.fn();
  const getActiveSteps = vi.fn();
  let service: AddCustomerService;

  beforeEach(() => {
    get.mockReset();
    post.mockReset();
    getActiveSteps.mockReset();
    TestBed.configureTestingModule({
      providers: [
        { provide: ApiService, useValue: { get, post } },
        { provide: OnboardingSchemaService, useValue: { getActiveSteps } },
      ],
    });
    service = TestBed.inject(AddCustomerService);
  });

  it('loads the onboarding steps of the add-customer form', () => {
    getActiveSteps.mockReturnValue(of([{ id: 's1' }]));
    let steps: unknown;
    service.loadSteps().subscribe((s) => (steps = s));
    expect(getActiveSteps).toHaveBeenCalledWith(ADD_CUSTOMER_ONBOARDING_TYPE);
    expect(steps).toEqual([{ id: 's1' }]);
  });

  it('loads each category once, de-duplicated case-insensitively and trimmed, blanks dropped', () => {
    get.mockImplementation((_path: string, params: { category: string }) =>
      of({ content: [{ value: ' Telugu ' }, { value: 'telugu' }, { value: '' }, { value: 'Hindi' }] , category: params.category }),
    );
    let result: Record<string, string[]> | undefined;
    service.loadConfigOptions().subscribe((r) => (result = r));
    expect(get).toHaveBeenCalledTimes(ADD_CUSTOMER_CONFIG_CATEGORIES.length);
    expect(get.mock.calls[0][0]).toBe('/config/options');
    for (const category of ADD_CUSTOMER_CONFIG_CATEGORIES) {
      expect(result?.[category]).toEqual(['Telugu', 'Hindi']);
    }
  });

  it('gives an empty list for a category that cannot be read', () => {
    get.mockImplementation((_path: string, params: { category: string }) =>
      params.category === ADD_CUSTOMER_CONFIG_CATEGORIES[0] ? throwError(() => new Error('x')) : of({ content: [{ value: 'A' }] }),
    );
    let result: Record<string, string[]> | undefined;
    service.loadConfigOptions().subscribe((r) => (result = r));
    expect(result?.[ADD_CUSTOMER_CONFIG_CATEGORIES[0]]).toEqual([]);
    if (ADD_CUSTOMER_CONFIG_CATEGORIES.length > 1) {
      expect(result?.[ADD_CUSTOMER_CONFIG_CATEGORIES[1]]).toEqual(['A']);
    }
  });

  it('loads the onboarding fee policy', () => {
    get.mockReturnValue(of({ amount: 1 }));
    service.loadFee().subscribe();
    expect(get).toHaveBeenCalledWith('/agent/onboarding-fee');
  });

  it('creates the customer under the deployment application code', () => {
    post.mockReturnValue(of({ id: 'c1' }));
    service.create({ email: 'a@x.com' } as never).subscribe();
    expect(post).toHaveBeenCalledWith('/agent/customers', { email: 'a@x.com', applicationCode: environment.applicationCodes[0] });
  });

  it('loads the states and cities with their parents, dropping options without one', () => {
    get.mockImplementation((_path: string, params: { category: string }) =>
      of({ content: params.category === 'STATE'
        ? [{ value: 'Goa', parentValue: 'India' }, { value: 'goa', parentValue: 'india' }, { value: 'Orphan' }]
        : [{ value: 'Panaji', parentValue: 'Goa' }] }),
    );
    let result: unknown;
    service.loadGeoOptions().subscribe((r) => (result = r));
    expect(result).toEqual({ states: [{ value: 'Goa', parent: 'India' }], cities: [{ value: 'Panaji', parent: 'Goa' }] });
    expect(get).toHaveBeenCalledWith('/config/options', { category: 'STATE', size: 1000 });
    expect(get).toHaveBeenCalledWith('/config/options', { category: 'CITY', size: 1000 });
  });

  it('gives empty geo lists when they cannot be read', () => {
    get.mockReturnValue(throwError(() => new Error('down')));
    let result: unknown;
    service.loadGeoOptions().subscribe((r) => (result = r));
    expect(result).toEqual({ states: [], cities: [] });
  });
});
