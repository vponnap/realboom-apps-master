import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PrivilegeStub, providePrivileges } from '../../testing/privileges';
import { SecurityPolicyResponse } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { ToastService } from '../shared/services/toast-service';
import { Settings } from './settings';
import { SETTINGS_I18N } from './settings.constants';

const POLICY = {
  sessionTimeoutMinutes: 45,
  passwordRotationDays: 60,
  forcePasswordChangeOnFirstLogin: true,
} as SecurityPolicyResponse;

describe('Settings', () => {
  let api: { get: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn>; error: ReturnType<typeof vi.fn> };
  let privileges: PrivilegeStub;

  function create(): Settings {
    TestBed.configureTestingModule({
      declarations: [Settings],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: toast },
        providePrivileges(privileges),
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(Settings);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    privileges = new PrivilegeStub(new Set(['MATRIMONY_SECURITY_POLICY_UPDATE']));
    api = { get: vi.fn().mockReturnValue(of(POLICY)), put: vi.fn().mockReturnValue(of(POLICY)) };
    toast = { success: vi.fn(), error: vi.fn() };
  });

  it('loads the policy into the form', () => {
    const page = create();
    expect(api.get).toHaveBeenCalledWith('/ops/security-policy');
    expect(page.policy).toEqual(POLICY);
    expect(page.policyForm.value).toEqual({
      sessionTimeoutMinutes: 45,
      passwordRotationDays: 60,
      forcePasswordChangeOnFirstLogin: true,
    });
    expect(page.policyLoading).toBe(false);
  });

  it('stops the spinner when the policy cannot be loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    expect(page.policy).toBeNull();
    expect(page.policyLoading).toBe(false);
  });

  it('saves the form and confirms with a toast', () => {
    const page = create();
    page.policyForm.patchValue({ sessionTimeoutMinutes: 20 });
    page.savePolicy();
    expect(api.put).toHaveBeenCalledWith('/ops/security-policy', expect.objectContaining({ sessionTimeoutMinutes: 20 }));
    expect(toast.success).toHaveBeenCalledWith(SETTINGS_I18N.updated);
    expect(page.savingPolicy).toBe(false);
  });

  it('shows the server message when saving fails, or a translated fallback', () => {
    const page = create();
    api.put.mockReturnValueOnce(throwError(() => ({ error: { message: 'Too short' } })));
    page.savePolicy();
    expect(toast.error).toHaveBeenLastCalledWith('Too short');
    api.put.mockReturnValueOnce(throwError(() => ({ error: undefined })));
    page.savePolicy();
    expect(toast.error).toHaveBeenLastCalledWith(SETTINGS_I18N.updateFailed);
    expect(page.savingPolicy).toBe(false);
  });

  it('does not save without the privilege', () => {
    privileges.granted = new Set();
    const page = create();
    expect(page.canSavePolicy).toBe(false);
    page.savePolicy();
    expect(api.put).not.toHaveBeenCalled();
  });

  it('does not save an invalid form and marks it touched', () => {
    const page = create();
    page.policyForm.patchValue({ sessionTimeoutMinutes: 1 });
    page.savePolicy();
    expect(api.put).not.toHaveBeenCalled();
    expect(page.policyForm.controls.sessionTimeoutMinutes.touched).toBe(true);
  });

  it('ignores a save while one is in flight', () => {
    const page = create();
    page.savingPolicy = true;
    page.savePolicy();
    expect(api.put).not.toHaveBeenCalled();
  });

  it('reset restores the stored policy', () => {
    const page = create();
    page.policyForm.patchValue({ passwordRotationDays: 365 });
    page.resetPolicyForm();
    expect(page.policyForm.value.passwordRotationDays).toBe(60);
  });

  it('reset does nothing before a policy is loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const page = create();
    page.policyForm.patchValue({ passwordRotationDays: 100 });
    page.resetPolicyForm();
    expect(page.policyForm.value.passwordRotationDays).toBe(100);
  });
});
