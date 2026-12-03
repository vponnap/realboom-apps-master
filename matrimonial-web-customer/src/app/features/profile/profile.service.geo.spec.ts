import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiService } from '../../core/services/api.service';
import { CONFIG_OPTIONS_PAGE_SIZE } from './profile.constants';
import { ProfileService } from './profile.service';

describe('ProfileService geo options', () => {
  const get = vi.fn();
  let service: ProfileService;

  beforeEach(() => {
    get.mockReset();
    TestBed.configureTestingModule({ providers: [{ provide: ApiService, useValue: { get } }] });
    service = TestBed.inject(ProfileService);
  });

  it('reads the active states and cities with their parents', () => {
    get.mockImplementation((_path: string, params: { category: string }) =>
      of({ content: params.category === 'STATE'
        ? [{ value: 'Goa', parentValue: 'India', active: true }, { value: 'Hidden', parentValue: 'India', active: false }]
        : [{ value: 'Panaji', parentValue: 'Goa', active: true }] }),
    );
    let result: unknown;
    service.geoOptions().subscribe((r) => (result = r));
    expect(result).toEqual({ states: [{ value: 'Goa', parent: 'India' }], cities: [{ value: 'Panaji', parent: 'Goa' }] });
    expect(get).toHaveBeenCalledWith('/config/options', { category: 'STATE', page: 0, size: CONFIG_OPTIONS_PAGE_SIZE });
  });

  it('gives empty lists when they cannot be read', () => {
    get.mockReturnValue(throwError(() => new Error('down')));
    let result: unknown;
    service.geoOptions().subscribe((r) => (result = r));
    expect(result).toEqual({ states: [], cities: [] });
  });
});
