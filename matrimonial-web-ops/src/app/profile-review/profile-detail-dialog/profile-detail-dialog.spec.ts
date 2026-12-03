import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../../testing/privileges';
import { OpsPaymentTransaction, OpsProfile } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { ToastService } from '../../shared/services/toast-service';
import { PROFILE_REVIEW_PRIVILEGES, PROFILE_REVIEW_TOAST_KEYS } from '../profile-review.constants';
import { ProfileDetailDialog } from './profile-detail-dialog';

const PROFILE = {
  id: 'p1',
  fullName: 'Asha',
  dateOfBirth: '1996-01-01',
  city: 'Hyderabad',
  state: 'TS',
  country: 'India',
  maritalStatus: 'NEVER_MARRIED',
  heightCm: 165,
  diet: 'VEG',
  reviewStatus: 'PENDING_REVIEW',
  community: null,
  photoIds: [],
} as unknown as OpsProfile;

const PAYMENT = (status: string, amount: number, extra: Partial<OpsPaymentTransaction> = {}) =>
  ({ id: `${status}${amount}`, status, amount: { code: 'INR', value: amount }, type: 'SUBSCRIPTION', productName: null, ...extra }) as unknown as OpsPaymentTransaction;

describe('ProfileDetailDialog', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn> };
  let confirm: ReturnType<typeof vi.fn>;
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let ref: { close: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;
  let translate: TranslateService;

  function create(profile: OpsProfile = PROFILE): ProfileDetailDialog {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      declarations: [ProfileDetailDialog],
      imports: [TranslateModule.forRoot(), RouSharedLibModule],
      providers: [
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: { profile } },
        { provide: ApiService, useValue: api },
        { provide: AppDialogService, useValue: { confirm } },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    translate = TestBed.inject(TranslateService);
    translate.use('en');
    const fixture = TestBed.createComponent(ProfileDetailDialog);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub('all');
    api = {
      get: vi.fn().mockReturnValue(of([PAYMENT('SUCCEEDED', 500), PAYMENT('SUCCEEDED', 1500), PAYMENT('FAILED', 100)])),
      post: vi.fn().mockReturnValue(of({})),
    };
    confirm = vi.fn().mockReturnValue(of('notes'));
    toast = { success: vi.fn(), error: vi.fn() };
    ref = { close: vi.fn() };
  });

  it('loads the payment history and totals only successful payments', () => {
    const dialog = create();
    expect(api.get).toHaveBeenCalledWith('/ops/payments/profile/p1');
    expect(dialog.payments).toHaveLength(3);
    expect(dialog.paymentsLoading).toBe(false);
    expect(dialog.totalPaid).toBe('₹2,000.00');
    translate.setTranslation('en', { matrimonyOps: { profileReview: { detail: { payments: { total: '{{total}} in {{count}}' } } } } });
    expect(dialog.totalPaidLabel).toBe('₹2,000.00 in 3');
  });

  it('has no total when nothing has succeeded', () => {
    api.get.mockReturnValue(of([PAYMENT('FAILED', 100)]));
    const dialog = create();
    expect(dialog.totalPaid).toBeNull();
    expect(dialog.totalPaidLabel).toBeNull();
  });

  it('never requests payments without the payment privilege', () => {
    privileges.granted = new Set();
    const dialog = create();
    expect(dialog.canViewPayments).toBe(false);
    expect(dialog.canDecide).toBe(false);
    expect(api.get).not.toHaveBeenCalled();
    expect(dialog.paymentsLoading).toBe(false);
  });

  it('keeps the profile usable when the payments lookup fails', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const dialog = create();
    expect(dialog.payments).toEqual([]);
    expect(dialog.paymentsLoading).toBe(false);
  });

  it('describes basics and career rows with translated codes and raw fallbacks', () => {
    const dialog = create();
    translate.setTranslation('en', { matrimonyOps: { profileReview: { detail: { maritalStatus: { NEVER_MARRIED: 'Never married' }, heightCm: '{{value}} cm' } } } });
    const basics = dialog.basics;
    expect(basics[0].value).toBe('Never married');
    expect(basics[1].value).toBe('165 cm');
    expect(basics[2].value).toBeNull();
    const career = dialog.careerAndLifestyle;
    expect(career[3].value).toBe('VEG');
    expect(career[4].value).toBeNull();
    expect(career).toHaveLength(8);
  });

  it('shows no height when it is unknown', () => {
    const dialog = create({ ...PROFILE, heightCm: null } as unknown as OpsProfile);
    expect(dialog.basics[1].value).toBeNull();
  });

  it('computes age, location and the status label', () => {
    const dialog = create();
    expect(dialog.age).toBeGreaterThanOrEqual(29);
    expect(dialog.location).toBe('Hyderabad, TS, India');
    expect(dialog.reviewStatusLabel).toBe('matrimonyOps.profileReview.reviewStatus.PENDING_REVIEW');
    const unknown = create({ ...PROFILE, reviewStatus: 'ON_HOLD', city: null, state: null, country: null } as unknown as OpsProfile);
    expect(unknown.reviewStatusLabel).toBe('ON_HOLD');
    expect(unknown.location).toBe('—');
  });

  it('names a payment by product or by type, and labels its status', () => {
    const dialog = create();
    expect(dialog.paymentName(PAYMENT('SUCCEEDED', 1, { productName: 'Gold' }))).toContain('Gold');
    expect(dialog.paymentName(PAYMENT('SUCCEEDED', 1))).toContain('subscription');
    expect(dialog.paymentName(PAYMENT('SUCCEEDED', 1, { type: 'CREDIT_PACK' as never }))).toContain('creditPack');
    expect(dialog.paymentStatusLabel('WEIRD')).toBe('WEIRD');
  });

  it('closes with the changed flag', () => {
    const dialog = create();
    dialog.close();
    expect(ref.close).toHaveBeenCalledWith(false);
    dialog.close(true);
    expect(ref.close).toHaveBeenCalledWith(true);
  });

  it('approves, toasts and closes as changed', () => {
    const dialog = create();
    dialog.approve();
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/p1/approve', { notes: 'notes' });
    expect(toast.success).toHaveBeenCalledWith(PROFILE_REVIEW_TOAST_KEYS.approved);
    expect(ref.close).toHaveBeenCalledWith(true);
  });

  it('rejects with required notes and closes as changed', () => {
    const dialog = create();
    dialog.reject();
    expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ destructive: true, notesRequired: true }));
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/p1/reject', { notes: 'notes' });
    expect(ref.close).toHaveBeenCalledWith(true);
  });

  it('stays open and toasts when approve or reject fails', () => {
    const dialog = create();
    api.post.mockReturnValue(throwError(() => new Error('x')));
    dialog.approve();
    expect(toast.error).toHaveBeenLastCalledWith(PROFILE_REVIEW_TOAST_KEYS.approveFailed);
    dialog.reject();
    expect(toast.error).toHaveBeenLastCalledWith(PROFILE_REVIEW_TOAST_KEYS.rejectFailed);
    expect(dialog.acting).toBe(false);
    expect(ref.close).not.toHaveBeenCalled();
  });

  it('does nothing when the confirmation is cancelled', () => {
    confirm.mockReturnValue(of(null));
    const dialog = create();
    dialog.approve();
    dialog.reject();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('approve without notes sends no notes', () => {
    confirm.mockReturnValue(of(''));
    const dialog = create();
    dialog.approve();
    expect(api.post).toHaveBeenCalledWith('/ops/profiles/p1/approve', { notes: undefined });
  });

  it('enforces approve and reject privileges separately', () => {
    privileges.granted = new Set([PROFILE_REVIEW_PRIVILEGES.reject]);
    const dialog = create();
    expect(dialog.canDecide).toBe(true);
    dialog.approve();
    expect(confirm).not.toHaveBeenCalled();
    privileges.granted = new Set([PROFILE_REVIEW_PRIVILEGES.approve]);
    dialog.reject();
    expect(confirm).not.toHaveBeenCalled();
  });
});
