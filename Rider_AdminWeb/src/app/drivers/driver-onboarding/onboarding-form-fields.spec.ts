import { TestBed } from '@angular/core/testing';
import { OnboardingFormService } from './onboarding-form.service';
import { OnboardingSchemaField, OnboardingSchemaStep } from './onboarding-schema.models';

const field = (over: Partial<OnboardingSchemaField> & Pick<OnboardingSchemaField, 'key' | 'type'>): OnboardingSchemaField => ({ label: over.key, required: false, ...over });

describe('OnboardingFormService validation, answers and display', () => {
  let service: OnboardingFormService;

  beforeEach(() => {
    service = TestBed.inject(OnboardingFormService);
  });

  const steps = (...fields: OnboardingSchemaField[]): OnboardingSchemaStep[] => [{ key: 's', title: 'S', fields }];

  it('applies required, numeric bounds and length limits', () => {
    const form = service.buildForm(
      steps(
        field({ key: 'age', type: 'NUMBER', required: true, minValue: 18, maxValue: 65 }),
        field({ key: 'name', type: 'TEXT', minLength: 2, maxLength: 4 }),
        field({ key: 'agree', type: 'CHECKBOX', required: true }),
      ),
    );
    form.get('age')?.setValue(10);
    expect(service.errorFor(field({ key: 'age', type: 'NUMBER' }), form.get('age'))).toBeNull();
    form.get('age')?.markAsTouched();
    expect(service.errorFor(field({ key: 'age', type: 'NUMBER' }), form.get('age'))).toEqual({ key: 'adminDrivers.onboardingForm.errors.min', params: { min: 18 } });
    form.get('age')?.setValue(70);
    expect(service.errorFor(field({ key: 'age', type: 'NUMBER' }), form.get('age'))?.params).toEqual({ max: 65 });
    form.get('age')?.setValue(30);
    expect(form.get('age')?.valid).toBe(true);

    form.get('name')?.setValue('a');
    form.get('name')?.markAsTouched();
    expect(service.errorFor(field({ key: 'name', type: 'TEXT' }), form.get('name'))?.params).toEqual({ min: 2 });
    form.get('name')?.setValue('abcdef');
    expect(service.errorFor(field({ key: 'name', type: 'TEXT' }), form.get('name'))?.params).toEqual({ max: 4 });

    expect(form.get('agree')?.value).toBe(false);
    expect(form.get('agree')?.hasError('required')).toBe(true);
  });

  it('validates email and custom patterns with their messages', () => {
    const emailField = field({ key: 'mail', type: 'EMAIL', required: true });
    const patternField = field({ key: 'code', type: 'TEXT', pattern: '^[A-Z]+$', patternErrorMessage: 'Capitals only' });
    const plainPattern = field({ key: 'plain', type: 'TEXT', pattern: '^[0-9]+$' });
    const form = service.buildForm(steps(emailField, patternField, plainPattern));
    form.get('mail')?.setValue('nope');
    form.get('mail')?.markAsTouched();
    expect(service.errorFor(emailField, form.get('mail'))?.key).toBe('adminDrivers.onboardingForm.errors.email');
    form.get('mail')?.setValue('a@b.co');
    expect(form.get('mail')?.valid).toBe(true);
    form.get('mail')?.setValue('');
    expect(service.errorFor(emailField, form.get('mail'))?.key).toBe('adminDrivers.onboardingForm.errors.required');

    form.get('code')?.setValue('abc');
    form.get('code')?.markAsTouched();
    expect(service.errorFor(patternField, form.get('code'))).toEqual({ message: 'Capitals only' });
    form.get('plain')?.setValue('abc');
    form.get('plain')?.markAsTouched();
    expect(service.errorFor(plainPattern, form.get('plain'))?.key).toBe('adminDrivers.onboardingForm.errors.invalid');
    expect(service.errorFor(plainPattern, null)).toBeNull();
    form.get('plain')?.setErrors({ other: true });
    expect(service.errorFor(plainPattern, form.get('plain'))?.key).toBe('adminDrivers.onboardingForm.errors.invalid');
  });

  it('reports a phone error through the phone key', () => {
    const phone = field({ key: 'p', type: 'PHONE' });
    const form = service.buildForm(steps(phone));
    form.get('p')?.setValue('+9112');
    form.get('p')?.markAsTouched();
    expect(service.errorFor(phone, form.get('p'))?.key).toBe('adminDrivers.onboardingForm.errors.phone');
  });

  it('validates a step by touching every field of it', () => {
    const required = field({ key: 'a', type: 'TEXT', required: true });
    const step = steps(required, field({ key: 'b', type: 'TEXT' }), field({ key: 'ghost', type: 'TEXT' }))[0];
    const form = service.buildForm([{ ...step, fields: step.fields.slice(0, 2) }]);
    expect(service.validateStep(form, step)).toBe(false);
    expect(form.get('a')?.touched).toBe(true);
    form.get('a')?.setValue('x');
    expect(service.validateStep(form, step)).toBe(true);
  });

  it('builds answers: skips blanks, converts numbers, keeps required false checkboxes', () => {
    const list = steps(
      field({ key: 'n', type: 'NUMBER' }),
      field({ key: 'c', type: 'CURRENCY' }),
      field({ key: 't', type: 'TEXT' }),
      field({ key: 'blank', type: 'TEXT' }),
      field({ key: 'opt', type: 'CHECKBOX' }),
      field({ key: 'must', type: 'CHECKBOX', required: true }),
    );
    const form = service.buildForm(list);
    form.patchValue({ n: '12', c: '5.5', t: 'hi', blank: '' });
    expect(service.toAnswers(form, list)).toEqual({ n: 12, c: 5.5, t: 'hi', must: false });
  });

  it('formats review values', () => {
    const doc = field({ key: 'd', type: 'DOCUMENT' });
    expect(service.displayValue(doc, 'id1', 'file.pdf')).toBe('file.pdf');
    expect(service.displayValue(doc, 'id1')).toBe('id1');
    expect(service.displayValue(doc, undefined)).toBe('—');
    const box = field({ key: 'b', type: 'CHECKBOX' });
    expect(service.displayValue(box, true)).toBe('✓');
    expect(service.displayValue(box, false)).toBe('—');
    const text = field({ key: 't', type: 'TEXT' });
    expect(service.displayValue(text, 'x')).toBe('x');
    expect(service.displayValue(text, 0)).toBe('0');
    expect(service.displayValue(text, null)).toBe('—');
    expect(service.displayValue(text, '')).toBe('—');
  });
});
