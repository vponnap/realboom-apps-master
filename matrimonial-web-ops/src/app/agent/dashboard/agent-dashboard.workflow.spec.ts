import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../../testing/privileges';
import { AgentReferral, OnboardingFee } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { AgentDashboard } from './agent-dashboard';
import {
  AGENT_COLLECT_KEYS,
  AGENT_COLLECT_PRIVILEGES,
  AGENT_REFERRAL_STATUS_LABEL_KEYS,
  createAgentReferralColumns,
} from './agent-dashboard.constants';

const REFERRAL = (extra: Partial<AgentReferral> = {}) =>
  ({
    referredUserId: 'c1',
    email: 'asha@x.com',
    fullName: 'Asha',
    accountStatus: 'PENDING_ACTIVATION',
    rewardCredits: 2,
    createdAt: '2026-01-05T10:00:00',
    ...extra,
  }) as AgentReferral;
const ME = { referralCode: 'AG1', totalReferrals: 5, rewardedReferrals: 3, totalCreditsEarned: 9 };
const POLICY = (extra: Partial<OnboardingFee> = {}) =>
  ({ amount: 1500, currency: 'INR', paymentModes: ['CASH', 'UPI'], consentRequired: true, planRequired: false, plans: [{ id: 'g', name: 'Gold', price: 2500, currency: 'INR' }], ...extra }) as unknown as OnboardingFee;

describe('AgentDashboard workflows', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;
  let policy: OnboardingFee;
  let destroy: () => void;

  function create(): AgentDashboard {
    api.get.mockImplementation((url: string) => {
      if (url === '/agent/me') return of(ME);
      if (url === '/agent/onboarding-fee') return of(policy);
      return of({ content: [REFERRAL()], last: false, totalElements: 12 });
    });
    TestBed.configureTestingModule({
      declarations: [AgentDashboard],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      providers: [{ provide: ApiService, useValue: api }, { provide: ToastService, useValue: toast }, providePrivileges(privileges)],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(AgentDashboard);
    fixture.detectChanges();
    destroy = () => fixture.destroy();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    policy = POLICY();
    api = { get: vi.fn(), post: vi.fn().mockReturnValue(of({ accountStatus: 'ACTIVE' })) };
    toast = { success: vi.fn(), error: vi.fn() };
  });

  afterEach(() => vi.restoreAllMocks());

  it('loads the agent, the policy and the referrals, and builds the stat cards', () => {
    const page = create();
    expect(page.me).toEqual(ME);
    expect(page.meLoading).toBe(false);
    expect(page.policy).toBe(policy);
    expect(page.referrals).toHaveLength(1);
    expect(page.hasMore).toBe(true);
    expect(page.totalItems).toBe(12);
    expect(page.stats.map((s) => s.value)).toEqual([5, 3, 9]);
  });

  it('has no stats while the agent is unknown, and stops loading when /agent/me fails', () => {
    api.get.mockImplementation(() => throwError(() => new Error('x')));
    TestBed.configureTestingModule({
      declarations: [AgentDashboard],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      providers: [{ provide: ApiService, useValue: api }, { provide: ToastService, useValue: toast }, providePrivileges(privileges)],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const page = TestBed.createComponent(AgentDashboard).componentInstance;
    page.ngOnInit();
    expect(page.stats).toEqual([]);
    expect(page.meLoading).toBe(false);
    expect(page.loading).toBe(false);
    expect(page.policy).toBeNull();
  });

  it('does not read the policy without its privilege and falls back to cash only', () => {
    privileges.granted = new Set();
    const page = create();
    expect(api.get).not.toHaveBeenCalledWith('/agent/onboarding-fee');
    expect(page.policy).toBeNull();
    expect(page.paymentModes).toEqual(['CASH']);
    expect(page.plans).toEqual([]);
    expect(page.amountToCollect).toBeNull();
    expect(page.consentRequired).toBe(true);
    expect(page.approvalRequired).toBe(false);
    expect(page.canCollect).toBe(false);
  });

  it('pages and resizes', () => {
    const page = create();
    page.goToPage(2);
    expect(api.get).toHaveBeenLastCalledWith('/agent/referrals', { page: 2, size: 10 });
    page.changeSize(50);
    expect(api.get).toHaveBeenLastCalledWith('/agent/referrals', { page: 0, size: 50 });
  });

  it('exposes plans, modes and the amount to collect (plan price wins over the fee)', () => {
    policy = POLICY({ approvalRequired: true, consentRequired: false });
    const page = create();
    expect(page.plans).toHaveLength(1);
    expect(page.paymentModes).toEqual(['CASH', 'UPI']);
    expect(page.amountToCollect).toEqual({ amount: 1500, currency: 'INR' });
    expect(page.consentRequired).toBe(false);
    expect(page.approvalRequired).toBe(true);
    page.collectForm.patchValue({ planId: 'g' });
    expect(page.selectedPlan?.id).toBe('g');
    expect(page.amountToCollect).toEqual({ amount: 2500, currency: 'INR' });
    expect(page.planLabel(page.plans[0])).toBe('Gold - INR 2500');
  });

  it('labels payment modes, falling back to the code', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { agent: { addCustomer: { paymentMode: { CASH: 'Cash' } } } } });
    expect(page.modeLabel('CASH')).toBe('Cash');
    expect(page.modeLabel('UPI')).toBe('UPI');
  });

  it('startCollect leaves the mode empty when several are open; cancel clears', () => {
    const page = create();
    page.startCollect(REFERRAL());
    expect(page.selected?.referredUserId).toBe('c1');
    expect(page.collectForm.controls.paymentMode.value).toBe('');
    page.collectError = 'x';
    page.cancelCollect();
    expect(page.selected).toBeNull();
    expect(page.collectError).toBeNull();
  });

  it('validates mode, plan and consent before sending', () => {
    policy = POLICY({ planRequired: true });
    const page = create();
    page.startCollect(REFERRAL());
    page.submitCollect();
    expect(page.collectError).toBe(AGENT_COLLECT_KEYS.chooseMode);
    page.collectForm.patchValue({ paymentMode: 'UPI' });
    page.submitCollect();
    expect(page.collectError).toBe(AGENT_COLLECT_KEYS.choosePlan);
    page.collectForm.patchValue({ planId: 'g' });
    page.submitCollect();
    expect(page.collectError).toBe(AGENT_COLLECT_KEYS.chooseConsent);
    expect(api.post).not.toHaveBeenCalled();
  });

  it('records the fee with trimmed reference, tells whether the customer is active or pending, and reloads', () => {
    const page = create();
    page.startCollect(REFERRAL({ referredUserId: 'c 1' }));
    page.collectForm.patchValue({ paymentMode: 'UPI', paymentReference: '  UTR9 ', consentCollected: true, planId: 'g' });
    page.submitCollect();
    expect(api.post).toHaveBeenCalledWith('/agent/customers/c%201/fee', {
      planId: 'g',
      paymentMode: 'UPI',
      paymentReference: 'UTR9',
      consentCollected: true,
    });
    expect(toast.success).toHaveBeenCalledWith(AGENT_COLLECT_KEYS.recordedActive);
    expect(page.selected).toBeNull();
    expect(page.collecting).toBe(false);

    api.post.mockReturnValue(of({ accountStatus: 'PENDING_ACTIVATION' }));
    page.startCollect(REFERRAL({ fullName: null as never, email: null as never }));
    page.collectForm.patchValue({ paymentMode: 'CASH', consentCollected: true });
    page.submitCollect();
    expect(api.post).toHaveBeenLastCalledWith('/agent/customers/c1/fee', expect.objectContaining({ planId: null, paymentReference: null }));
    expect(toast.success).toHaveBeenLastCalledWith(AGENT_COLLECT_KEYS.recordedPending);
  });

  it('shows the server reason, or a fallback, when recording fails', () => {
    const page = create();
    page.startCollect(REFERRAL());
    page.collectForm.patchValue({ paymentMode: 'CASH', consentCollected: true });
    api.post.mockReturnValueOnce(throwError(() => ({ error: { message: 'Already paid' } })));
    page.submitCollect();
    expect(page.collectError).toBe('Already paid');
    api.post.mockReturnValueOnce(throwError(() => ({})));
    page.submitCollect();
    expect(page.collectError).toBe(AGENT_COLLECT_KEYS.failed);
    expect(page.collecting).toBe(false);
  });

  it('refuses to collect without the privilege, a selection, or while a call is running', () => {
    const page = create();
    page.submitCollect();
    page.startCollect(REFERRAL());
    page.collectForm.patchValue({ paymentMode: 'CASH', consentCollected: true });
    page.collecting = true;
    page.submitCollect();
    page.collecting = false;
    privileges.granted = new Set([AGENT_COLLECT_PRIVILEGES.policy]);
    page.submitCollect();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('copies the referral code to the clipboard and toasts the result', async () => {
    const page = create();
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    page.copyCode();
    await Promise.resolve();
    await Promise.resolve();
    expect(writeText).toHaveBeenCalledWith('AG1');
    expect(toast.success).toHaveBeenCalled();
    writeText.mockRejectedValue(new Error('denied'));
    page.copyCode();
    await vi.waitFor(() => expect(toast.error).toHaveBeenCalled());
  });

  it('copy does nothing before the agent is loaded', () => {
    api.get.mockImplementation(() => throwError(() => new Error('x')));
    TestBed.configureTestingModule({
      declarations: [AgentDashboard],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      providers: [{ provide: ApiService, useValue: api }, { provide: ToastService, useValue: toast }, providePrivileges(privileges)],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const writeText = vi.fn();
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    TestBed.createComponent(AgentDashboard).componentInstance.copyCode();
    expect(writeText).not.toHaveBeenCalled();
  });

  it('rebuilds headings on a language change and stops after destroy', () => {
    const page = create();
    translate.setTranslation('en', { matrimonyOps: { agent: { dashboard: { columns: { customer: 'Customer' } } } } });
    expect(page.columns[0].label).toBe('Customer');
    destroy();
    translate.setTranslation('en', { matrimonyOps: { agent: { dashboard: { columns: { customer: 'Later' } } } } });
    expect(page.columns[0].label).toBe('Customer');
  });
});

describe('agent referral columns', () => {
  const columns = createAgentReferralColumns((key) => `t:${key}`);

  it('shows name and email, with a placeholder for missing profiles', () => {
    expect(columns[0].render!(REFERRAL())).toBe('Asha · asha@x.com');
    expect(columns[0].render!(REFERRAL({ fullName: null as never, email: null as never }))).toContain('noProfile');
  });

  it('shows status labels, falling back to the code, with a dash when absent', () => {
    expect(columns[1].render!(REFERRAL())).toBe(`t:${AGENT_REFERRAL_STATUS_LABEL_KEYS['PENDING_ACTIVATION']}`);
    expect(columns[1].render!(REFERRAL({ accountStatus: 'ACTIVE' }))).toBe('ACTIVE');
    expect(columns[1].render!(REFERRAL({ accountStatus: null as never }))).toBe('—');
  });

  it('shows credits and the date', () => {
    expect(columns[2].render!(REFERRAL())).toBe('2');
    expect(columns[2].render!(REFERRAL({ rewardCredits: null as never }))).toBe('—');
    expect(columns[3].render!(REFERRAL())).toBe('Jan 5, 2026');
  });
});
