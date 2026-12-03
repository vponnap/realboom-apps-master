import { TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountCentreTabs } from '../shared/account-centre/account-centre-tabs';
import { App } from '../app';
import { AuthService } from '../core/services/auth.service';
import { BrandingService } from '../core/services/branding.service';
import { createComponent, host, refresh, textOf } from '../testing/component-test.utils';
import { Help } from './help/help';
import { Legal } from './legal/legal';
import { MemberCard } from './members/card/member-card';
import { ConnectionsService } from './connections/connections.service';
import { InterestsService } from './interests/interests.service';
import { of, throwError } from 'rxjs';
import { RouNotificationService } from 'rou-shared-lib';
import { MemberSummary } from './members/members.models';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

describe('Help', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('lists the common questions and the configured contact channels', () => {
    const fixture = createComponent(Help);
    refresh(fixture);
    expect(host(fixture).querySelectorAll('details.faq__item').length).toBe(fixture.componentInstance.faqKeys.length);
    expect(textOf(host(fixture).querySelector('details summary span'))).not.toMatch(/^customerApp\./);
  });

  it('shows how to reach support when the branding has contact details', () => {
    TestBed.resetTestingModule();
    brandBeforeCreate({ supportEmail: 'help@acme.test', supportPhone: '+91 98765 43210', supportWhatsapp: '+91 98765 43210' });
    const fixture = createComponent(Help);
    refresh(fixture);
    const hrefs = Array.from(host(fixture).querySelectorAll('.contact__row')).map((a) => a.getAttribute('href'));
    expect(hrefs).toEqual(['mailto:help@acme.test', 'tel:+919876543210', 'https://wa.me/919876543210']);
    expect(host(fixture).querySelector('.contact__row[target="_blank"]')).not.toBeNull();
  });
});

/** Branding must be replaced before the component reads it in its constructor. */
function brandBeforeCreate(extra: Record<string, string>): void {
  TestBed.configureTestingModule({
    providers: [{ provide: BrandingService, useValue: { branding: { appName: 'Acme', tagline: 't', poweredBy: 'p', logoImagePath: 'logo.png', favicon: 'fav.png', ...extra } } }],
  });
}

describe('Legal', () => {
  let signedIn: boolean;

  function open(doc: string) {
    TestBed.resetTestingModule();
    brandBeforeCreate({ legalName: 'Acme Pvt Ltd' });
    const fixture = createComponent(Legal, {
      providers: [
        { provide: ActivatedRoute, useValue: { snapshot: { data: { doc } } } },
        { provide: AuthService, useValue: { get currentUser() { return signedIn ? { id: 'u' } : null; } } },
      ],
    });
    refresh(fixture);
    return fixture;
  }

  beforeEach(() => (signedIn = false));

  it('renders the Terms with the company name and numbered sections', () => {
    const fixture = open('terms');
    expect(fixture.componentInstance.kind).toBe('terms');
    expect(textOf(host(fixture).querySelector('h1'))).toBe('Terms of Use');
    expect(textOf(host(fixture).querySelector('.legal__intro'))).toContain('Acme Pvt Ltd');
    const headings = Array.from(host(fixture).querySelectorAll('.legal__section h2')).map(textOf);
    expect(headings[0]).toMatch(/^1\. /);
    expect(headings.length).toBe(fixture.componentInstance.doc.sections.length);
    expect(fixture.componentInstance.otherPath).toBe('/legal/privacy');
  });

  it('renders the Privacy Policy and links back to the Terms', () => {
    const fixture = open('privacy');
    expect(fixture.componentInstance.kind).toBe('privacy');
    expect(textOf(host(fixture).querySelector('h1'))).toContain('Privacy');
    expect(fixture.componentInstance.otherPath).toBe('/legal/terms');
  });

  it('goes back to the login page for a visitor and to settings for a member', () => {
    expect(open('terms').componentInstance.backPath).toBe('/login');
    signedIn = true;
    expect(open('terms').componentInstance.backPath).toBe('/settings');
  });

  it('jumps to a section without navigating', () => {
    const fixture = open('terms');
    const target = host(fixture).querySelector('#section-2') as HTMLElement;
    target.scrollIntoView = vi.fn();
    document.body.appendChild(host(fixture));
    const event = new Event('click', { cancelable: true });
    fixture.componentInstance.jump(event, 1);
    expect(event.defaultPrevented).toBe(true);
    expect(target.scrollIntoView).toHaveBeenCalled();
    host(fixture).remove();
  });
});

describe('MemberCard', () => {
  const member: MemberSummary = { profileId: 'p/1', fullName: 'Ravi Kumar', age: 31, place: 'Pune, MH', community: 'Iyer', photoId: null };
  beforeEach(() => TestBed.resetTestingModule());

  it('shows the member\'s name, age, place and community', () => {
    const fixture = createComponent(MemberCard);
    fixture.componentRef.setInput('member', member);
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('.member__name'))).toBe('Ravi Kumar, 31');
    expect(textOf(host(fixture).querySelector('.member__place'))).toBe('Pune, MH');
    expect(textOf(host(fixture).querySelector('.cu-chip'))).toBe('Iyer');
    expect(host(fixture).querySelector('.member__dismiss')).toBeNull();
  });

  it('omits the optional parts', () => {
    const fixture = createComponent(MemberCard);
    fixture.componentRef.setInput('member', { ...member, age: 0, place: '', community: null });
    refresh(fixture);
    expect(host(fixture).querySelector('.member__age')).toBeNull();
    expect(host(fixture).querySelector('.member__place')).toBeNull();
    expect(host(fixture).querySelector('.member__body')).toBeNull();
  });

  it('offers a "not interested" button that reports the member and can be disabled', () => {
    const fixture = createComponent(MemberCard);
    fixture.componentRef.setInput('member', member);
    fixture.componentRef.setInput('dismissible', true);
    const dismissed = vi.fn();
    fixture.componentInstance.dismissed.subscribe(dismissed);
    refresh(fixture);
    const button = host(fixture).querySelector('.member__dismiss') as HTMLButtonElement;
    button.click();
    expect(dismissed).toHaveBeenCalledWith(member);
    fixture.componentRef.setInput('busy', true);
    refresh(fixture);
    expect(button.disabled).toBe(true);
  });
});

describe('MemberCard actions', () => {
  const member: MemberSummary = { profileId: 'p/1', fullName: 'Ravi Kumar', age: 31, place: 'Pune, MH', community: 'Iyer', photoId: null, matchPercent: 88 };
  const interests = { send: vi.fn() };
  const connections = { favorite: vi.fn(), unfavorite: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };

  function open() {
    TestBed.resetTestingModule();
    const fixture = createComponent(MemberCard, {
      providers: [
        { provide: InterestsService, useValue: interests },
        { provide: ConnectionsService, useValue: connections },
        { provide: RouNotificationService, useValue: toast },
      ],
    });
    fixture.componentRef.setInput('member', member);
    refresh(fixture);
    return fixture;
  }
  const click = (fixture: ReturnType<typeof open>, testId: string) =>
    (host(fixture).querySelector(`[data-testid="${testId}"]`) as HTMLButtonElement).click();

  beforeEach(() => {
    for (const m of [interests.send, connections.favorite, connections.unfavorite, toast.success, toast.error]) m.mockReset();
  });

  it('shows how well the profile matches, only when that is known', () => {
    const fixture = open();
    expect(textOf(host(fixture).querySelector('[data-testid="match"]'))).toContain('88% match');
    fixture.componentRef.setInput('member', { ...member, matchPercent: null });
    refresh(fixture);
    expect(host(fixture).querySelector('[data-testid="match"]')).toBeNull();
    fixture.componentRef.setInput('member', { ...member, matchPercent: 0 });
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('[data-testid="match"]'))).toContain('0% match');
  });

  it('sends an interest in one tap, confirms it and does not send twice', () => {
    interests.send.mockReturnValue(of({}));
    const fixture = open();
    click(fixture, 'send-interest');
    refresh(fixture);
    expect(interests.send).toHaveBeenCalledWith('p/1');
    expect(toast.success).toHaveBeenCalledWith('Interest sent.');
    const button = host(fixture).querySelector('[data-testid="send-interest"]') as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    expect(button.getAttribute('aria-pressed')).toBe('true');
    expect(button.getAttribute('aria-label')).toBe('Interest sent');
    fixture.componentInstance.sendInterest();
    expect(interests.send).toHaveBeenCalledTimes(1);
  });

  it('tells the member when the interest could not be sent and lets them try again', () => {
    interests.send.mockReturnValueOnce(throwError(() => new Error('down')));
    const fixture = open();
    click(fixture, 'send-interest');
    refresh(fixture);
    expect(toast.error).toHaveBeenCalled();
    expect(fixture.componentInstance.interestSent).toBe(false);
    expect((host(fixture).querySelector('[data-testid="send-interest"]') as HTMLButtonElement).disabled).toBe(false);
  });

  it('ignores a second interest tap while one is being sent', () => {
    interests.send.mockReturnValue({ subscribe: vi.fn() });
    const fixture = open();
    fixture.componentInstance.sendInterest();
    fixture.componentInstance.sendInterest();
    expect(interests.send).toHaveBeenCalledTimes(1);
  });

  it('saves to favourites and takes the member out again on the second tap', () => {
    connections.favorite.mockReturnValue(of(undefined));
    connections.unfavorite.mockReturnValue(of(undefined));
    const fixture = open();
    click(fixture, 'save-member');
    refresh(fixture);
    expect(connections.favorite).toHaveBeenCalledWith('p/1');
    expect(toast.success).toHaveBeenLastCalledWith('Added to your favourites.');
    expect((host(fixture).querySelector('[data-testid="save-member"]') as HTMLButtonElement).getAttribute('aria-pressed')).toBe('true');
    click(fixture, 'save-member');
    refresh(fixture);
    expect(connections.unfavorite).toHaveBeenCalledWith('p/1');
    expect(toast.success).toHaveBeenLastCalledWith('Removed from your favourites.');
    expect(fixture.componentInstance.saved).toBe(false);
  });

  it('reports a failed save and keeps the state as it was', () => {
    connections.favorite.mockReturnValue(throwError(() => new Error('down')));
    const fixture = open();
    click(fixture, 'save-member');
    expect(toast.error).toHaveBeenCalled();
    expect(fixture.componentInstance.saved).toBe(false);
    expect(fixture.componentInstance.saving).toBe(false);
  });

  it('ignores a second save tap while one is running', () => {
    connections.favorite.mockReturnValue({ subscribe: vi.fn() });
    const fixture = open();
    fixture.componentInstance.toggleSaved();
    fixture.componentInstance.toggleSaved();
    expect(connections.favorite).toHaveBeenCalledTimes(1);
  });
});

describe('AccountCentreTabs', () => {
  beforeEach(() => TestBed.resetTestingModule());

  it('marks the open tab as active', () => {
    const fixture = createComponent(AccountCentreTabs);
    fixture.componentRef.setInput('active', 'preferences');
    refresh(fixture);
    const tabs = Array.from(host(fixture).querySelectorAll('.centre-tabs__item'));
    expect(tabs.map((t) => t.classList.contains('active'))).toEqual([false, true, false]);
    fixture.componentRef.setInput('active', 'account');
    refresh(fixture);
    expect(host(fixture).querySelectorAll('.centre-tabs__item')[2].classList.contains('active')).toBe(true);
  });
});

describe('App', () => {
  beforeEach(() => {
    TestBed.resetTestingModule();
    document.head.querySelectorAll("link[rel='icon']").forEach((l) => l.remove());
  });

  it('applies the branding to the tab title and favicon', () => {
    const icon = document.createElement('link');
    icon.rel = 'icon';
    document.head.appendChild(icon);
    brandBeforeCreate({ appName: 'Acme Matrimony', favicon: 'acme.png' });
    const fixture = createComponent(App);
    refresh(fixture);
    expect(document.title).toContain('Acme Matrimony');
    expect(icon.getAttribute('href')).toContain('acme.png');
    expect(host(fixture).querySelector('rou-toast-host')).not.toBeNull();
    expect(host(fixture).querySelector('router-outlet')).not.toBeNull();
    icon.remove();
  });

  it('does not fail when the page has no favicon link', () => {
    brandBeforeCreate({ appName: 'Acme' });
    expect(() => createComponent(App)).not.toThrow();
  });
});
