import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormGroupDirective } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { ROU_REFERENCE_FETCHER, RouReferencePage } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SelfRegistrationFeatures } from '../../core/models/self-registration.models';
import { SelfRegistrationConfigService } from '../../core/services/self-registration-config.service';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { Register } from './register';
import { RegisterSchema } from './register.models';
import { RegisterService } from './register.service';
import { searchableSelect } from '../../shared/testing/searchable-select.testing';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const SCHEMA: RegisterSchema = {
  version: 1,
  steps: [
    {
      key: 'about', title: 'About you',
      fields: [
        { key: 'fullName', label: 'Full name', type: 'TEXT', required: true },
        { key: 'email', label: 'Email', type: 'EMAIL', required: true },
        { key: 'gender', label: 'Gender', type: 'SELECT', required: true, options: ['Male', 'Female'] },
        { key: 'age', label: 'Age', type: 'NUMBER', pattern: '^[0-9]+$', patternErrorMessage: 'Digits only' },
        { key: 'terms', label: 'I agree', type: 'CHECKBOX', required: true },
        { key: 'photo', label: 'Photo', type: 'DOCUMENT' },
      ],
    },
  ],
};
const features = (over: Partial<SelfRegistrationFeatures> = {}): SelfRegistrationFeatures => ({ registrationEnabled: true, passwordAtSignup: true, plansVisible: true, selfPurchase: false, ...over });

describe('Register', () => {
  const register = { schema: vi.fn(), createSubmission: vi.fn(), saveAnswers: vi.fn(), sendEmailCode: vi.fn(), start: vi.fn(), current: null as unknown };
  const config = { features: vi.fn() };
  const fetcher = vi.fn();
  const navigate = vi.fn();
  let fixture: ComponentFixture<Register>;
  let screen: Register;

  function open(): void {
    fixture = createComponent(Register, {
      providers: [
        { provide: RegisterService, useValue: register },
        { provide: SelfRegistrationConfigService, useValue: config },
        { provide: ROU_REFERENCE_FETCHER, useValue: fetcher },
      ],
    });
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockImplementation(navigate as never);
    screen = fixture.componentInstance;
    refresh(fixture);
  }
  const fillValid = () => screen.form.setValue({ fullName: ' Asha Rao ', email: 'asha@example.com', gender: 'Female', age: '31', terms: true });
  const submit = () => {
    fixture.debugElement.query(By.directive(FormGroupDirective)).injector.get(FormGroupDirective).onSubmit(new Event('submit'));
    refresh(fixture);
  };

  beforeEach(() => {
    TestBed.resetTestingModule();
    for (const m of [register.schema, register.createSubmission, register.saveAnswers, register.sendEmailCode, register.start, config.features, fetcher, navigate]) m.mockReset();
    register.current = null;
    config.features.mockReturnValue(of(features()));
    register.schema.mockReturnValue(of(SCHEMA));
    register.createSubmission.mockReturnValue(of({ id: 's1', status: 'IN_PROGRESS' }));
    register.saveAnswers.mockReturnValue(of({ id: 's1', status: 'IN_PROGRESS' }));
    register.sendEmailCode.mockReturnValue(of(30));
    fetcher.mockReturnValue(of({ content: [] }));
  });
  afterEach(() => vi.restoreAllMocks());

  it('builds the form from the published fields and leaves out the ones that need a file', () => {
    open();
    expect(screen.state).toBe('ready');
    expect(host(fixture).querySelector('[data-testid="field-fullName"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="field-gender"]')?.tagName).toBe('ROU-SEARCHABLE-SELECT');
    expect(host(fixture).querySelector('[data-testid="field-terms"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="field-photo"]')).toBeNull();
    expect(textOf(host(fixture).querySelector('[data-testid="register-step"]'))).toBe('Step 1 of 2');
  });

  it('shows that sign-up is closed, and never asks for the form, when the deployment switched it off', () => {
    config.features.mockReturnValue(of(features({ registrationEnabled: false })));
    open();
    expect(screen.state).toBe('disabled');
    expect(register.schema).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('[data-testid="register-disabled"]')).not.toBeNull();
    expect(host(fixture).querySelector('[data-testid="register-form"]')).toBeNull();
  });

  it('says so, and can retry, when the form cannot be loaded or has no email field', () => {
    register.schema.mockReturnValueOnce(throwError(() => new Error('down')));
    open();
    expect(screen.state).toBe('failed');
    expect(host(fixture).querySelector('[data-testid="register-load-failed"]')).not.toBeNull();

    register.schema.mockReturnValueOnce(of({ version: 1, steps: [{ key: 'a', title: 'A', fields: [{ key: 'fullName', label: 'Name', type: 'TEXT' }] }] }));
    screen.load();
    expect(screen.state).toBe('failed');

    register.schema.mockReturnValueOnce(of(SCHEMA));
    screen.load();
    refresh(fixture);
    expect(screen.state).toBe('ready');
  });

  it('checks every required field before calling anything, and shows the form own message for a pattern', () => {
    open();
    submit();
    expect(register.createSubmission).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('[data-testid="error-fullName"]')).not.toBeNull();
    expect(textOf(host(fixture).querySelector('[data-testid="error-fullName"]'))).toBe('This field is required.');

    screen.form.patchValue({ age: 'abc' });
    screen.form.get('age')?.markAsTouched();
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('[data-testid="error-age"]'))).toBe('Digits only');

    screen.form.patchValue({ fullName: 'A', email: 'not-an-email' });
    screen.form.get('email')?.markAsTouched();
    refresh(fixture);
    expect(textOf(host(fixture).querySelector('[data-testid="error-email"]'))).toBe('Please check this value.');
  });

  it('opens the submission, stores the answers, emails the code and moves on to the verify step', () => {
    open();
    fillValid();
    submit();

    expect(register.createSubmission).toHaveBeenCalledTimes(1);
    expect(register.saveAnswers).toHaveBeenCalledWith('s1', { fullName: 'Asha Rao', email: 'asha@example.com', gender: 'Female', age: 31, terms: true });
    expect(register.start).toHaveBeenCalledWith({ submissionId: 's1', email: 'asha@example.com', answers: expect.objectContaining({ email: 'asha@example.com' }) });
    expect(register.sendEmailCode).toHaveBeenCalledWith('asha@example.com');
    expect(navigate).toHaveBeenCalledWith('/register/verify');
  });

  const MOBILE_SCHEMA: RegisterSchema = {
    version: 1,
    steps: [{ key: 'contact', title: 'Contact', fields: [
      { key: 'mobile', label: 'Mobile Number', type: 'PHONE', required: true },
      { key: 'email', label: 'Email', type: 'EMAIL', required: true },
    ] }],
  };

  it('sends a mobile number typed without a country code as +country digits, using the deployment calling code', () => {
    register.schema.mockReturnValue(of(MOBILE_SCHEMA));
    config.features.mockReturnValue(of(features({ defaultCountryCode: '+44' })));
    open();
    screen.form.setValue({ mobile: '07911 123456', email: 'asha@example.com' });
    submit();

    expect(register.saveAnswers).toHaveBeenCalledWith('s1', { mobile: '+447911123456', email: 'asha@example.com' });
    // the shared phone picker starts on the deployment's country and shows its calling code
    expect(screen.countryIso).toBe('GB');
    expect(host(fixture).querySelector('rou-phone-number-input .phone-number-input__dial')?.textContent).toContain('+44');
    expect(host(fixture).querySelector('[data-testid="hint-mobile"]')).toBeNull();
  });

  it('uses the shared phone picker for a PHONE field and a plain input for the others', () => {
    register.schema.mockReturnValue(of(MOBILE_SCHEMA));
    open();

    const el = host(fixture);
    expect(el.querySelectorAll('rou-phone-number-input').length).toBe(1);
    expect(el.querySelector('input[data-testid="field-email"]')).not.toBeNull();
    expect(el.querySelector('input[data-testid="field-mobile"]')).toBeNull();
  });

  it('keeps the picker on the app default country when the deployment calling code is unknown', () => {
    register.schema.mockReturnValue(of(MOBILE_SCHEMA));
    config.features.mockReturnValue(of(features({ defaultCountryCode: '+9999' })));
    open();

    expect(screen.countryIso).toBe('IN');
  });

  it('assumes +91 when the deployment does not say, and refuses a number that cannot be one before calling anything', () => {
    register.schema.mockReturnValue(of(MOBILE_SCHEMA));
    open();
    screen.form.setValue({ mobile: '123', email: 'asha@example.com' });
    submit();

    expect(register.createSubmission).not.toHaveBeenCalled();
    expect(textOf(host(fixture).querySelector('[data-testid="error-mobile"]'))).toContain('+919876543210');
    expect(textOf(host(fixture).querySelector('[data-testid="error-mobile"]'))).toContain('+91');

    screen.form.setValue({ mobile: '9876543210', email: 'asha@example.com' });
    submit();
    expect(register.saveAnswers).toHaveBeenCalledWith('s1', { mobile: '+919876543210', email: 'asha@example.com' });
  });

  const PROFILE_SCHEMA: RegisterSchema = {
    version: 1,
    steps: [{ key: 'basics', title: 'Basics', fields: [
      { key: 'email', label: 'Email', type: 'EMAIL', required: true },
      { key: 'gender', label: 'Gender', type: 'SELECT', required: true, options: ['MALE', 'FEMALE'] },
      { key: 'maritalStatus', label: 'Marital status', type: 'SELECT', required: true, options: ['NEVER_MARRIED', 'AWAITING_DIVORCE'] },
      { key: 'religion', label: 'Religion', type: 'SELECT', options: ['Hindu'] },
      { key: 'dateOfBirth', label: 'Date of birth', type: 'DATE', required: true },
    ] }],
  };

  it('shows the translated name of an enum option but sends its code', () => {
    register.schema.mockReturnValue(of(PROFILE_SCHEMA));
    open();

    const options = (key: string): string[] =>
      ((searchableSelect(fixture, `[data-testid="field-${key}"]`) as unknown as { choices: ReadonlyArray<{ label: string }> }).choices ?? []).map((c) => c.label.trim());
    // the test translations return the key for an unknown name, so an enum option falls back to the code
    expect(options('religion')).toContain('Hindu');
    expect(screen.optionLabel(PROFILE_SCHEMA.steps[0].fields[1], 'MALE')).toBeTruthy();
    expect(screen.optionLabel(PROFILE_SCHEMA.steps[0].fields[3], 'Hindu')).toBe('Hindu');
    const gender = fixture.componentInstance.fields.find((f) => f.key === 'gender')!;
    const translate = fixture.componentRef.injector.get(TranslateService);
    translate.setTranslation('en', { customerApp: { profile: { enums: { Gender: { MALE: 'Male' } } } } });
    translate.use('en');
    expect(screen.optionLabel(gender, 'MALE')).toBe('Male');
    expect(screen.optionLabel(gender, 'FEMALE')).toBe('FEMALE');
  });

  it('opens the date-of-birth calendar 18 years back and refuses a younger or future date', () => {
    register.schema.mockReturnValue(of(PROFILE_SCHEMA));
    open();

    const input = host(fixture).querySelector('input[data-testid="field-dateOfBirth"]') as HTMLInputElement;
    const bounds = screen.birthDateBounds;
    expect(input.getAttribute('max')).toBe(bounds.max);
    expect(input.getAttribute('min')).toBe(bounds.min);
    expect(bounds.max < new Date().toISOString().slice(0, 4) + '-12-31').toBe(true);
    const eighteenYearsAgo = new Date().getFullYear() - 18;
    expect(bounds.max.startsWith(String(eighteenYearsAgo))).toBe(true);

    const today = new Date().toISOString().slice(0, 10);
    screen.form.patchValue({ dateOfBirth: today });
    screen.form.get('dateOfBirth')?.markAsTouched();
    refresh(fixture);
    expect(screen.form.get('dateOfBirth')?.hasError('minAge')).toBe(true);
    expect(host(fixture).querySelector('[data-testid="error-dateOfBirth"]')).not.toBeNull();
    screen.form.patchValue({ email: 'a@b.com', gender: 'MALE', maritalStatus: 'NEVER_MARRIED' });
    submit();
    expect(register.createSubmission).not.toHaveBeenCalled();
  });

  it('names the deployment organization when it fixes one', () => {
    config.features.mockReturnValue(of(features({ organizationCode: 'ACME' })));
    open();
    fillValid();
    submit();

    expect(register.createSubmission).toHaveBeenCalledWith('ACME');
  });

  it('reuses the submission already opened when the member comes back to change their details', () => {
    register.current = { submissionId: 'kept', email: 'old@example.com', answers: {} };
    open();
    fillValid();
    submit();

    expect(register.createSubmission).not.toHaveBeenCalled();
    expect(register.saveAnswers).toHaveBeenCalledWith('kept', expect.anything());
  });

  it('shows the translated message of a known error code, the service text of an unknown one, and a fallback otherwise', () => {
    open();
    fillValid();
    register.sendEmailCode.mockReturnValueOnce(throwError(() => ({ error: { errorCode: 'OTP_RATE_LIMITED', message: 'x' } })));
    submit();
    expect(textOf(host(fixture).querySelector('[data-testid="register-error"]'))).toContain('Too many attempts');
    expect(navigate).not.toHaveBeenCalled();

    register.sendEmailCode.mockReturnValueOnce(throwError(() => ({ error: { message: 'Server says no' } })));
    submit();
    expect(textOf(host(fixture).querySelector('[data-testid="register-error"]'))).toContain('Server says no');

    register.sendEmailCode.mockReturnValueOnce(throwError(() => new Error('boom')));
    submit();
    expect(textOf(host(fixture).querySelector('[data-testid="register-error"]'))).toContain('Something went wrong');
  });

  describe('drop-downs over the reference lists', () => {
    const PLACES: RegisterSchema = {
      version: 1,
      steps: [{ key: 'where', title: 'Where', fields: [
        { key: 'email', label: 'Email', type: 'EMAIL', required: true },
        { key: 'religion', label: 'Religion', type: 'TEXT' },
        { key: 'country', label: 'Country', type: 'TEXT' },
        { key: 'state', label: 'State', type: 'TEXT' },
        { key: 'city', label: 'City', type: 'TEXT' },
      ] }],
    };
    const page = (...values: string[]): RouReferencePage => ({ content: values.map((value) => ({ value })) });
    const BY_CATEGORY: Record<string, (parent?: string | null) => RouReferencePage> = {
      RELIGION: () => page('Hindu', 'Muslim'),
      COUNTRY: () => page('India', 'Nepal'),
      STATE: (parent) => page(...(parent === 'India' ? ['Karnataka'] : parent === 'Nepal' ? ['Bagmati'] : [])),
      CITY: (parent) => page(...(parent === 'Karnataka' ? ['Mysuru'] : [])),
    };
    const dropdown = (key: string) => host(fixture).querySelector<HTMLInputElement>('rou-searchable-select #reg-' + key);
    const rows = () => Array.from(document.querySelectorAll('.rou-ss-panel__option')).map((row) => row.textContent?.trim());
    const choose = (key: string, value: string) => {
      dropdown(key)!.click();
      refresh(fixture);
      (Array.from(document.querySelectorAll('.rou-ss-panel__option')).find((row) => row.textContent?.trim() === value) as HTMLElement).click();
      refresh(fixture);
    };

    beforeEach(() => {
      register.schema.mockReturnValue(of(PLACES));
      fetcher.mockImplementation((category: string, parent?: string | null) => of(BY_CATEGORY[category](parent)));
    });
    afterEach(() => document.querySelectorAll('.cdk-overlay-container').forEach((node) => (node.innerHTML = '')));

    it('draws a searchable drop-down with the whole list for a reference field, and a plain input for the others', () => {
      open();
      expect(dropdown('religion')?.getAttribute('role')).toBe('combobox');
      expect(host(fixture).querySelector('#reg-email')?.closest('rou-searchable-select')).toBeNull();
      expect(host(fixture).querySelectorAll('datalist').length).toBe(0);

      dropdown('religion')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Hindu', 'Muslim', 'Other / not listed']);
    });

    it('stores the chosen display name and lets a value that is not listed through', () => {
      open();
      choose('religion', 'Muslim');
      expect(screen.form.get('religion')?.value).toBe('Muslim');

      choose('country', 'Other / not listed');
      const typed = host(fixture).querySelector<HTMLInputElement>('rou-searchable-select #reg-country')!;
      typed.value = 'Atlantis';
      typed.dispatchEvent(new Event('input'));
      expect(screen.form.get('country')?.value).toBe('Atlantis');
    });

    it('waits for the country before the state, and for the state before the city, asking for each under its parent', () => {
      open();
      expect(dropdown('state')?.disabled).toBe(true);
      expect(host(fixture).textContent).toContain('Choose Country first');
      expect(fetcher).not.toHaveBeenCalledWith('STATE', expect.anything());

      choose('country', 'India');
      expect(dropdown('state')?.disabled).toBe(false);
      expect(fetcher).toHaveBeenCalledWith('STATE', 'India');
      expect(dropdown('city')?.disabled).toBe(true);

      choose('state', 'Karnataka');
      expect(fetcher).toHaveBeenCalledWith('CITY', 'Karnataka');
      dropdown('city')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Mysuru', 'Other / not listed']);
    });

    it('clears the state and city when the country is changed', () => {
      open();
      choose('country', 'India');
      choose('state', 'Karnataka');
      screen.form.patchValue({ city: 'Mysuru' });

      choose('country', 'Nepal');
      expect(screen.form.get('state')?.value).toBe('');
      expect(screen.form.get('city')?.value).toBe('');
      dropdown('state')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Bagmati', 'Other / not listed']);
    });

    it('shows a disabled control with a spinner while a list is being read, not an empty box', () => {
      const pending = new Subject<RouReferencePage>();
      fetcher.mockImplementation((category: string) => (category === 'RELIGION' ? pending : of(page('India'))));
      open();

      expect(dropdown('religion')?.readOnly).toBe(true);
      expect(dropdown('religion')?.placeholder).toBe('Loading…');
      expect(host(fixture).querySelector('rou-searchable-select .rou-ss__spinner')).toBeTruthy();

      pending.next(page('Hindu'));
      refresh(fixture);
      expect(dropdown('religion')?.readOnly).toBe(false);
    });

    it('says so, keeps the field usable as free text and asks again on Retry when a list cannot be read (a 401 was once silent)', () => {
      let denied = true;
      fetcher.mockImplementation((category: string, parent?: string | null) =>
        category === 'RELIGION' && denied ? throwError(() => new Error('401')) : of(BY_CATEGORY[category](parent)));
      open();

      const notice = host(fixture).querySelector('rou-searchable-select .rou-ss__notice');
      expect(notice?.textContent).toContain('Could not load the list');
      expect(dropdown('religion')?.disabled).toBe(false);

      denied = false;
      (notice!.querySelector('.rou-ss__link') as HTMLButtonElement).click();
      refresh(fixture);
      expect(fetcher.mock.calls.filter(([category]) => category === 'RELIGION').length).toBe(2);
      dropdown('religion')!.click();
      refresh(fixture);
      expect(rows()).toEqual(['Hindu', 'Muslim', 'Other / not listed']);
    });
  });
});
