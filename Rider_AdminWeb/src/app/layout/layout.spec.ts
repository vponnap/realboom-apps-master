import { TestBed } from '@angular/core/testing';
import { NavigationCancel, NavigationEnd, NavigationError, NavigationStart, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { ScreenViewReporter } from '../shared/services/screen-view-reporter.service';
import { Layout } from './layout';

describe('Layout', () => {
  const events = new Subject<unknown>();
  const reporter = { start: vi.fn() };

  beforeEach(() => {
    reporter.start.mockClear();
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: { events } },
        { provide: ScreenViewReporter, useValue: reporter },
      ],
    });
  });

  function create(): Layout {
    const layout = TestBed.runInInjectionContext(() => new Layout(TestBed.inject(Router), TestBed.inject(ScreenViewReporter)));
    layout.ngOnInit();
    return layout;
  }

  it('starts screen-view reporting once the layout is shown', () => {
    create();
    expect(reporter.start).toHaveBeenCalledTimes(1);
  });

  it('shows the route loader between navigation start and end, and sets title and crumbs', () => {
    const layout = create();
    layout.mobileOpen = true;
    events.next(new NavigationStart(1, '/drivers'));
    expect(layout.routeLoading).toBe(true);
    events.next(new NavigationEnd(1, '/drivers', '/drivers/42'));
    expect(layout.routeLoading).toBe(false);
    expect(layout.pageTitle).toBe('Driver Management');
    expect(layout.breadcrumbs.map((c) => c.label)).toEqual(['Management', 'Drivers']);
    expect(layout.mobileOpen).toBe(false);
  });

  it('falls back to the default title for an unknown route', () => {
    const layout = create();
    events.next(new NavigationEnd(2, '/nowhere', '/nowhere'));
    expect(layout.pageTitle).toBe('BEST RIDE Admin');
    expect(layout.breadcrumbs).toEqual([]);
  });

  it('hides the loader when navigation is cancelled or fails', () => {
    const layout = create();
    events.next(new NavigationStart(3, '/rides'));
    events.next(new NavigationCancel(3, '/rides', 'x'));
    expect(layout.routeLoading).toBe(false);
    events.next(new NavigationStart(4, '/rides'));
    events.next(new NavigationError(4, '/rides', new Error('x')));
    expect(layout.routeLoading).toBe(false);
  });

  it('toggles the sidebar and the mobile drawer', () => {
    const layout = create();
    layout.toggleSidebar();
    expect(layout.collapsed).toBe(true);
    layout.toggleSidebar();
    expect(layout.collapsed).toBe(false);
    layout.openMobile();
    expect(layout.mobileOpen).toBe(true);
    layout.closeMobile();
    expect(layout.mobileOpen).toBe(false);
  });
});
