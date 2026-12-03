import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  afterEach(() => {
    document.documentElement.removeAttribute('data-theme-mode');
    TestBed.resetTestingModule();
  });

  it('starts with the mode the host has set, light by default', async () => {
    const light = TestBed.inject(ThemeService);
    expect(light.themeType).toBe('light_mode');
    expect(await firstValueFrom(light.theme$)).toBe('light_mode');
    TestBed.resetTestingModule();
    document.documentElement.setAttribute('data-theme-mode', 'dark');
    const dark = TestBed.inject(ThemeService);
    expect(dark.themeType).toBe('dark_mode');
  });

  it('follows the host when it switches the theme and only emits real changes', async () => {
    const service = TestBed.inject(ThemeService);
    const seen: string[] = [];
    const sub = service.theme$.subscribe((t) => seen.push(t));
    document.documentElement.setAttribute('data-theme-mode', 'dark');
    await vi.waitFor(() => expect(seen).toEqual(['light_mode', 'dark_mode']));
    document.documentElement.setAttribute('data-theme-mode', 'dark');
    document.documentElement.setAttribute('data-theme-mode', 'light');
    await vi.waitFor(() => expect(seen).toEqual(['light_mode', 'dark_mode', 'light_mode']));
    sub.unsubscribe();
  });

  it('stops watching when destroyed', async () => {
    const service = TestBed.inject(ThemeService);
    const seen: string[] = [];
    service.theme$.subscribe((t) => seen.push(t));
    service.ngOnDestroy();
    document.documentElement.setAttribute('data-theme-mode', 'dark');
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(seen).toEqual(['light_mode']);
  });
});
