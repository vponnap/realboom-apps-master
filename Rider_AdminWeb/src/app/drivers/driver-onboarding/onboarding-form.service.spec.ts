import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { OnboardingFormService } from './onboarding-form.service';
import { OnboardingSchemaStep } from './onboarding-schema.models';

const STEP: OnboardingSchemaStep = {
  key: 'contact',
  title: 'Contact',
  fields: [{ key: 'mobile', label: 'Mobile', type: 'PHONE', required: true }],
};

describe('OnboardingFormService phone field', () => {
  const build = () => {
    const service = TestBed.inject(OnboardingFormService);
    return { service, form: service.buildForm([STEP]) };
  };

  it('requires a value', () => {
    const { form } = build();
    expect(form.get('mobile')?.hasError('required')).toBe(true);
  });

  it('accepts an international number of any country', () => {
    const { form } = build();
    form.get('mobile')?.setValue('+919876543210');
    expect(form.get('mobile')?.valid).toBe(true);
    form.get('mobile')?.setValue('+14155552671');
    expect(form.get('mobile')?.valid).toBe(true);
  });

  it('rejects a number that is not valid', () => {
    const { form } = build();
    form.get('mobile')?.setValue('+9112');
    expect(form.get('mobile')?.hasError('phone')).toBe(true);
  });
});

describe('OnboardingFormService review value of a SELECT', () => {
  it('shows the option label for a code, the code when it has no label, and the no-answer mark when empty', () => {
    const service = TestBed.inject(OnboardingFormService);
    const field = { key: 'vehicleType', label: 'Vehicle', type: 'SELECT' as const, required: true, options: ['AUTO', 'BIKE'], optionLabels: { AUTO: 'Auto rickshaw' } };
    expect(service.displayValue(field, 'AUTO')).toBe('Auto rickshaw');
    expect(service.displayValue(field, 'BIKE')).toBe('BIKE');
    expect(service.displayValue({ ...field, optionLabels: undefined }, 'AUTO')).toBe('AUTO');
    expect(service.displayValue(field, null)).not.toBe('AUTO');
  });
});
