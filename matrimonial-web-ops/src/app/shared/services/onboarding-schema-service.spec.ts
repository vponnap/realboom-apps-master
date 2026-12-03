import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { environment } from '../../../environments/environment';
import { OnboardingSchemaEmptyError, OnboardingSchemaService } from './onboarding-schema-service';

describe('OnboardingSchemaService', () => {
  let service: OnboardingSchemaService;
  let http: HttpTestingController;
  const url = `${environment.onboardingApiUrl}/CUSTOMER/active-schema`;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(OnboardingSchemaService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('returns the steps of the published form', () => {
    let steps: unknown;
    service.getActiveSteps('CUSTOMER').subscribe((s) => (steps = s));
    http.expectOne(url).flush({ status: true, data: { definition: { steps: [{ id: 's1' }] } } });
    expect(steps).toEqual([{ id: 's1' }]);
  });

  it.each([
    ['status is false', { status: false, data: { definition: { steps: [{ id: 's1' }] } }, message: 'Not published' }, 'Not published'],
    ['no steps', { status: true, data: { definition: { steps: [] } } }, 'No active onboarding schema'],
    ['no data', { status: true }, 'No active onboarding schema'],
  ])('raises an empty-schema error when %s', (_label, body, message) => {
    const onError = vi.fn();
    service.getActiveSteps('CUSTOMER').subscribe({ error: onError });
    http.expectOne(url).flush(body);
    const error = onError.mock.calls[0][0] as OnboardingSchemaEmptyError;
    expect(error).toBeInstanceOf(OnboardingSchemaEmptyError);
    expect(error.name).toBe('OnboardingSchemaEmptyError');
    expect(error.message).toBe(message);
  });

  it('passes HTTP failures through', () => {
    const onError = vi.fn();
    service.getActiveSteps('CUSTOMER').subscribe({ error: onError });
    http.expectOne(url).flush('x', { status: 500, statusText: 'Server' });
    expect(onError.mock.calls[0][0]).not.toBeInstanceOf(OnboardingSchemaEmptyError);
  });
});
