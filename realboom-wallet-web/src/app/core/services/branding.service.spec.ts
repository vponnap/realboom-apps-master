import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { FALLBACK_BRANDING } from '../constants/branding.constants';
import { BrandingService } from './branding.service';

describe('BrandingService', () => {
  let service: BrandingService;

  beforeEach(() => {
    service = TestBed.inject(BrandingService);
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    TestBed.resetTestingModule();
  });

  it('starts with the fallback branding', () => expect(service.branding).toBe(FALLBACK_BRANDING));

  it('merges the deployment JSON over the fallback', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve({ ok: true, json: () => Promise.resolve({ appName: 'Acme' }) })));
    await service.load();
    expect(service.branding).toEqual({ ...FALLBACK_BRANDING, appName: 'Acme' });
  });

  it('falls back when the file cannot be fetched', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve({ ok: false, status: 404 })));
    await service.load();
    expect(service.branding).toBe(FALLBACK_BRANDING);
    expect(console.warn).toHaveBeenCalled();
  });

  it('falls back when the JSON is not an object or the request throws', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve({ ok: true, json: () => Promise.resolve(null) })));
    await service.load();
    expect(service.branding).toBe(FALLBACK_BRANDING);
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new Error('offline'))));
    await service.load();
    expect(service.branding).toBe(FALLBACK_BRANDING);
  });
});
