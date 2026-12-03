import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FALLBACK_BRANDING } from '../constants/branding.constants';
import { BrandingService } from './branding.service';

describe('BrandingService', () => {
  let service: BrandingService;

  beforeEach(() => {
    TestBed.resetTestingModule();
    service = TestBed.inject(BrandingService);
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });
  afterEach(() => vi.unstubAllGlobals());

  it('starts with the fallback branding', () => {
    expect(service.branding).toBe(FALLBACK_BRANDING);
  });

  it('merges the deployment JSON over the fallback', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ appName: 'Acme' }) }));
    await service.load();
    expect(service.branding.appName).toBe('Acme');
    expect(service.branding.tagline).toBe(FALLBACK_BRANDING.tagline);
  });

  it('falls back on an HTTP error', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 404 }));
    await expect(service.load()).resolves.toBeUndefined();
    expect(service.branding).toBe(FALLBACK_BRANDING);
  });

  it('falls back when the JSON is not an object', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => null }));
    await service.load();
    expect(service.branding).toBe(FALLBACK_BRANDING);
  });

  it('falls back when the request fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')));
    await service.load();
    expect(service.branding).toBe(FALLBACK_BRANDING);
    expect(console.warn).toHaveBeenCalled();
  });
});
