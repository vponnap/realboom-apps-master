import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NEVER, of, throwError } from 'rxjs';
import { RouKpiCard } from 'rou-shared-lib';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Home } from './home';
import { MyProfile } from './home.models';
import { HomeService } from './home.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const PROFILE: MyProfile = {
  id: 'p1', fullName: 'Asha Rao', reviewStatus: 'PENDING_REVIEW', completionPercentage: 60,
  emailVerified: true, phoneVerified: false, photoVerified: false, photoIds: ['ph1'],
};
const STATS = { pendingInterests: 3, viewers: 7, favorites: null, conversations: 0 };
const MEMBER = { profileId: 'm1', fullName: 'Ravi', age: 30, place: 'Pune', community: null, photoId: null };
const STORY = { id: 's', title: 'We met', submitterFullName: 'A', partnerFullName: 'B', story: 'Once upon' };

describe('Home', () => {
  const service = { myProfile: vi.fn(), stats: vi.fn(), suggestions: vi.fn(), latestStories: vi.fn(), accountStatus: vi.fn() };
  let user: { name?: string } | null;
  let fixture: ComponentFixture<Home>;
  let cmp: Home;

  function open(): void {
    fixture = createComponent(Home, {
      imports: [RouKpiCard],
      providers: [
        { provide: HomeService, useValue: service },
        { provide: AuthService, useValue: { get currentUser() { return user; } } },
      ],
    });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  beforeEach(() => {
    TestBed.resetTestingModule();
    user = { name: 'Account Name' };
    for (const m of Object.values(service)) m.mockReset();
    service.myProfile.mockReturnValue(of(PROFILE));
    service.stats.mockReturnValue(of(STATS));
    service.suggestions.mockReturnValue(of([MEMBER]));
    service.latestStories.mockReturnValue(of([STORY]));
    service.accountStatus.mockReturnValue(of('ACTIVE'));
  });

  it('tells a member whose account waits for a plan that they can browse but not spend, and links to the plans', () => {
    service.accountStatus.mockReturnValue(of('PENDING_ACTIVATION'));
    open();
    const banner = host(fixture).querySelector('[data-testid="pending-banner"]');
    expect(textOf(banner)).toContain('waiting for activation');
    expect(banner?.querySelector('a[href="/plans"]')).not.toBeNull();
    expect(banner?.querySelector('[data-testid="pending-add-photo"]')?.getAttribute('href')).toBe('/profile?tab=photos');
    expect(cmp.pendingActivation).toBe(true);
  });

  it('shows no waiting banner for an active account or when the status cannot be read', () => {
    open();
    expect(host(fixture).querySelector('[data-testid="pending-banner"]')).toBeNull();
    TestBed.resetTestingModule();
    service.accountStatus.mockReturnValue(of(null));
    open();
    expect(host(fixture).querySelector('[data-testid="pending-banner"]')).toBeNull();
  });

  it('greets the member by profile name and shows the review note and completion', () => {
    open();
    expect(textOf(host(fixture).querySelector('.hero__title'))).toBe('Welcome, Asha Rao');
    expect(textOf(host(fixture).querySelector('.hero__chip'))).toBe('Under review');
    expect(host(fixture).querySelector('.hero__chip')?.classList.contains('hero__chip--warning')).toBe(true);
    expect(host(fixture).querySelector('.note')).not.toBeNull();
    expect(textOf(host(fixture).querySelector('.hero__ring-value strong'))).toBe('60%');
    expect(host(fixture).querySelector('.hero__ring')?.getAttribute('aria-valuenow')).toBe('60');
    expect(cmp.ring(100)).toContain(' ');
  });

  it('shows the four counts, with a dash for a count that failed', () => {
    open();
    const values = Array.from(host(fixture).querySelectorAll('.kpi__value')).map(textOf);
    expect(values).toEqual(['3', '7', '–', '0']);
  });

  it('shows placeholder counters while the extras load', () => {
    service.stats.mockReturnValue(NEVER);
    open();
    expect(cmp.extrasLoading).toBe(true);
    const values = Array.from(host(fixture).querySelectorAll('.kpi__value')).map(textOf);
    expect(values).toEqual(['…', '…', '…', '…']);
  });

  it('shows the checklist with what is done, and a link for what is not', () => {
    open();
    expect(cmp.stepsDone).toBe(2);
    expect(cmp.steps).toHaveLength(4);
    const rows = host(fixture).querySelectorAll('.step');
    expect(rows[0].classList.contains('step--done')).toBe(true);
    expect(rows[2].querySelector('.step__go')).not.toBeNull();
    expect(host(fixture).querySelector('.steps__done')).toBeNull();
  });

  it('celebrates when every step is done', () => {
    service.myProfile.mockReturnValue(of({ ...PROFILE, completionPercentage: 100, phoneVerified: true, reviewStatus: 'APPROVED' }));
    open();
    expect(host(fixture).querySelector('.steps__done')).not.toBeNull();
    expect(host(fixture).querySelector('.note')).toBeNull();
    expect(host(fixture).querySelector('.hero__chip')?.classList.contains('hero__chip--success')).toBe(true);
  });

  it('shows suggested members, stories and the upgrade prompt', () => {
    open();
    expect(host(fixture).querySelectorAll('app-member-card')).toHaveLength(1);
    expect(textOf(host(fixture).querySelector('.story h3'))).toBe('We met');
    expect(textOf(host(fixture).querySelector('.story__couple'))).toContain('A & B');
    expect(host(fixture).querySelector('.upgrade')).not.toBeNull();
    expect(host(fixture).querySelectorAll('.highlight')).toHaveLength(cmp.highlights.length);
    expect(host(fixture).querySelectorAll('.quick__tile')).toHaveLength(cmp.quickActions.length);
    expect(cmp.trackMember(0, MEMBER)).toBe('m1');
    expect(cmp.trackKpi(0, cmp.kpis[0])).toBe('pendingInterests');
  });

  it('hides the suggestions and stories sections when there are none', () => {
    service.suggestions.mockReturnValue(of([]));
    service.latestStories.mockReturnValue(of([]));
    open();
    expect(host(fixture).querySelector('app-member-card')).toBeNull();
    expect(host(fixture).querySelector('.stories')).toBeNull();
    expect(host(fixture).querySelector('.cols--single')).not.toBeNull();
  });

  it('invites a member without a profile to create one', () => {
    service.myProfile.mockReturnValue(of(null));
    open();
    expect(host(fixture).querySelector('.cu-empty')).not.toBeNull();
    expect(host(fixture).querySelector('.hero')).toBeNull();
    expect(cmp.steps).toEqual([]);
    expect(cmp.displayName).toBe('Account Name');
  });

  it('falls back to a generic name when nobody is known', () => {
    service.myProfile.mockReturnValue(of(null));
    user = null;
    open();
    expect(cmp.displayName).toBe('there');
  });

  it('shows a retryable error when the profile fails to load', () => {
    service.myProfile.mockReturnValueOnce(throwError(() => new Error('x')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    refresh(fixture);
    expect(host(fixture).querySelector('[role="alert"]')).toBeNull();
    expect(host(fixture).querySelector('.hero')).not.toBeNull();
  });

  it('shows an unknown review status as its raw code with a neutral tone', () => {
    service.myProfile.mockReturnValue(of({ ...PROFILE, reviewStatus: 'SUSPENDED' }));
    open();
    expect(textOf(host(fixture).querySelector('.hero__chip'))).toBe('SUSPENDED');
    expect(cmp.statusKey(cmp.profile as MyProfile)).toBeUndefined();
    expect(cmp.statusTone(cmp.profile as MyProfile)).toBe('warning');
  });
});
