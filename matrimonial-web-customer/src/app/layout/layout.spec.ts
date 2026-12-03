import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { NavigationEnd, Router } from '@angular/router';
import { RouAppDialogService, RouThemeService } from 'rou-shared-lib';
import { BehaviorSubject, Subject, of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { User } from '../core/models/auth.models';
import { AuthService } from '../core/services/auth.service';
import { NotificationsService } from '../features/notifications/notifications.service';
import { createComponent, host, refresh, textOf } from '../testing/component-test.utils';
import { BottomNav } from './bottom-nav/bottom-nav';
import { Header } from './header/header';
import { Layout } from './layout';
import { Sidebar } from './sidebar/sidebar';
import { BOTTOM_NAV_ITEMS, NAV_SECTIONS } from './nav-items.constants';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

@Component({ template: '' })
class BlankPage {}

describe('Layout', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('toggles the sidebar rail and the mobile drawer', () => {
    const fixture = createComponent(Layout);
    const layout = fixture.componentInstance;
    refresh(fixture);
    expect(layout.collapsed).toBe(false);
    layout.toggleSidebar();
    refresh(fixture);
    expect(host(fixture).querySelector('.main-content')?.classList.contains('sidebar-collapsed')).toBe(true);
    layout.openMobile();
    refresh(fixture);
    expect(host(fixture).querySelector('.mobile-overlay')).not.toBeNull();
    (host(fixture).querySelector('.mobile-overlay') as HTMLButtonElement).click();
    expect(layout.mobileOpen).toBe(false);
  });

  it('closes the drawer on Escape and after every navigation', () => {
    const events = new Subject<unknown>();
    const fixture = createComponent(Layout, { providers: [{ provide: Router, useValue: { events, url: '/', createUrlTree: vi.fn(), serializeUrl: vi.fn(() => '/') } }] });
    const layout = fixture.componentInstance;
    refresh(fixture);
    layout.openMobile();
    events.next({});
    expect(layout.mobileOpen).toBe(true);
    events.next(new NavigationEnd(1, '/a', '/a'));
    expect(layout.mobileOpen).toBe(false);
    layout.openMobile();
    refresh(fixture);
    host(fixture).querySelector('.layout-wrapper')?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(layout.mobileOpen).toBe(false);
  });

  it('has a skip link to the main content', () => {
    const fixture = createComponent(Layout);
    refresh(fixture);
    expect(host(fixture).querySelector('.skip-link')?.getAttribute('href')).toBe('#main-content');
    expect(host(fixture).querySelector('#main-content')).not.toBeNull();
  });
});

describe('Sidebar', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    localStorage.clear();
  });

  it('lists every section and link of the menu with translated labels', () => {
    const fixture = createComponent(Sidebar);
    refresh(fixture);
    const labels = Array.from(host(fixture).querySelectorAll('.nav-label')).map(textOf);
    expect(labels).toHaveLength(NAV_SECTIONS.flatMap((s) => s.items).length);
    expect(labels).toContain('Home');
    expect(host(fixture).querySelectorAll('.nav-section')).toHaveLength(NAV_SECTIONS.length);
  });

  it('shows only icons in the collapsed rail, but full labels in the mobile drawer', () => {
    const fixture = createComponent(Sidebar);
    const sidebar = fixture.componentInstance;
    sidebar.collapsed = true;
    refresh(fixture);
    expect(sidebar.rail).toBe(true);
    expect(host(fixture).querySelector('.nav-label')).toBeNull();
    expect(host(fixture).querySelector('.nav-item')?.getAttribute('aria-label')).toBeTruthy();
    sidebar.mobileOpen = true;
    refresh(fixture);
    expect(sidebar.rail).toBe(false);
    expect(host(fixture).querySelector('.nav-label')).not.toBeNull();
  });

  it('emits collapse and close requests, and tracks by id and path', async () => {
    const fixture = createComponent(Sidebar, { routes: [{ path: '**', component: BlankPage }] });
    const sidebar = fixture.componentInstance;
    const collapse = vi.fn();
    const close = vi.fn();
    sidebar.toggleCollapse.subscribe(collapse);
    sidebar.closeMobile.subscribe(close);
    refresh(fixture);
    (host(fixture).querySelector('.collapse-btn--desktop') as HTMLButtonElement).click();
    (host(fixture).querySelector('.mobile-close-btn') as HTMLButtonElement).click();
    (host(fixture).querySelector('.nav-item') as HTMLElement).click();
    expect(collapse).toHaveBeenCalledTimes(1);
    expect(close).toHaveBeenCalledTimes(2);
    expect(sidebar.trackSection(0, NAV_SECTIONS[0])).toBe('main');
    expect(sidebar.trackItem(0, NAV_SECTIONS[0].items[0])).toBe('/home');
    // The menu link started a navigation: let it finish before the test bed is torn down.
    await fixture.whenStable();
  });

  it('the rail brand button expands the sidebar', () => {
    const fixture = createComponent(Sidebar);
    const expand = vi.fn();
    fixture.componentInstance.toggleCollapse.subscribe(expand);
    fixture.componentInstance.collapsed = true;
    refresh(fixture);
    (host(fixture).querySelector('.brand-rail-btn') as HTMLButtonElement).click();
    expect(expand).toHaveBeenCalled();
  });
});

describe('Header', () => {
  const USER: User = { id: 'u', role: 'CUSTOMER', mustChangePassword: false, name: 'Asha Rao', email: 'asha@example.com' };
  let user$: BehaviorSubject<User | null>;
  let unread$: BehaviorSubject<number>;
  const auth = { user$: undefined as unknown, logout: vi.fn() };
  const notifications = { unread$: undefined as unknown, start: vi.fn() };
  const dialog = { confirm: vi.fn() };

  function open() {
    const fixture = createComponent(Header, {
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: NotificationsService, useValue: notifications },
        { provide: RouAppDialogService, useValue: dialog },
      ],
    });
    refresh(fixture);
    return fixture;
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    localStorage.clear();
    user$ = new BehaviorSubject<User | null>(USER);
    unread$ = new BehaviorSubject(0);
    auth.user$ = user$.asObservable();
    auth.logout.mockReset();
    notifications.unread$ = unread$.asObservable();
    notifications.start.mockReset();
    dialog.confirm.mockReset();
  });

  it('starts the notification polling and shows the brand name when the URL matches no menu item', () => {
    const fixture = open();
    expect(notifications.start).toHaveBeenCalled();
    expect(textOf(host(fixture).querySelector('[data-testid="header-title"]'))).toBeTruthy();
  });

  it('shows the signed-in member\'s name and initial', () => {
    const fixture = open();
    expect(textOf(host(fixture).querySelector('.user-avatar'))).toBe('A');
    expect(textOf(host(fixture).querySelector('.user-name'))).toBe('Asha Rao');
    const header = fixture.componentInstance;
    expect(header.displayName({ ...USER, name: undefined })).toBe('asha@example.com');
    expect(header.displayName(null)).toBe('');
    expect(header.initial(null)).toBe('');
  });

  it('hides the profile menu when signed out', () => {
    user$.next(null);
    const fixture = open();
    expect(host(fixture).querySelector('[data-testid="user-menu"]')).toBeNull();
  });

  it('shows the unread count on the bell, capped at 99+', () => {
    unread$.next(5);
    const fixture = open();
    expect(textOf(host(fixture).querySelector('.bell-badge'))).toBe('5');
    unread$.next(250);
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('.bell-badge'))).toBe('99+');
    unread$.next(0);
    refresh(fixture);
    expect(host(fixture).querySelector('.bell-badge')).toBeNull();
  });

  it('opens one menu at a time and closes on Escape', () => {
    const fixture = open();
    const header = fixture.componentInstance;
    (host(fixture).querySelector('[data-testid="user-menu"]') as HTMLButtonElement).click();
    refresh(fixture);
    expect(host(fixture).querySelector('.user-panel')).not.toBeNull();
    (host(fixture).querySelector('[data-testid="theme-picker"]') as HTMLButtonElement).click();
    refresh(fixture);
    expect(host(fixture).querySelector('.user-panel')).toBeNull();
    expect(host(fixture).querySelectorAll('.theme-option').length).toBeGreaterThan(1);
    header.onEscape();
    refresh(fixture);
    expect(host(fixture).querySelector('.theme-panel')).toBeNull();
  });

  it('closes an open menu on a click outside the header, but not inside', () => {
    const fixture = open();
    const header = fixture.componentInstance;
    header.toggleUserMenu();
    header.onDocumentClick({ target: host(fixture) } as unknown as Event);
    expect(header.userMenuOpen).toBe(true);
    header.onDocumentClick({ target: document.body } as unknown as Event);
    expect(header.userMenuOpen).toBe(false);
    header.onDocumentClick({ target: document.body } as unknown as Event);
    expect(header.themeMenuOpen).toBe(false);
  });

  it('picks a colour theme through the shared theme service and closes the picker', () => {
    const fixture = open();
    const header = fixture.componentInstance;
    const setTheme = vi.spyOn(TestBed.inject(RouThemeService), 'setTheme');
    header.toggleThemeMenu();
    const id = header.themes[1].id;
    header.selectTheme(id);
    expect(setTheme).toHaveBeenCalledWith(id);
    expect(header.themeMenuOpen).toBe(false);
    expect(header.trackTheme(0, { id: 'x' })).toBe('x');
  });

  it('emits menuClick for the mobile menu button', () => {
    const fixture = open();
    const clicked = vi.fn();
    fixture.componentInstance.menuClick.subscribe(clicked);
    (host(fixture).querySelector('.menu-btn') as HTMLButtonElement).click();
    expect(clicked).toHaveBeenCalled();
  });

  it('toggles dark mode from the profile menu', () => {
    const fixture = open();
    const toggle = vi.spyOn(TestBed.inject(RouThemeService), 'toggle');
    fixture.componentInstance.toggleUserMenu();
    refresh(fixture);
    (host(fixture).querySelector('.menu-item--toggle') as HTMLButtonElement).click();
    expect(toggle).toHaveBeenCalled();
  });

  it('asks for confirmation before logging out, and signs out only when confirmed', () => {
    const fixture = open();
    dialog.confirm.mockReturnValueOnce(of(false));
    fixture.componentInstance.logout();
    expect(dialog.confirm).toHaveBeenCalledWith(expect.objectContaining({ variant: 'danger' }));
    expect(auth.logout).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    fixture.componentInstance.logout();
    expect(auth.logout).toHaveBeenCalledTimes(1);
  });

  it('the logout menu item starts the confirmation', () => {
    dialog.confirm.mockReturnValue(of(true));
    const fixture = open();
    fixture.componentInstance.toggleUserMenu();
    refresh(fixture);
    (host(fixture).querySelector('[data-testid="logout"]') as HTMLButtonElement).click();
    expect(auth.logout).toHaveBeenCalled();
  });

  it('badge text is the count up to the cap', () => {
    const header = open().componentInstance;
    expect(header.badge(99)).toBe('99');
    expect(header.badge(100)).toBe('99+');
    expect(header.i18n.logout).toContain('logout');
  });

  it('the title follows navigation to a menu item', async () => {
    const fixture = createComponent(Header, {
      routes: [{ path: 'home', component: BlankPage }],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: NotificationsService, useValue: notifications },
        { provide: RouAppDialogService, useValue: dialog },
      ],
    });
    refresh(fixture);
    const keys: (string | null)[] = [];
    fixture.componentInstance.titleKey$.subscribe((k) => keys.push(k));
    await TestBed.inject(Router).navigateByUrl('/home');
    expect(keys).toEqual([null, 'customerApp.nav.items.home']);
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('[data-testid="header-title"]'))).toBe('Home');
  });
});

describe('BottomNav', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('lists the five main screens, in the mobile app\'s tab order, with translated labels', () => {
    const fixture = createComponent(BottomNav);
    refresh(fixture);
    const labels = Array.from(host(fixture).querySelectorAll('.bottom-nav__label')).map(textOf);
    expect(labels).toEqual(['Home', 'Search', 'Interests', 'Messages', 'Profile']);
    expect(labels).toHaveLength(BOTTOM_NAV_ITEMS.length);
    const links = Array.from(host(fixture).querySelectorAll('a')).map((a) => a.getAttribute('href'));
    expect(links).toEqual(['/home', '/search', '/interests', '/messages', '/profile']);
  });

  it('is a labelled navigation landmark and keeps the less-used screens in the sidebar', () => {
    const fixture = createComponent(BottomNav);
    refresh(fixture);
    expect(host(fixture).querySelector('nav')?.getAttribute('aria-label')).toBe('Main navigation');
    expect(BOTTOM_NAV_ITEMS.map((item) => item.path)).not.toContain('/settings');
  });

  it('is part of the signed-in shell', () => {
    const fixture = createComponent(Layout, { declarations: [BottomNav, Sidebar, Header] });
    refresh(fixture);
    expect(host(fixture).querySelector('app-bottom-nav')).not.toBeNull();
  });
});
