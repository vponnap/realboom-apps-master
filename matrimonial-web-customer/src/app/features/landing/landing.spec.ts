import { TestBed } from '@angular/core/testing';
import { RouReferenceList, RouReferenceOptionsService } from 'rou-shared-lib';
import { BehaviorSubject, of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { BrandingService } from '../../core/services/branding.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Landing } from './landing';
import { LANDING_BROWSE_LIMIT, LANDING_FEATURES, LANDING_PATHS, LANDING_STEPS } from './landing.constants';
import { browseValues } from './landing.helpers';
import { LandingService } from './landing.service';

vi.setConfig({ testTimeout: 30_000 });

const ready = (values: string[]): RouReferenceList => ({ status: 'loaded', values });

describe('browseValues', () => {
  it('keeps the first values of a loaded list, without blanks or repeats', () => {
    expect(browseValues(ready([' Telugu ', '', 'telugu', 'Tamil', 'Hindi']), 2)).toEqual(['Telugu', 'Tamil']);
  });

  it('gives nothing for a list that is loading, failed or missing', () => {
    expect(browseValues({ status: 'loading', values: ['x'] }, 5)).toEqual([]);
    expect(browseValues({ status: 'failed', values: ['x'] }, 5)).toEqual([]);
    expect(browseValues(null, 5)).toEqual([]);
  });
});

describe('LandingService', () => {
  beforeEach(() => TestBed.resetTestingModule());

  function service(lists: Record<string, RouReferenceList>, registrationEnabled = true): LandingService {
    TestBed.configureTestingModule({
      providers: [
        { provide: RouReferenceOptionsService, useValue: { list$: (category: string) => of(lists[category] ?? { status: 'failed', values: [] }) } },
        { provide: SelfRegistrationConfigService, useValue: { features: () => of({ registrationEnabled }) } },
      ],
    });
    return TestBed.inject(LandingService);
  }

  it('builds the groups that have values, capped, and leaves the empty ones out', () => {
    const many = Array.from({ length: LANDING_BROWSE_LIMIT + 5 }, (_, i) => `Tongue ${i}`);
    let groups: { category: string; values: string[] }[] = [];
    service({ MOTHER_TONGUE: ready(many), RELIGION: ready(['Hindu']), COMMUNITY: { status: 'loading', values: [] } })
      .browseGroups$()
      .subscribe((g) => (groups = g));
    expect(groups.map((g) => g.category)).toEqual(['MOTHER_TONGUE', 'RELIGION']);
    expect(groups[0].values.length).toBe(LANDING_BROWSE_LIMIT);
  });

  it('passes on whether sign-up is offered', () => {
    let offered: boolean | undefined;
    service({}, false).registrationOffered$().subscribe((v) => (offered = v));
    expect(offered).toBe(false);
  });
});

describe('Landing', () => {
  let offered$: BehaviorSubject<boolean>;

  function open(groups = [{ category: 'MOTHER_TONGUE', titleKey: 'customerApp.landing.browse.motherTongue', icon: 'bi-translate', values: ['Telugu', 'Tamil'] }], branding: Record<string, string> = {}) {
    TestBed.resetTestingModule();
    offered$ = new BehaviorSubject(true);
    const fixture = createComponent(Landing, {
      providers: [
        { provide: LandingService, useValue: { registrationOffered$: () => offered$, browseGroups$: () => of(groups) } },
        { provide: BrandingService, useValue: { branding: { appName: 'Acme', tagline: 'Find love', poweredBy: 'p', logoImagePath: 'logo.png', favicon: 'f.png', ...branding } } },
      ],
    });
    refresh(fixture);
    return fixture;
  }

  const q = (el: HTMLElement, id: string) => el.querySelector(`[data-testid="${id}"]`);

  beforeEach(() => TestBed.resetTestingModule());

  it('links Login to the sign-in page and Register free to sign-up', () => {
    const el = host(open());
    expect(q(el, 'landing-login')?.getAttribute('href')).toBe(LANDING_PATHS.login);
    expect(q(el, 'landing-login-hero')?.getAttribute('href')).toBe(LANDING_PATHS.login);
    expect(q(el, 'landing-register-top')?.getAttribute('href')).toBe(LANDING_PATHS.register);
    expect(q(el, 'landing-register-hero')?.getAttribute('href')).toBe(LANDING_PATHS.register);
    expect(q(el, 'landing-quick-join')?.getAttribute('href')).toBe(LANDING_PATHS.register);
    expect(textOf(q(el, 'landing-login'))).toBe('Login');
  });

  it('hides sign-up when the deployment does not offer it and sends "get started" to sign-in', () => {
    const fixture = open();
    offered$.next(false);
    refresh(fixture);
    const el = host(fixture);
    expect(q(el, 'landing-register-top')).toBeNull();
    expect(q(el, 'landing-register-hero')).toBeNull();
    expect(q(el, 'landing-register-cta')).toBeNull();
    expect(q(el, 'landing-quick-join')?.getAttribute('href')).toBe(LANDING_PATHS.login);
    expect(el.querySelector('.browse__chip')?.getAttribute('href')).toBe(LANDING_PATHS.login);
  });

  it('renders the steps, the features and translated text with the app name', () => {
    const el = host(open());
    expect(el.querySelectorAll('.steps__item').length).toBe(LANDING_STEPS.length);
    expect(el.querySelectorAll('.features__item').length).toBe(LANDING_FEATURES.length);
    expect(textOf(el.querySelector('#about h2'))).toBe('About Acme');
    expect(el.textContent).not.toMatch(/customerApp\./);
  });

  it('shows the browse groups as chips leading to sign-up, and hides the section without groups', () => {
    let el = host(open());
    const chips = Array.from(el.querySelectorAll('[data-testid="landing-browse-MOTHER_TONGUE"] .browse__chip'));
    expect(chips.map(textOf)).toEqual(['Telugu', 'Tamil']);
    expect(chips[0].getAttribute('href')).toBe(LANDING_PATHS.register);
    el = host(open([]));
    expect(el.querySelector('.browse')).toBeNull();
  });

  it('shows the support contact only when the branding has one', () => {
    expect(q(host(open()), 'landing-support-email')).toBeNull();
    const link = q(host(open(undefined, { supportEmail: 'help@acme.test' })), 'landing-support-email');
    expect(link?.getAttribute('href')).toBe('mailto:help@acme.test');
  });

  it('scrolls to a section from the top bar without navigating', () => {
    const fixture = open();
    const target = document.createElement('div');
    target.id = 'why-us';
    target.scrollIntoView = vi.fn();
    document.body.appendChild(target);
    const event = { preventDefault: vi.fn() } as unknown as Event;
    fixture.componentInstance.jump(event, 'why-us');
    expect(event.preventDefault).toHaveBeenCalled();
    expect(target.scrollIntoView).toHaveBeenCalled();
    target.remove();
    expect(() => fixture.componentInstance.jump(event, 'missing')).not.toThrow();
  });
});
