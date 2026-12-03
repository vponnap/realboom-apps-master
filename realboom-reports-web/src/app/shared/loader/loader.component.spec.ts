import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { LoaderService } from '../service/loader.service';
import { SharedModule } from '../shared.module';
import { LoaderComponent } from './loader.component';

describe('LoaderComponent', () => {
  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  it('shows the loader when it opens and hides it itself after three seconds', async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ imports: [SharedModule] });
    const service = TestBed.inject(LoaderService);
    const fixture = TestBed.createComponent(LoaderComponent);
    fixture.detectChanges();
    expect(await firstValueFrom(service.loading$)).toBe(true);
    vi.advanceTimersByTime(2999);
    expect(await firstValueFrom(service.loading$)).toBe(true);
    vi.advanceTimersByTime(1);
    expect(await firstValueFrom(service.loading$)).toBe(false);
  });
});

describe('LoaderService', () => {
  it('toggles the loading flag', async () => {
    TestBed.configureTestingModule({});
    const service = TestBed.inject(LoaderService);
    service.show();
    expect(await firstValueFrom(service.loading$)).toBe(true);
    service.hide();
    expect(await firstValueFrom(service.loading$)).toBe(false);
  });
});
