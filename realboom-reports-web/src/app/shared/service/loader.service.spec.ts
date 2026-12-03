import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';

import { LoaderService } from './loader.service';

describe('LoaderService', () => {
  let service: LoaderService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(LoaderService);
  });

  it('starts hidden, shows and hides', async () => {
    expect(await firstValueFrom(service.loading$)).toBe(false);
    service.show();
    expect(await firstValueFrom(service.loading$)).toBe(true);
    service.hide();
    expect(await firstValueFrom(service.loading$)).toBe(false);
  });
});
