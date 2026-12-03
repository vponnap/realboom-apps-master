import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouAppDialogService, RouNotificationService, RouThemeService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { AccountSettings } from './account/account-settings';
import { PartnerPreferences } from './preferences/partner-preferences';
import { AccountSelf } from './settings.models';
import { SettingsService } from './settings.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const dialog = { confirm: vi.fn(), prompt: vi.fn() };
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
const settings = {
  account: vi.fn(), sendPhoneCode: vi.fn(), verifyPhone: vi.fn(), notificationPreferences: vi.fn(), saveNotificationPreferences: vi.fn(),
  logoutEverywhere: vi.fn(), deactivate: vi.fn(), deleteAccount: vi.fn(), partnerPreferences: vi.fn(), savePartnerPreferences: vi.fn(),
};
const auth = { logout: vi.fn() };
const providers = [
  { provide: SettingsService, useValue: settings },
  { provide: AuthService, useValue: auth },
  { provide: RouAppDialogService, useValue: dialog },
  { provide: RouNotificationService, useValue: toast },
];

const ACCOUNT: AccountSelf = { userId: 'u', email: 'asha@example.com', phoneNumber: '+919876543210', emailVerified: true, phoneVerified: false, photoVerified: false, lastLoginAt: '2026-03-04T10:00:00Z' };
const PREFS = { newInterestChannel: 'EMAIL', interestAcceptedChannel: 'PUSH', newMatchChannel: 'SMS', newMessageChannel: 'NONE' };

beforeEach(() => {
  TestBed.resetTestingModule();
  localStorage.clear();
  for (const m of [...Object.values(dialog), ...Object.values(toast), ...Object.values(settings), auth.logout]) m.mockReset();
  settings.account.mockReturnValue(of(ACCOUNT));
  settings.notificationPreferences.mockReturnValue(of(PREFS));
});

describe('AccountSettings', () => {
  let fixture: ComponentFixture<AccountSettings>;
  let cmp: AccountSettings;

  function open(): void {
    fixture = createComponent(AccountSettings, { providers });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  it('shows the account, its verification progress and last sign-in', () => {
    open();
    expect(cmp.verifiedCount).toBe(1);
    expect(cmp.verifiedPercent).toBe(33);
    expect(cmp.initial).toBe('A');
    const facts = textOf(host(fixture).querySelector('.acct__facts'));
    expect(facts).toContain('asha@example.com');
    expect(facts).toContain('+919876543210');
    expect(host(fixture).querySelectorAll('.check')).toHaveLength(3);
    expect(host(fixture).querySelectorAll('.check--done')).toHaveLength(1);
    expect(host(fixture).querySelector('.progress-track')?.getAttribute('aria-valuenow')).toBe('33');
  });

  it('uses a placeholder initial and no phone verification card for a fully verified account without e-mail', () => {
    settings.account.mockReturnValue(of({ ...ACCOUNT, email: null, phoneNumber: null, phoneVerified: true, emailVerified: true, photoVerified: true, lastLoginAt: null }));
    open();
    expect(cmp.initial).toBe('?');
    expect(cmp.verifiedPercent).toBe(100);
    expect(host(fixture).querySelector('rou-phone-number-input')).toBeNull();
  });

  it('shows a retryable error when the account cannot be loaded, and works without preferences', () => {
    settings.account.mockReturnValueOnce(throwError(() => new Error('x')));
    settings.notificationPreferences.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    (host(fixture).querySelector('.settings__link') as HTMLButtonElement).click();
    expect(cmp.account).not.toBeNull();
  });

  it('pre-fills the notification choices and icons', () => {
    open();
    expect(cmp.preferenceForm.getRawValue()).toEqual(PREFS);
    expect(cmp.eventIcon('newMessageChannel')).toBe('bi-chat-dots');
    expect(cmp.eventIcon('unknown')).toBe('bi-bell');
    expect(host(fixture).querySelectorAll('.pref')).toHaveLength(4);
  });

  it('saves notification choices', () => {
    settings.saveNotificationPreferences.mockReturnValue(of(PREFS));
    open();
    cmp.preferenceForm.patchValue({ newMatchChannel: 'EMAIL' });
    cmp.savePreferences();
    expect(settings.saveNotificationPreferences).toHaveBeenCalledWith({ ...PREFS, newMatchChannel: 'EMAIL' });
    expect(toast.success).toHaveBeenCalled();
    settings.saveNotificationPreferences.mockReturnValue(throwError(() => new Error('x')));
    cmp.savePreferences();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.savingPreferences).toBe(false);
  });

  it('ignores a second save while one is in flight', () => {
    const pending = new Subject<unknown>();
    settings.saveNotificationPreferences.mockReturnValue(pending);
    open();
    cmp.savePreferences();
    cmp.savePreferences();
    expect(settings.saveNotificationPreferences).toHaveBeenCalledTimes(1);
    pending.complete();
  });

  it('sends a phone code to a valid number, locks the number and asks for the code', () => {
    settings.sendPhoneCode.mockReturnValue(of(undefined));
    open();
    cmp.sendCode();
    expect(settings.sendPhoneCode).toHaveBeenCalledWith('+919876543210');
    expect(cmp.codeSent).toBe(true);
    expect(cmp.phoneForm.controls.phone.disabled).toBe(true);
    expect(toast.info).toHaveBeenCalled();
    refresh(fixture);
    expect(host(fixture).querySelector('#st-code')).not.toBeNull();
  });

  it('refuses an invalid number and reports a failed send', () => {
    open();
    cmp.phoneForm.controls.phone.setValue('12');
    cmp.sendCode();
    expect(settings.sendPhoneCode).not.toHaveBeenCalled();
    expect(cmp.phoneForm.controls.phone.touched).toBe(true);
    cmp.phoneForm.controls.phone.setValue('+919876543210');
    settings.sendPhoneCode.mockReturnValue(throwError(() => new Error('x')));
    cmp.sendCode();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.codeSent).toBe(false);
  });

  it('verifies the code and reloads the account', () => {
    settings.sendPhoneCode.mockReturnValue(of(undefined));
    settings.verifyPhone.mockReturnValue(of(undefined));
    open();
    cmp.sendCode();
    cmp.verifyCode();
    expect(settings.verifyPhone).not.toHaveBeenCalled();
    expect(cmp.phoneForm.controls.code.touched).toBe(true);
    cmp.phoneForm.controls.code.setValue('123456');
    cmp.verifyCode();
    expect(settings.verifyPhone).toHaveBeenCalledWith('123456');
    expect(cmp.codeSent).toBe(false);
    expect(cmp.phoneForm.controls.phone.enabled).toBe(true);
    expect(toast.success).toHaveBeenCalled();
    expect(settings.account).toHaveBeenCalledTimes(2);
  });

  it('reports a wrong phone code', () => {
    settings.sendPhoneCode.mockReturnValue(of(undefined));
    settings.verifyPhone.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.sendCode();
    cmp.phoneForm.controls.code.setValue('000000');
    cmp.verifyCode();
    expect(toast.error).toHaveBeenCalled();
    expect(cmp.codeSent).toBe(true);
  });

  it('ignores phone actions while busy', () => {
    const pending = new Subject<unknown>();
    settings.sendPhoneCode.mockReturnValue(pending);
    open();
    cmp.sendCode();
    cmp.sendCode();
    cmp.verifyCode();
    expect(settings.sendPhoneCode).toHaveBeenCalledTimes(1);
    expect(settings.verifyPhone).not.toHaveBeenCalled();
    pending.complete();
  });

  it('signs out everywhere only after confirming', () => {
    settings.logoutEverywhere.mockReturnValue(of(undefined));
    open();
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.logoutEverywhere();
    expect(auth.logout).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.logoutEverywhere();
    expect(auth.logout).toHaveBeenCalledTimes(1);
    expect(cmp.busyAction).toBeNull();
  });

  it('deactivates after confirming, and reports a failure without signing out', () => {
    settings.deactivate.mockReturnValue(throwError(() => new Error('x')));
    dialog.confirm.mockReturnValue(of(true));
    open();
    cmp.deactivate();
    expect(toast.error).toHaveBeenCalled();
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('deletes the account only when the confirmation word is typed exactly', () => {
    settings.deleteAccount.mockReturnValue(of(undefined));
    open();
    dialog.prompt.mockReturnValueOnce(of(null));
    cmp.deleteAccount();
    expect(settings.deleteAccount).not.toHaveBeenCalled();
    expect(toast.error).not.toHaveBeenCalled();
    dialog.prompt.mockReturnValueOnce(of('delete me'));
    cmp.deleteAccount();
    expect(settings.deleteAccount).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledTimes(1);
    dialog.prompt.mockReturnValueOnce(of(' DELETE '));
    cmp.deleteAccount();
    expect(settings.deleteAccount).toHaveBeenCalled();
    expect(auth.logout).toHaveBeenCalled();
  });

  it('disables the danger buttons while one action runs', () => {
    const pending = new Subject<void>();
    settings.deactivate.mockReturnValue(pending);
    dialog.confirm.mockReturnValue(of(true));
    open();
    cmp.deactivate();
    refresh(fixture);
    const buttons = Array.from(host(fixture).querySelectorAll('.settings-danger button')) as HTMLButtonElement[];
    expect(buttons).toHaveLength(3);
    expect(buttons.every((b) => b.disabled)).toBe(true);
    pending.complete();
  });

  it('lets the member pick a colour theme', () => {
    open();
    const theme = TestBed.inject(RouThemeService);
    const set = vi.spyOn(theme, 'setTheme');
    const swatches = host(fixture).querySelectorAll('.theme-swatch');
    expect(swatches.length).toBe(cmp.themes.length);
    (swatches[1] as HTMLButtonElement).click();
    expect(set).toHaveBeenCalledWith(cmp.themes[1].id);
    expect(cmp.currentTheme).toBe(theme.currentTheme);
  });
});

describe('PartnerPreferences', () => {
  let fixture: ComponentFixture<PartnerPreferences>;
  let cmp: PartnerPreferences;
  let navigate: ReturnType<typeof vi.fn>;

  function open(): void {
    fixture = createComponent(PartnerPreferences, { providers });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true) as never;
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  it('starts blank when nothing was saved', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    open();
    expect(cmp.form.getRawValue().minAge).toBeNull();
    expect(cmp.form.getRawValue().diets).toEqual([]);
    expect(host(fixture).querySelector('form.prefs-form')).not.toBeNull();
  });

  it('shows the saved preferences, including chosen chips', () => {
    settings.partnerPreferences.mockReturnValue(of({ minAge: 25, maxAge: 32, preferredCommunities: ['Iyer', 'Nair'], preferredDiets: ['VEGETARIAN'] }));
    open();
    expect(cmp.form.controls.minAge.value).toBe(25);
    expect(cmp.form.controls.communities.value).toBe('Iyer, Nair');
    expect(cmp.isChosen('diets', 'VEGETARIAN')).toBe(true);
    expect(host(fixture).querySelectorAll('.prefs-chip.on')).toHaveLength(1);
  });

  it('toggles a chip from its checkbox', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    open();
    const box = host(fixture).querySelector('.prefs-chip input') as HTMLInputElement;
    box.checked = true;
    box.dispatchEvent(new Event('change'));
    expect(cmp.form.controls.diets.value).toHaveLength(1);
    cmp.choose('diets', cmp.form.controls.diets.value[0], false);
    expect(cmp.form.controls.diets.value).toEqual([]);
  });

  it('adds a value picked from a reference list to the typed field and empties the box', () => {
    settings.partnerPreferences.mockReturnValue(of({ preferredCommunities: ['Iyer'] }));
    open();
    cmp.pickers['communities'].setValue('Nair');
    expect(cmp.form.controls.communities.value).toBe('Iyer, Nair');
    expect(cmp.pickers['communities'].value).toBeNull();
    expect(cmp.form.controls.communities.dirty).toBe(true);
  });

  it('does not add a picked value that is already listed', () => {
    settings.partnerPreferences.mockReturnValue(of({ preferredCommunities: ['Iyer'] }));
    open();
    cmp.pickers['communities'].setValue('iyer');
    expect(cmp.form.controls.communities.value).toBe('Iyer');
  });

  it('fills the locations field from both the state and the city boxes', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    open();
    cmp.pickers['locationStates'].setValue('Kerala');
    cmp.pickers['locationCities'].setValue('Pune');
    expect(cmp.form.controls.locations.value).toBe('Kerala, Pune');
  });

  it('fills education and professions from their boxes', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    open();
    cmp.pickers['education'].setValue('B.Tech');
    cmp.pickers['professions'].setValue('Software Professional');
    expect(cmp.form.controls.education.value).toBe('B.Tech');
    expect(cmp.form.controls.professions.value).toBe('Software Professional');
  });

  it('saves a picked value like a typed one', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    settings.savePartnerPreferences.mockReturnValue(of({}));
    open();
    cmp.pickers['communities'].setValue('Nair');
    cmp.save();
    expect(settings.savePartnerPreferences).toHaveBeenCalledWith(expect.objectContaining({ preferredCommunities: ['Nair'] }));
  });

  it('refuses a minimum above its maximum', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    open();
    cmp.form.patchValue({ minAge: 40, maxAge: 30 });
    cmp.save();
    refresh(fixture);
    expect(cmp.rangeError).toBe(true);
    expect(settings.savePartnerPreferences).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    cmp.form.patchValue({ minAge: 20, maxAge: null, minHeightCm: 180, maxHeightCm: 150 });
    cmp.save();
    expect(cmp.rangeError).toBe(true);
    cmp.form.patchValue({ minHeightCm: null, maxHeightCm: null, minAnnualIncome: { code: 'INR', value: 9 }, maxAnnualIncome: { code: 'INR', value: 1 } });
    cmp.save();
    expect(cmp.rangeError).toBe(true);
  });

  it('saves only what was filled in and returns to settings', () => {
    settings.partnerPreferences.mockReturnValue(of(null));
    settings.savePartnerPreferences.mockReturnValue(of({}));
    open();
    cmp.form.patchValue({ minAge: 25, locations: 'Pune, Goa' });
    cmp.save();
    expect(settings.savePartnerPreferences).toHaveBeenCalledWith({ minAge: 25, preferredLocations: ['Pune', 'Goa'] });
    expect(toast.success).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/settings');
  });

  it('shows an error and stays when saving fails; ignores a double save', () => {
    const pending = new Subject<unknown>();
    settings.partnerPreferences.mockReturnValue(of(null));
    settings.savePartnerPreferences.mockReturnValueOnce(pending);
    open();
    cmp.save();
    cmp.save();
    expect(settings.savePartnerPreferences).toHaveBeenCalledTimes(1);
    pending.error(new Error('x'));
    expect(toast.error).toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
    expect(cmp.saving).toBe(false);
  });

  it('shows an error when the preferences cannot be loaded', () => {
    settings.partnerPreferences.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.failed).toBe(true);
    expect(host(fixture).querySelector('form')).toBeNull();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
  });
});
