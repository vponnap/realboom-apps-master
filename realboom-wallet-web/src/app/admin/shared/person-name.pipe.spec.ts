import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { PersonNamePipe } from './person-name.pipe';
import { PersonNameService } from './person-name.service';
import { WalletHttpService } from './wallet-http.service';

describe('PersonNamePipe', () => {
  afterEach(() => vi.useRealTimers());

  it('shows the id until the name is known, asking once for all ids together', () => {
    vi.useFakeTimers();
    const get = vi.fn().mockReturnValue(of({ u1: 'Asha Rao' }));
    TestBed.configureTestingModule({ providers: [{ provide: WalletHttpService, useValue: { get } }] });
    const pipe = TestBed.runInInjectionContext(() => new PersonNamePipe());

    expect(pipe.transform('u1')).toBe('u1');
    expect(pipe.transform('u2')).toBe('u2');
    expect(pipe.transform('u1')).toBe('u1');
    vi.runAllTimers();

    expect(get).toHaveBeenCalledTimes(1);
    expect(get.mock.calls[0][1]).toEqual({ ids: 'u1,u2' });
    expect(pipe.transform('u1')).toBe('Asha Rao');
    expect(pipe.transform('u2')).toBe('u2');
    expect(pipe.transform(null)).toBe('');
  });

  it('keeps showing ids when the lookup fails', () => {
    vi.useFakeTimers();
    const get = vi.fn().mockReturnValue(throwError(() => new Error('x')));
    TestBed.configureTestingModule({ providers: [{ provide: WalletHttpService, useValue: { get } }] });
    const svc = TestBed.inject(PersonNameService);
    svc.want('u9');
    vi.runAllTimers();
    expect(svc.nameOf('u9')).toBeUndefined();
  });
});
