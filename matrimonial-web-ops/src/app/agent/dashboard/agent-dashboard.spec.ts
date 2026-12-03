import { ScreenHelp } from '../../shared/components/screen-help/screen-help';
import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Observable, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { AgentReferral } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { AgentDashboard } from './agent-dashboard';

const WAITING: AgentReferral = {
  referredUserId: 'cust-1', email: 'asha@example.com', fullName: 'Asha', accountStatus: 'PENDING_ACTIVATION', rewardCredits: null, createdAt: '2026-10-16T00:00:00Z',
};
const ACTIVE: AgentReferral = { ...WAITING, referredUserId: 'cust-2', accountStatus: 'ACTIVE' };

describe('AgentDashboard: collecting a fee later', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };

  async function create(
    policy: Record<string, unknown> = { amount: { code: 'INR', value: 1500 }, paymentModes: ['CASH'], consentRequired: true },
    me: Observable<unknown> = of({ referralCode: 'AG1', totalReferrals: 1, rewardedReferrals: 0, totalCreditsEarned: 0 }),
  ): Promise<AgentDashboard> {
    api.get.mockImplementation((url: string) => {
      if (url === '/agent/me') return me;
      if (url === '/agent/onboarding-fee') return of(policy);
      return of({ content: [WAITING, ACTIVE], last: true, totalElements: 2 });
    });
    await TestBed.configureTestingModule({
      declarations: [AgentDashboard, ScreenHelp],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule, RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null })],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: toast },
        { provide: RouPrivilegeAccessService, useValue: { can: () => true, changes$: of() } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(AgentDashboard);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    api = { get: vi.fn(), post: vi.fn() };
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('says the account is not a registered agent when there is no agent record (404), and not for other errors', async () => {
    const notRegistered = await create(undefined, throwError(() => new HttpErrorResponse({ status: 404 })));
    expect(notRegistered.notAgent).toBe(true);
    expect(notRegistered.me).toBeNull();
    expect(notRegistered.meLoading).toBe(false);

    TestBed.resetTestingModule();
    const down = await create(undefined, throwError(() => new HttpErrorResponse({ status: 500 })));
    expect(down.notAgent).toBe(false);
  });

  it('offers the action only for a customer still awaiting payment', async () => {
    const component = await create();
    expect(component.awaitingPayment(WAITING)).toBe(true);
    expect(component.awaitingPayment(ACTIVE)).toBe(false);
  });

  it('picks the only open payment mode and shows what is to be collected', async () => {
    const component = await create();
    component.startCollect(WAITING);

    expect(component.selected).toEqual(WAITING);
    expect(component.collectForm.controls.paymentMode.value).toBe('CASH');
    expect(component.amountToCollect).toEqual({ code: 'INR', value: 1500 });
  });

  it('follows the chosen plan for the amount', async () => {
    const component = await create({
      amount: { code: 'INR', value: 1500 }, paymentModes: ['CASH'],
      plans: [{ id: 'gold', name: 'Gold', price: { code: 'INR', value: 4999 }, durationDays: 365 }],
    });
    component.startCollect(WAITING);
    component.collectForm.controls.planId.setValue('gold');

    expect(component.amountToCollect).toEqual({ code: 'INR', value: 4999 });
    expect(component.planLabel(component.plans[0])).toBe('Gold - ₹4,999.00');
  });

  it('does not send anything without the agent consent when it is required', async () => {
    const component = await create();
    component.startCollect(WAITING);

    component.submitCollect();

    expect(api.post).not.toHaveBeenCalled();
    expect(component.collectError).toBeTruthy();
  });

  it('records the fee, tells the agent the customer is active and reloads the list', async () => {
    const component = await create();
    api.post.mockReturnValue(of({ userId: 'cust-1', accountStatus: 'ACTIVE' }));
    component.startCollect(WAITING);
    component.collectForm.patchValue({ paymentReference: ' R-1 ', consentCollected: true });
    api.get.mockClear();

    component.submitCollect();

    expect(api.post).toHaveBeenCalledWith('/agent/customers/cust-1/fee', {
      planId: null, paymentMode: 'CASH', paymentReference: 'R-1', consentCollected: true,
    });
    expect(toast.success).toHaveBeenCalled();
    expect(component.selected).toBeNull();
    expect(api.get).toHaveBeenCalledWith('/agent/referrals', expect.anything());
  });

  it('shows the reason when the server refuses', async () => {
    const component = await create();
    api.post.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 400, error: { message: 'A fee is already recorded.' } })));
    component.startCollect(WAITING);
    component.collectForm.patchValue({ consentCollected: true });

    component.submitCollect();

    expect(component.collectError).toBe('A fee is already recorded.');
    expect(component.collecting).toBe(false);
  });
});
