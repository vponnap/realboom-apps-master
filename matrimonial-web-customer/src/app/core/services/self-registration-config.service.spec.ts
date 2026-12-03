import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from './api.service';
import { SelfRegistrationConfigService } from './self-registration-config.service';

describe('SelfRegistrationConfigService', () => {
  const api = { get: vi.fn() };
  let service: SelfRegistrationConfigService;

  const read = () => {
    let features: unknown;
    service.features().subscribe((value) => (features = value));
    return features;
  };

  beforeEach(() => {
    api.get.mockReset();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: api }] });
    service = TestBed.inject(SelfRegistrationConfigService);
  });

  it('reads each switch from the deployment settings', () => {
    api.get.mockReturnValue(of({ enabled: true, passwordAtSignup: false, showPlans: false, selfPurchaseEnabled: true, defaultOrganizationCode: ' ACME ', defaultCountryCode: ' +1 ' }));

    expect(read()).toEqual({ registrationEnabled: true, passwordAtSignup: false, plansVisible: false, selfPurchase: true, organizationCode: 'ACME', defaultCountryCode: '+1' });
    expect(api.get).toHaveBeenCalledWith('/config/self-registration');
  });

  it('uses the safe answer for a switch that is missing or not a yes/no', () => {
    api.get.mockReturnValue(of({ enabled: 'yes', defaultOrganizationCode: '  ' }));

    expect(read()).toEqual({ registrationEnabled: false, passwordAtSignup: true, plansVisible: true, selfPurchase: false, organizationCode: null, defaultCountryCode: '+91' });
  });

  it('offers nothing new and sells nothing when the settings cannot be read', () => {
    api.get.mockReturnValue(throwError(() => new Error('down')));

    expect(read()).toEqual({ registrationEnabled: false, passwordAtSignup: true, plansVisible: true, selfPurchase: false, organizationCode: null, defaultCountryCode: '+91' });
  });

  it('asks the server once however many screens read it', () => {
    api.get.mockReturnValue(of({}));

    read();
    read();

    expect(api.get).toHaveBeenCalledTimes(1);
  });
});
