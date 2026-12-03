import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { SubscriptionPlan } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { ToastService } from '../shared/services/toast-service';
import { PLAN_EDITOR_DUPLICATE_PARAM, PLAN_EDITOR_TEMPLATE_PARAM } from './editor/plan-editor';
import { SubscriptionPlans } from './subscription-plans';
import {
  PLAN_TEMPLATES,
  SUBSCRIPTION_PLANS_LOAD_ERROR_KEY,
  SUBSCRIPTION_PLANS_PRIVILEGES,
  buildSubscriptionPlansColumns,
} from './subscription-plans.constants';

const PLAN = (id: string, extra: Partial<SubscriptionPlan> = {}) =>
  ({ id, name: `Plan ${id}`, durationDays: 90, price: { code: 'INR', value: 999 }, active: true, tier: 'GOLD', ...extra }) as SubscriptionPlan;
const NS = 'matrimonyOps.subscriptionPlans.';
const SUMMARY = { perPlan: [{ planId: 'a', activeMembers: 7, expiringSoon: 2 }] };

describe('SubscriptionPlans', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;
  const route = {};
  let fixture: ComponentFixture<SubscriptionPlans>;

  function create(): SubscriptionPlans {
    TestBed.configureTestingModule({
      declarations: [SubscriptionPlans],
      imports: [TranslateModule.forRoot(), RouSharedLibModule],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        { provide: Router, useValue: router },
        { provide: ActivatedRoute, useValue: route },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    fixture = TestBed.createComponent(SubscriptionPlans);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn((path: string) => {
        if (path.endsWith('/summary')) return of(SUMMARY);
        if (path.endsWith('/subscriptions')) return of({ content: [{ id: 'r1' }], totalElements: 9 });
        return of({ content: [PLAN('a'), PLAN('b', { active: false })] });
      }),
      post: vi.fn().mockReturnValue(of({})),
    };
    confirm = vi.fn().mockReturnValue(of(''));
    toast = { success: vi.fn(), error: vi.fn() };
    router = { navigate: vi.fn().mockResolvedValue(true) };
  });

  it('loads plans and the summary', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/subscription-plans', { page: 0, size: 100 });
    expect(api.get).toHaveBeenCalledWith('/ops/subscription-plans/summary');
    expect(page.plans).toHaveLength(2);
    expect(page.summary).toEqual(SUMMARY);
    expect(page.membersOf(PLAN('a'))).toBe(7);
    expect(page.expiringOf(PLAN('a'))).toBe(2);
    expect(page.membersOf(PLAN('zzz'))).toBe(0);
    expect(page.expiringOf(PLAN('zzz'))).toBe(0);
  });

  it('does not request the summary without its privilege, and member counts stay zero', () => {
    privileges.granted = new Set();
    const page = create();
    expect(api.get).not.toHaveBeenCalledWith('/ops/subscription-plans/summary');
    expect(page.summary).toBeNull();
    expect(page.membersOf(PLAN('a'))).toBe(0);
  });

  it('shows an error key when plans fail to load and tolerates a failed summary', () => {
    api.get.mockImplementation((path: string) => throwError(() => new Error(path)));
    const page = create();
    expect(page.errorKey).toBe(SUBSCRIPTION_PLANS_LOAD_ERROR_KEY);
    expect(page.loading).toBe(false);
    expect(page.summary).toBeNull();
  });

  it('loads members the first time the members view opens only', () => {
    const page = create();
    page.setView('table');
    expect(api.get).not.toHaveBeenCalledWith('/ops/subscription-plans/subscriptions', expect.anything());
    page.setView('members');
    expect(api.get).toHaveBeenCalledWith('/ops/subscription-plans/subscriptions', { page: 0, size: 50 });
    expect(page.memberRows).toHaveLength(1);
    expect(page.memberTotal).toBe(9);
    expect(page.membersLoading).toBe(false);
    const calls = api.get.mock.calls.length;
    page.setView('members');
    expect(api.get.mock.calls.length).toBe(calls);
  });

  it('shows each member\'s plan usage counters (messages, profile views, saved, premium searches) beside contacts and interests', () => {
    api.get = vi.fn((path: string) => {
      if (path.endsWith('/summary')) return of(SUMMARY);
      if (path.endsWith('/subscriptions')) {
        return of({
          content: [{ id: 'r1', memberName: 'Asha', planName: 'Gold', status: 'ACTIVE', startedAt: '2026-10-24T00:00:00Z', expiresAt: '2027-01-22T00:00:00Z',
            contactViewsUsed: 0, contactViewsIncluded: 35, interestsSent: 1, messagesSent: 7, profileViewsReceived: 5, profilesSaved: 3, premiumSearches: 2 }],
          totalElements: 1,
        });
      }
      return of({ content: [PLAN('a')] });
    });
    const page = create();
    page.setView('members');
    fixture.componentRef.changeDetectorRef.markForCheck();
    fixture.detectChanges(false);

    const chips = Array.from(fixture.nativeElement.querySelectorAll('[data-testid="activity"] .activity-chip') as NodeListOf<HTMLElement>);
    expect(chips.map((chip) => chip.textContent?.trim())).toEqual(['7', '5', '3', '2']);
    expect(chips.map((chip) => chip.getAttribute('title'))).toEqual([
      NS + 'history.activity.messages',
      NS + 'history.activity.views',
      NS + 'history.activity.saved',
      NS + 'history.activity.searches',
    ]);
    expect(fixture.nativeElement.querySelector('.table-empty')).toBeNull();
  });

  it('flags a failed members load', () => {
    const page = create();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    page.loadMembers();
    expect(page.membersFailed).toBe(true);
    expect(page.membersLoading).toBe(false);
  });

  it('hides the members view from users who may not list members', () => {
    const page = create();
    expect(page.visibleViews).toContain('members');
    privileges.granted = new Set([SUBSCRIPTION_PLANS_PRIVILEGES.update]);
    expect(page.canSeeMembers).toBe(false);
    expect(page.visibleViews).not.toContain('members');
    expect(page.canChangeAny).toBe(true);
    privileges.granted = new Set();
    expect(page.canChangeAny).toBe(false);
  });

  it('navigates to the editor for create, template, edit and duplicate', () => {
    const page = create();
    page.openCreate();
    expect(router.navigate).toHaveBeenLastCalledWith(['new'], { relativeTo: route });
    page.openTemplate(PLAN_TEMPLATES[1]);
    expect(router.navigate).toHaveBeenLastCalledWith(['new'], { relativeTo: route, queryParams: { [PLAN_EDITOR_TEMPLATE_PARAM]: 'GOLD' } });
    page.openEdit(PLAN('a'));
    expect(router.navigate).toHaveBeenLastCalledWith(['a', 'edit'], { relativeTo: route });
    page.openDuplicate(PLAN('a'));
    expect(router.navigate).toHaveBeenLastCalledWith(['new'], { relativeTo: route, queryParams: { [PLAN_EDITOR_DUPLICATE_PARAM]: 'a' } });
  });

  it('activates a plan, toasts and reloads', () => {
    const page = create();
    page.activate(PLAN('b'));
    expect(api.post).toHaveBeenCalledWith('/ops/subscription-plans/b/activate');
    expect(toast.success).toHaveBeenCalledWith(`${NS}activated`);
    expect(page.togglingId).toBeNull();
    expect(api.get.mock.calls.filter((c) => c[0] === '/ops/subscription-plans')).toHaveLength(2);
  });

  it('shows the server message, or a fallback, when activation fails', () => {
    const page = create();
    api.post.mockReturnValueOnce(throwError(() => ({ error: { message: 'Not allowed' } })));
    page.activate(PLAN('b'));
    expect(toast.error).toHaveBeenLastCalledWith('Not allowed');
    api.post.mockReturnValueOnce(throwError(() => ({})));
    page.activate(PLAN('b'));
    expect(toast.error).toHaveBeenLastCalledWith(`${NS}activateFailed`);
    expect(page.togglingId).toBeNull();
  });

  it('deactivates after a destructive confirmation', () => {
    const page = create();
    page.deactivate(PLAN('a'));
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ destructive: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/subscription-plans/a/deactivate');
    expect(page.togglingId).toBeNull();
  });

  it('does not deactivate when cancelled, and toasts when it fails', () => {
    const page = create();
    confirm.mockReturnValueOnce(of(null));
    page.deactivate(PLAN('a'));
    expect(api.post).not.toHaveBeenCalled();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    page.deactivate(PLAN('a'));
    expect(toast.error).toHaveBeenCalledWith(`${NS}deactivateFailed`);
    expect(page.togglingId).toBeNull();
  });

  it('enforces the activate and deactivate privileges', () => {
    privileges.granted = new Set();
    const page = create();
    page.activate(PLAN('b'));
    page.deactivate(PLAN('a'));
    expect(api.post).not.toHaveBeenCalled();
    expect(confirm).not.toHaveBeenCalled();
  });

  it('describes duration, tracks plans by id and rebuilds columns on language change', () => {
    const page = create();
    expect(page.durationOf(PLAN('a', { durationDays: 90 })).params).toEqual({ count: 3 });
    expect(page.trackPlan(0, PLAN('a'))).toBe('a');
    translate.setTranslation('en', { matrimonyOps: { subscriptionPlans: { columns: { name: 'Plan' } } } });
    expect(page.columns[0].label).toBe('Plan');
  });
});

describe('subscription plan columns', () => {
  const columns = buildSubscriptionPlansColumns({ instant: (k: string, p?: unknown) => (p ? `${k}:${JSON.stringify(p)}` : k) } as unknown as TranslateService);

  it('renders tier, duration, price and status', () => {
    expect(columns.map((c) => c.key)).toEqual(['name', 'tier', 'durationDays', 'price', 'active']);
    expect(columns[1].render!(PLAN('a'))).toBe(`${NS}tiers.GOLD`);
    expect(columns[1].render!(PLAN('a', { tier: null }))).toBe(`${NS}tiers.none`);
    expect(columns[2].render!(PLAN('a'))).toBe(`${NS}durationDays:{"count":90}`);
    expect(columns[3].render!(PLAN('a'))).toBe('₹999.00');
    expect(columns[4].render!(PLAN('a'))).toBe(`${NS}active`);
    expect(columns[4].render!(PLAN('a', { active: false }))).toBe(`${NS}inactive`);
  });
});
