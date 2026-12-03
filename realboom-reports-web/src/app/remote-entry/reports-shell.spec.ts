import { TestBed } from '@angular/core/testing';
import { provideRouter, RouterOutlet } from '@angular/router';
import { ReportsI18nService } from './reports-i18n.service';
import { REPORTS_STYLE_SCOPE_CLASS } from './reports-remote.constants';
import { ReportsShell } from './reports-shell';
import { App } from '../app';

describe('ReportsShell', () => {
  it('starts the translations when it opens and renders the routed screen inside the style scope', () => {
    const start = vi.fn(() => Promise.resolve());
    TestBed.configureTestingModule({
      declarations: [ReportsShell],
      imports: [RouterOutlet],
      providers: [provideRouter([]), { provide: ReportsI18nService, useValue: { start } }],
    });
    const fixture = TestBed.createComponent(ReportsShell);
    fixture.detectChanges();
    expect(start).toHaveBeenCalledTimes(1);
    const scope = (fixture.nativeElement as HTMLElement).querySelector(`.${REPORTS_STYLE_SCOPE_CLASS}`);
    expect(scope?.querySelector('router-outlet')).toBeTruthy();
    expect(fixture.componentInstance.scopeClass).toBe(REPORTS_STYLE_SCOPE_CLASS);
  });
});

describe('App (local development root)', () => {
  it('is only the router outlet', () => {
    TestBed.configureTestingModule({ declarations: [App], imports: [RouterOutlet], providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('router-outlet')).toBeTruthy();
  });
});
