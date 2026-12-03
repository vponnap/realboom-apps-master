import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { beforeEach, describe, expect, it } from 'vitest';
import { RouSharedLibModule } from '../../rou-shared-lib.module';
import { RouLegalProfileForm } from './rou-legal-profile-form';
import { RouLegalProfile } from './rou-legal-profile.model';
import { rouEmptyLegalProfile } from './rou-legal-profile.rules';
import { ROU_LEGAL_PROFILE_TEXTS, ROU_LEGAL_PROFILE_DEFAULT_TEXTS } from './rou-legal-profile.texts';

@Component({
  imports: [RouSharedLibModule, ReactiveFormsModule],
  template: `<rou-legal-profile-form [formControl]="control" [countries]="countries" [showAllErrors]="showAll" defaultCountry="IN"></rou-legal-profile-form>`,
})
class Host {
  control = new FormControl<RouLegalProfile | null>(null);
  countries = [{ value: 'IN', label: 'India (IN)' }, { value: 'AE', label: 'United Arab Emirates (AE)' }];
  showAll = false;
}

describe('RouLegalProfileForm', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;
  let form: RouLegalProfileForm;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Host],
      providers: [{ provide: ROU_LEGAL_PROFILE_TEXTS, useValue: { ...ROU_LEGAL_PROFILE_DEFAULT_TEXTS, error: (key: string) => `T:${key}` } }],
    }).compileComponents();
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    fixture.detectChanges();
    form = fixture.debugElement.query(By.directive(RouLegalProfileForm)).componentInstance;
  });

  function render(): void {
    fixture.componentRef.changeDetectorRef.markForCheck();
    fixture.detectChanges();
  }

  it('shows the saved profile and reports edits to the control', () => {
    host.control.setValue({ ...rouEmptyLegalProfile(), legalName: 'Acme Pvt Ltd', taxIds: [{ type: 'PAN', value: 'ABCDE1234F' }], version: 2 });
    render();
    const inputs = fixture.nativeElement.querySelectorAll('input[type=text]') as NodeListOf<HTMLInputElement>;
    expect(inputs[0].value).toBe('Acme Pvt Ltd');
    form.setField('tradingName', 'Acme Rides');
    expect(host.control.value?.tradingName).toBe('Acme Rides');
    expect(host.control.value?.version).toBe(2);
    expect(host.control.valid).toBe(true);
  });

  it('is invalid with a wrong tax id and shows the translated message once the field is left', () => {
    form.setField('registrationCountry', 'IN');
    form.addTaxId();
    expect(host.control.value?.taxIds[0].type).toBe('PAN');
    form.setTaxId(0, 'value', 'nope');
    render();
    expect(host.control.invalid).toBe(true);
    expect(form.fieldError('taxIds.0.value')).toBe('');
    form.touch('taxIds.0.value');
    render();
    expect(fixture.nativeElement.textContent).toContain('T:legalProfile.invalidTaxId');
    form.removeTaxId(0);
    expect(host.control.valid).toBe(true);
  });

  it('adds the next unused tax type each time', () => {
    form.setField('registrationCountry', 'IN');
    form.addTaxId();
    form.addTaxId();
    expect(host.control.value?.taxIds.map((t) => t.type)).toEqual(['PAN', 'GSTIN']);
  });

  it('keeps a registered address only once something is typed, starting in the default country', () => {
    form.setAddress('REGISTERED', 'line1', '12 MG Road');
    expect(host.control.value?.addresses).toEqual([
      { kind: 'REGISTERED', line1: '12 MG Road', line2: null, city: '', region: null, postalCode: null, country: 'IN' },
    ]);
    form.setAddress('REGISTERED', 'line1', '');
    expect(host.control.value?.addresses).toEqual([]);
  });

  it('adds and drops the operating address, and clears the postal code for a country without them', () => {
    form.setOperatingDifferent(true);
    expect(form.hasOperatingAddress).toBe(true);
    form.setAddress('OPERATING', 'postalCode', '12345');
    form.setAddress('OPERATING', 'country', 'AE');
    expect(form.address('OPERATING')?.postalCode).toBeNull();
    expect(form.noPostalCodes('OPERATING')).toBe(true);
    form.setOperatingDifferent(false);
    expect(host.control.value?.addresses).toEqual([]);
  });

  it('shows every error after a save attempt', () => {
    form.setAddress('REGISTERED', 'line1', 'x');
    host.showAll = true;
    render();
    expect(form.fieldError('addresses.REGISTERED.city')).toBe('T:legalProfile.addressRequired');
    expect(host.control.errors?.['legalProfile'].length).toBeGreaterThan(0);
  });

  it('can be disabled by the form', () => {
    host.control.disable();
    render();
    expect(form.disabled).toBe(true);
    expect((fixture.nativeElement.querySelector('select') as HTMLSelectElement).disabled).toBe(true);
  });
});
