import { TestBed } from '@angular/core/testing';
import { NavigationEnd, NavigationStart, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { Layout } from './layout';
import { SHELL_I18N } from './shell.constants';

describe('Layout', () => {
  let events: Subject<unknown>;
  let layout: Layout;

  beforeEach(() => {
    events = new Subject();
    TestBed.configureTestingModule({ providers: [{ provide: Router, useValue: { events } }] });
    layout = TestBed.runInInjectionContext(() => new Layout());
    layout.ngOnInit();
  });
  afterEach(() => TestBed.resetTestingModule());

  it('starts expanded with the drawer closed', () => {
    expect(layout.collapsed).toBe(false);
    expect(layout.mobileOpen).toBe(false);
    expect(layout.i18n).toBe(SHELL_I18N);
  });

  it('toggles the sidebar rail', () => {
    layout.toggleSidebar();
    expect(layout.collapsed).toBe(true);
    layout.toggleSidebar();
    expect(layout.collapsed).toBe(false);
  });

  it('opens and closes the mobile drawer', () => {
    layout.openMobile();
    expect(layout.mobileOpen).toBe(true);
    layout.closeMobile();
    expect(layout.mobileOpen).toBe(false);
  });

  it('closes the drawer when a navigation ends, but not when one starts', () => {
    layout.openMobile();
    events.next(new NavigationStart(1, '/x'));
    expect(layout.mobileOpen).toBe(true);
    events.next(new NavigationEnd(1, '/x', '/x'));
    expect(layout.mobileOpen).toBe(false);
  });
});
