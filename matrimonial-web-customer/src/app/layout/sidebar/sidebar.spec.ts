import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { User } from '../../core/models/auth.models';
import { AuthService } from '../../core/services/auth.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { NAV_SECTIONS } from '../nav-items.constants';
import { SIDEBAR_PINNED_MAX } from './sidebar-state.constants';
import { Sidebar } from './sidebar';

vi.setConfig({ testTimeout: 30_000 });

@Component({ template: '' })
class BlankPage {}

const USER: User = { id: 'u-1', role: 'CUSTOMER', mustChangePassword: false, name: 'Asha Rao', email: 'asha@example.com' };

describe('Sidebar menu', () => {
  let user$: BehaviorSubject<User | null>;

  function open(): ComponentFixture<Sidebar> {
    const fixture = createComponent(Sidebar, {
      providers: [{ provide: AuthService, useValue: { user$: user$.asObservable() } }],
      routes: [{ path: '**', component: BlankPage }],
    });
    refresh(fixture);
    return fixture;
  }

  const labels = (f: ComponentFixture<Sidebar>) => Array.from(host(f).querySelectorAll('.nav-item .nav-label')).map(textOf);
  const search = (f: ComponentFixture<Sidebar>) => host(f).querySelector('.sidebar-search__input') as HTMLInputElement;
  const type = (f: ComponentFixture<Sidebar>, text: string) => {
    search(f).value = text;
    search(f).dispatchEvent(new Event('input'));
    refresh(f);
  };
  const key = (target: Element, name: string) => {
    const event = new KeyboardEvent('keydown', { key: name, bubbles: true, cancelable: true });
    target.dispatchEvent(event);
    return event;
  };
  const go = async (f: ComponentFixture<Sidebar>, url: string) => {
    await TestBed.inject(Router).navigateByUrl(url);
    refresh(f);
  };
  const pinButton = (f: ComponentFixture<Sidebar>, label: string) =>
    Array.from(host(f).querySelectorAll('.nav-row')).find((row) => textOf(row.querySelector('.nav-label')) === label)?.querySelector('.nav-pin') as HTMLButtonElement;

  beforeEach(() => {
    TestBed.resetTestingModule();
    localStorage.clear();
    user$ = new BehaviorSubject<User | null>(USER);
  });

  afterEach(() => vi.restoreAllMocks());

  describe('search', () => {
    it('narrows the pages by label, marks the match and hides sections without a match', () => {
      const fixture = open();
      type(fixture, 'view');
      expect(labels(fixture)).toEqual(['Profile viewers']);
      expect(textOf(host(fixture).querySelector('mark.nav-match'))).toBe('view');
      expect(host(fixture).querySelectorAll('.nav-section')).toHaveLength(1);
      expect(fixture.componentInstance.searching).toBe(true);
      expect(fixture.componentInstance.resultCount).toBe(1);
    });

    it('also matches the name of the section, in any order of words', () => {
      const fixture = open();
      type(fixture, 'more settings');
      expect(labels(fixture)).toEqual(['Settings']);
    });

    it('announces how many pages were found and says so when there are none', () => {
      const fixture = open();
      type(fixture, 'p');
      expect(textOf(host(fixture).querySelector('p.visually-hidden[role="status"]'))).toMatch(/pages found/);
      type(fixture, 'zzzz');
      expect(textOf(host(fixture).querySelector('.nav-empty'))).toBe('No pages match your search.');
      expect(labels(fixture)).toEqual([]);
    });

    it('clears with the button (and puts focus back in the box) and with Escape', () => {
      const fixture = open();
      type(fixture, 'view');
      (host(fixture).querySelector('.sidebar-search__clear') as HTMLButtonElement).click();
      refresh(fixture);
      expect(search(fixture).value).toBe('');
      expect(document.activeElement).toBe(search(fixture));
      expect(labels(fixture)).toHaveLength(NAV_SECTIONS.flatMap((s) => s.items).length);

      type(fixture, 'view');
      const event = key(search(fixture), 'Escape');
      refresh(fixture);
      expect(event.defaultPrevented).toBe(true);
      expect(fixture.componentInstance.searchQuery).toBe('');
      expect(host(fixture).querySelector('.sidebar-search__clear')).toBeNull();
    });

    it('Enter opens the first match, closes the drawer and clears the search', () => {
      const fixture = open();
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
      const close = vi.fn();
      fixture.componentInstance.closeMobile.subscribe(close);
      type(fixture, 'view');
      key(search(fixture), 'Enter');
      expect(navigate).toHaveBeenCalledWith('/viewers');
      expect(close).toHaveBeenCalledTimes(1);
      expect(fixture.componentInstance.searchQuery).toBe('');
    });

    it('Enter with no match does nothing, and other keys are left alone', () => {
      const fixture = open();
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
      type(fixture, 'zzzz');
      expect(key(search(fixture), 'Enter').defaultPrevented).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
      expect(key(search(fixture), 'a').defaultPrevented).toBe(false);
    });

    it('ArrowDown moves focus into the menu, ArrowUp from the first line comes back to the box', () => {
      const fixture = open();
      key(search(fixture), 'ArrowDown');
      const first = document.activeElement as HTMLElement;
      expect(first.classList.contains('nav-section-label')).toBe(true);
      key(first, 'ArrowUp');
      expect(document.activeElement).toBe(search(fixture));
    });

    it('is absent in the icon rail, which never filters', () => {
      const fixture = open();
      type(fixture, 'view');
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      expect(host(fixture).querySelector('.sidebar-search')).toBeNull();
      expect(fixture.componentInstance.searching).toBe(false);
      expect(host(fixture).querySelectorAll('.nav-item')).toHaveLength(NAV_SECTIONS.flatMap((s) => s.items).length);
    });
  });

  describe('sections', () => {
    it('fold and unfold from the section label, with aria-expanded, and remember it per member', () => {
      const fixture = open();
      const label = () => host(fixture).querySelector('[data-section="more"] .nav-section-label') as HTMLButtonElement;
      expect(label().getAttribute('aria-expanded')).toBe('true');
      label().click();
      refresh(fixture);
      expect(label().getAttribute('aria-expanded')).toBe('false');
      expect(host(fixture).querySelector('[data-section="more"] .nav-list')).toBeNull();
      expect(label().querySelector('.is-folded')).not.toBeNull();
      expect(localStorage.getItem('customerApp.sidebar.folded.u-1')).toBe('["more"]');
      label().click();
      refresh(fixture);
      expect(label().getAttribute('aria-expanded')).toBe('true');
    });

    it('come back folded for the same member on the next visit, but not for another member', () => {
      localStorage.setItem('customerApp.sidebar.folded.u-1', '["more"]');
      const fixture = open();
      expect(host(fixture).querySelector('[data-section="more"] .nav-list')).toBeNull();
      user$.next({ ...USER, id: 'u-2' });
      refresh(fixture);
      expect(host(fixture).querySelector('[data-section="more"] .nav-list')).not.toBeNull();
    });

    it('stay open for a search, which looks through folded sections too', () => {
      localStorage.setItem('customerApp.sidebar.folded.u-1', '["more"]');
      const fixture = open();
      type(fixture, 'view');
      expect(labels(fixture)).toEqual(['Profile viewers']);
    });

    it('open by themselves when a page inside them is opened', async () => {
      localStorage.setItem('customerApp.sidebar.folded.u-1', '["more"]');
      const fixture = open();
      await go(fixture, '/viewers');
      expect(host(fixture).querySelector('[data-section="more"] .nav-list')).not.toBeNull();
      expect(localStorage.getItem('customerApp.sidebar.folded.u-1')).toBe('[]');
    });

    it('are all listed in the rail, even a folded one, with a rule between them instead of a title', () => {
      localStorage.setItem('customerApp.sidebar.folded.u-1', '["more"]');
      const fixture = open();
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      expect(host(fixture).querySelector('.nav-section-label')).toBeNull();
      expect(host(fixture).querySelectorAll('.nav-section-rule')).toHaveLength(NAV_SECTIONS.length);
      expect(host(fixture).querySelectorAll('.nav-item')).toHaveLength(NAV_SECTIONS.flatMap((s) => s.items).length);
    });
  });

  describe('active page', () => {
    it('lights the link of the current page, and of the screen a sub-page belongs to', async () => {
      const fixture = open();
      await go(fixture, '/profile/edit');
      const active = host(fixture).querySelector('.nav-item.active') as HTMLElement;
      expect(textOf(active)).toBe('Profile');
      expect(active.getAttribute('aria-current')).toBe('page');
      expect(host(fixture).querySelectorAll('.nav-item[aria-current="page"]')).toHaveLength(1);
      await go(fixture, '/nowhere');
      expect(host(fixture).querySelector('.nav-item.active')).toBeNull();
    });
  });

  describe('pinned pages', () => {
    it('pins a page with its button (without opening it), lists it above the menu and remembers it', () => {
      const fixture = open();
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl');
      const button = pinButton(fixture, 'Profile viewers');
      expect(button.getAttribute('aria-pressed')).toBe('false');
      button.click();
      refresh(fixture);
      expect(navigate).not.toHaveBeenCalled();
      expect(pinButton(fixture, 'Profile viewers').getAttribute('aria-pressed')).toBe('true');
      expect(textOf(host(fixture).querySelector('[data-testid="pinned-pages"] .nav-quick__title'))).toBe('Pinned pages');
      expect(textOf(host(fixture).querySelector('[data-testid="pinned-pages"] a'))).toBe('Profile viewers');
      expect(localStorage.getItem('customerApp.sidebar.pinned.u-1')).toBe('["/viewers"]');
    });

    it('unpins with the same button, and the pinned list disappears when it is empty', () => {
      const fixture = open();
      pinButton(fixture, 'Settings').click();
      refresh(fixture);
      pinButton(fixture, 'Settings').click();
      refresh(fixture);
      expect(host(fixture).querySelector('[data-testid="pinned-pages"]')).toBeNull();
      expect(fixture.componentInstance.isPinned('/settings')).toBe(false);
    });

    it('stops at the limit: the other pin buttons are disabled and say why', () => {
      const fixture = open();
      NAV_SECTIONS.flatMap((s) => s.items).slice(0, SIDEBAR_PINNED_MAX).forEach((item) => {
        fixture.componentInstance.togglePinned(item.path, new Event('click'));
      });
      refresh(fixture);
      expect(fixture.componentInstance.pinnedFull).toBe(true);
      const extra = pinButton(fixture, 'Settings');
      expect(extra.disabled).toBe(true);
      expect(extra.title).toContain(String(SIDEBAR_PINNED_MAX));
      expect(pinButton(fixture, 'Home').disabled).toBe(false);
    });

    it('keeps each member own pins, and ignores a pinned path that is no longer in the menu', () => {
      localStorage.setItem('customerApp.sidebar.pinned.u-1', '["/viewers","/gone"]');
      const fixture = open();
      expect(fixture.componentInstance.pinnedItems.map((i) => i.path)).toEqual(['/viewers']);
      user$.next({ ...USER, id: 'u-2' });
      refresh(fixture);
      expect(fixture.componentInstance.pinnedItems).toEqual([]);
    });

    it('is hidden while searching and in the icon rail, and has no pin buttons in the rail', () => {
      const fixture = open();
      pinButton(fixture, 'Settings').click();
      refresh(fixture);
      type(fixture, 'set');
      expect(host(fixture).querySelector('[data-testid="pinned-pages"]')).toBeNull();
      type(fixture, '');
      expect(host(fixture).querySelector('[data-testid="pinned-pages"]')).not.toBeNull();
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      expect(host(fixture).querySelector('[data-testid="pinned-pages"]')).toBeNull();
      expect(host(fixture).querySelector('.nav-pin')).toBeNull();
    });
  });

  describe('recent pages', () => {
    it('lists the pages opened lately, newest first, at most three, without the one being viewed', async () => {
      const fixture = open();
      for (const url of ['/home', '/search', '/interests', '/messages', '/credits']) await go(fixture, url);
      const recent = Array.from(host(fixture).querySelectorAll('[data-testid="recent-pages"] a')).map(textOf);
      expect(recent).toEqual(['Messages', 'Interests', 'Search']);
      expect(textOf(host(fixture).querySelector('[data-testid="recent-pages"] .nav-quick__title'))).toBe('Recent');
      expect(JSON.parse(localStorage.getItem('customerApp.sidebar.recents.u-1') ?? '[]')).toEqual(['/credits', '/messages', '/interests', '/search', '/home']);
    });

    it('leaves out pinned pages, which already have their own list, and repeated visits', async () => {
      const fixture = open();
      await go(fixture, '/home');
      await go(fixture, '/search');
      await go(fixture, '/home');
      await go(fixture, '/help');
      pinButton(fixture, 'Home').click();
      refresh(fixture);
      expect(Array.from(host(fixture).querySelectorAll('[data-testid="recent-pages"] a')).map(textOf)).toEqual(['Search']);
    });

    it('is hidden while searching and in the icon rail', async () => {
      const fixture = open();
      await go(fixture, '/home');
      await go(fixture, '/help');
      expect(host(fixture).querySelector('[data-testid="recent-pages"]')).not.toBeNull();
      type(fixture, 'set');
      expect(host(fixture).querySelector('[data-testid="recent-pages"]')).toBeNull();
      type(fixture, '');
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      expect(host(fixture).querySelector('[data-testid="recent-pages"]')).toBeNull();
    });

    it('does not record a page that is not in the menu', async () => {
      const fixture = open();
      await go(fixture, '/nowhere');
      expect(localStorage.getItem('customerApp.sidebar.recents.u-1')).toBeNull();
    });
  });

  describe('keyboard', () => {
    const lines = (f: ComponentFixture<Sidebar>) => Array.from(host(f).querySelectorAll<HTMLElement>('a.nav-quick__link, button.nav-section-label, a.nav-item'));

    it('moves down and up through the lines, and Home and End jump to the ends', () => {
      const fixture = open();
      const all = lines(fixture);
      all[0].focus();
      key(all[0], 'ArrowDown');
      expect(document.activeElement).toBe(all[1]);
      key(all[1], 'ArrowUp');
      expect(document.activeElement).toBe(all[0]);
      key(all[1], 'End');
      expect(document.activeElement).toBe(all[all.length - 1]);
      key(all[all.length - 1], 'ArrowDown');
      expect(document.activeElement).toBe(all[all.length - 1]);
      key(all[3], 'Home');
      expect(document.activeElement).toBe(all[0]);
    });

    it('goes through pinned and recent lines first, in the order they are drawn', async () => {
      const fixture = open();
      await go(fixture, '/home');
      await go(fixture, '/help');
      pinButton(fixture, 'Settings').click();
      refresh(fixture);
      const all = lines(fixture);
      expect(all[0].classList.contains('nav-quick__link')).toBe(true);
      expect(textOf(all[0])).toBe('Settings');
      all[0].focus();
      key(all[0], 'ArrowDown');
      expect(document.activeElement).toBe(all[1]);
    });

    it('lets Enter and Space do their normal job on a link or button, and leaves other keys alone', () => {
      const fixture = open();
      const link = host(fixture).querySelector('a.nav-item') as HTMLElement;
      expect(key(link, 'Enter').defaultPrevented).toBe(false);
      expect(key(link, ' ').defaultPrevented).toBe(false);
      expect(key(link, 'Tab').defaultPrevented).toBe(false);
    });

    it('ignores arrow keys from places that are not menu lines (the pin button, the search box)', () => {
      const fixture = open();
      const pin = host(fixture).querySelector('.nav-pin') as HTMLElement;
      expect(key(pin, 'ArrowDown').defaultPrevented).toBe(false);
      expect(key(search(fixture), 'ArrowUp').defaultPrevented).toBe(false);
    });

    it('shows a visible focus ring through the focus-visible styles of the lines (the markup uses real links and buttons)', () => {
      const fixture = open();
      for (const el of lines(fixture)) expect(['A', 'BUTTON']).toContain(el.tagName);
      expect(host(fixture).querySelector('nav.sidebar-nav')).not.toBeNull();
      expect(host(fixture).querySelector('aside.sidebar')?.getAttribute('aria-label')).toContain('navigation');
    });
  });

  describe('storage', () => {
    it('works for the session when storage is blocked', async () => {
      vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
        throw new Error('blocked');
      });
      vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
        throw new Error('full');
      });
      const fixture = open();
      expect(labels(fixture)).toHaveLength(NAV_SECTIONS.flatMap((s) => s.items).length);
      pinButton(fixture, 'Settings').click();
      (host(fixture).querySelector('[data-section="more"] .nav-section-label') as HTMLButtonElement).click();
      await go(fixture, '/home');
      expect(fixture.componentInstance.isPinned('/settings')).toBe(true);
      expect(host(fixture).querySelector('[data-section="more"] .nav-list')).toBeNull();
    });
  });

  describe('member card', () => {
    it('is a compact link to the profile with the initial, the name and a plain role label', () => {
      const fixture = open();
      const card = host(fixture).querySelector('.sidebar-footer a.user-block') as HTMLAnchorElement;
      expect(card.getAttribute('href')).toBe('/profile');
      expect(textOf(card.querySelector('.user-avatar'))).toBe('A');
      expect(textOf(card.querySelector('.user-name'))).toBe('Asha Rao');
      expect(textOf(card.querySelector('.user-role'))).toBe('Member');
      expect(host(fixture).querySelector('.sidebar-footer [data-testid="logout"], .sidebar-footer .logout-btn')).toBeNull();
    });

    it('falls back to the email, and shows just the avatar with a label in the rail', () => {
      user$.next({ ...USER, name: undefined });
      const fixture = open();
      expect(textOf(host(fixture).querySelector('.user-name'))).toBe('asha@example.com');
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      const card = host(fixture).querySelector('a.user-block') as HTMLElement;
      expect(card.classList.contains('centered')).toBe(true);
      expect(card.querySelector('.user-info')).toBeNull();
      expect(card.getAttribute('aria-label')).toBe('Open my profile');
      expect(card.getAttribute('title')).toBe('Open my profile');
    });

    it('is not shown when nobody is signed in, and the display helpers cope with that', () => {
      user$.next(null);
      const fixture = open();
      expect(host(fixture).querySelector('.sidebar-footer')).toBeNull();
      expect(fixture.componentInstance.displayName(null)).toBe('');
      expect(fixture.componentInstance.initial(null)).toBe('');
    });

    it('closes the drawer when the profile link is followed', () => {
      const fixture = open();
      const close = vi.fn();
      fixture.componentInstance.closeMobile.subscribe(close);
      (host(fixture).querySelector('a.user-block') as HTMLElement).click();
      expect(close).toHaveBeenCalledTimes(1);
    });
  });

  describe('rail and drawer', () => {
    it('keeps the collapse and expand buttons, and flips the arrow for right-to-left languages', () => {
      const fixture = open();
      const toggle = vi.fn();
      fixture.componentInstance.toggleCollapse.subscribe(toggle);
      const collapse = host(fixture).querySelector('.collapse-btn--desktop') as HTMLButtonElement;
      expect(collapse.querySelector('i')?.classList.contains('flip-rtl')).toBe(true);
      collapse.click();
      fixture.componentInstance.collapsed = true;
      refresh(fixture);
      (host(fixture).querySelector('.brand-rail-btn') as HTMLButtonElement).click();
      expect(toggle).toHaveBeenCalledTimes(2);
      expect(host(fixture).querySelector('aside')?.classList.contains('collapsed')).toBe(true);
    });

    it('shows full labels, search and pin buttons in the mobile drawer even when collapsed', () => {
      const fixture = open();
      fixture.componentInstance.collapsed = true;
      fixture.componentInstance.mobileOpen = true;
      refresh(fixture);
      expect(fixture.componentInstance.rail).toBe(false);
      expect(host(fixture).querySelector('.sidebar-search')).not.toBeNull();
      expect(host(fixture).querySelector('.nav-pin')).not.toBeNull();
      expect(host(fixture).querySelector('aside')?.classList.contains('mobile-open')).toBe(true);
    });

    it('tracks groups, rows and items by their id or path', () => {
      const fixture = open();
      const sidebar = fixture.componentInstance;
      const group = sidebar.groups[0];
      expect(sidebar.trackSection(0, group)).toBe('main');
      expect(sidebar.trackSection(0, group.section)).toBe('main');
      expect(sidebar.trackItem(0, group.rows[0])).toBe('/home');
      expect(sidebar.trackItem(0, group.rows[0].item)).toBe('/home');
    });
  });
});
