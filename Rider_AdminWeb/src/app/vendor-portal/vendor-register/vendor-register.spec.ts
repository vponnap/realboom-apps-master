import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { VendorPortal } from '../vendor-portal';
import { GST_REGEX, REGISTER_STEPS } from './vendor-register.constants';
import { VendorRegister } from './vendor-register';

describe('VendorRegister', () => {
  const api = { post: vi.fn() };
  const router = { navigate: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };

  beforeEach(() => {
    api.post.mockReset();
    router.navigate.mockReset();
    notify.success.mockReset();
    notify.error.mockReset();
    sessionStorage.clear();
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
  });
  afterEach(() => sessionStorage.clear());

  function create(): VendorRegister {
    const c = TestBed.runInInjectionContext(
      () => new VendorRegister(new FormBuilder(), api as unknown as ApiService, notify as unknown as NotificationService, router as unknown as Router, TestBed.inject(TranslateService)),
    );
    c.ngOnInit();
    return c;
  }

  const business = { business_name: 'Acme', owner_name: 'Ann', email: 'a@b.com', phone: '9876543210', city: 'Pune' };
  const tax = { gst_number: '22AAAAA0000A1Z5', pan_number: 'abcde1234f' };
  const bank = { account_number: '123456', ifsc: 'sbin0001234', account_name: 'Acme' };

  it('exposes the wizard config and the GST pattern', () => {
    const c = create();
    expect(c.steps).toBe(REGISTER_STEPS);
    expect(GST_REGEX.test('22AAAAA0000A1Z5')).toBe(true);
    expect(GST_REGEX.test('bad')).toBe(false);
    expect(new VendorPortal()).toBeTruthy();
  });

  it('reports progress and step state', () => {
    const c = create();
    expect(c.progressPercent).toBe(0);
    expect(c.isStepActive(0)).toBe(true);
    expect(c.isStepActive(1)).toBe(false);
    c.currentStep = 2;
    expect(c.progressPercent).toBeCloseTo(66.67, 1);
    expect(c.isStepCompleted(1)).toBe(true);
    expect(c.isStepCompleted(2)).toBe(false);
  });

  it('reads the fleet size, defaulting to 10 when the field is cleared', () => {
    const c = create();
    expect(c.fleetSize).toBe(10);
    c.fleetForm.patchValue({ expected_fleet_size: 25 });
    expect(c.fleetSize).toBe(25);
    c.fleetForm.patchValue({ expected_fleet_size: null });
    expect(c.fleetSize).toBe(10);
  });

  it('toggles vehicle types', () => {
    const c = create();
    c.toggleVehicleType('Bike');
    c.toggleVehicleType('Auto');
    expect(c.isVehicleSelected('Bike')).toBe(true);
    c.toggleVehicleType('Bike');
    expect(c.isVehicleSelected('Bike')).toBe(false);
    expect(c.selectedVehicleTypes).toEqual(['Auto']);
  });

  it('blocks step 0 until the business form is valid, then advances', () => {
    const c = create();
    c.nextStep();
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.businessIncomplete');
    expect(c.currentStep).toBe(0);
    c.businessForm.patchValue(business);
    c.submitError = 'old';
    c.nextStep();
    expect(c.currentStep).toBe(1);
    expect(c.submitError).toBe('');
  });

  it.each([
    [{ gst_number: '', pan_number: '' }, 'taxBoth'],
    [{ gst_number: '22AAAAA0000A1Z', pan_number: 'ABCDE1234F' }, 'gstLength'],
    [{ gst_number: '22AAAAA0000A1X5', pan_number: 'ABCDE1234F' }, 'gstFormat'],
    [{ gst_number: '22AAAAA0000A1Z5', pan_number: 'ABC' }, 'panLength'],
  ])('step 1 reports %j as %s', (value, key) => {
    const c = create();
    c.currentStep = 1;
    c.taxForm.patchValue(value);
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith(`adminVendorPortal.register.toast.${key}`);
  });

  it('step 1 falls back to a generic tax message and passes a valid form', () => {
    const c = create();
    c.currentStep = 1;
    c.taxForm.patchValue(tax);
    c.taxForm.setErrors({ other: true });
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.taxCheck');
    c.taxForm.setErrors(null);
    expect(c.validateCurrentStep()).toBe(true);
  });

  it('step 2 checks the fleet range and that a vehicle type is chosen', () => {
    const c = create();
    c.currentStep = 2;
    c.fleetForm.patchValue({ expected_fleet_size: 5 });
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.fleetRange');
    c.fleetForm.patchValue({ expected_fleet_size: 20 });
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.vehicleRequired');
    c.toggleVehicleType('Bike');
    expect(c.validateCurrentStep()).toBe(true);
  });

  it('step 3 checks the bank details', () => {
    const c = create();
    c.currentStep = 3;
    c.bankForm.patchValue({ ...bank, ifsc: 'short' });
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.ifscLength');
    c.bankForm.patchValue({ account_name: '' , ifsc: 'sbin0001234'});
    expect(c.validateCurrentStep()).toBe(false);
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.bankIncomplete');
    c.bankForm.patchValue(bank);
    expect(c.validateCurrentStep()).toBe(true);
  });

  it('rejects an unknown step', () => {
    const c = create();
    c.currentStep = 9;
    expect(c.validateCurrentStep()).toBe(false);
  });

  it('moves back, never below the first step, and never past the last', () => {
    const c = create();
    c.submitError = 'x';
    c.prevStep();
    expect(c.currentStep).toBe(0);
    expect(c.submitError).toBe('');
    c.currentStep = 3;
    c.bankForm.patchValue(bank);
    c.nextStep();
    expect(c.currentStep).toBe(3);
    c.prevStep();
    expect(c.currentStep).toBe(2);
  });

  function readyToSubmit(): VendorRegister {
    const c = create();
    c.businessForm.patchValue(business);
    c.taxForm.patchValue(tax);
    c.fleetForm.patchValue({ expected_fleet_size: 12 });
    c.bankForm.patchValue(bank);
    c.selectedVehicleTypes = ['Bike'];
    c.currentStep = 3;
    return c;
  }

  it('does not submit an invalid step or a second time while submitting', () => {
    const c = create();
    c.currentStep = 3;
    c.onSubmit();
    expect(api.post).not.toHaveBeenCalled();
    const d = readyToSubmit();
    d.submitting = true;
    d.onSubmit();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('posts the normalised payload and continues to the documents page', () => {
    api.post.mockReturnValue(of({ vendor_id: 'v9' }));
    const c = readyToSubmit();
    c.onSubmit();
    expect(api.post).toHaveBeenCalledWith('/vendors/register', {
      ...business,
      gst_number: '22AAAAA0000A1Z5',
      pan_number: 'ABCDE1234F',
      expected_fleet_size: 12,
      vehicle_types: ['Bike'],
      bank_details: { account_number: '123456', ifsc: 'SBIN0001234', account_name: 'Acme' },
    });
    expect(sessionStorage.getItem('bestride_vendor_application_id')).toBe('v9');
    expect(notify.success).toHaveBeenCalledWith('adminVendorPortal.register.toast.success');
    expect(router.navigate).toHaveBeenCalledWith(['/vendor/documents'], { state: { vendor_id: 'v9' } });
    expect(c.submitting).toBe(false);
  });

  it('accepts an id returned as "id"', () => {
    api.post.mockReturnValue(of({ id: 'v10' }));
    readyToSubmit().onSubmit();
    expect(router.navigate).toHaveBeenCalledWith(['/vendor/documents'], { state: { vendor_id: 'v10' } });
  });

  it('reports a response without a vendor id', () => {
    api.post.mockReturnValue(of(null));
    const c = readyToSubmit();
    c.onSubmit();
    expect(c.submitError).toBe('adminVendorPortal.register.toast.noVendorId');
    expect(notify.error).toHaveBeenCalledWith('adminVendorPortal.register.toast.noVendorId');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it.each([
    [{ error: { detail: 'duplicate gst' } }, 'duplicate gst'],
    [{}, 'adminVendorPortal.register.toast.failed'],
  ])('reports a server failure %j', (err, expected) => {
    api.post.mockReturnValue(throwError(() => err));
    const c = readyToSubmit();
    c.onSubmit();
    expect(c.submitError).toBe(expected);
    expect(notify.error).toHaveBeenCalledWith(expected);
    expect(c.submitting).toBe(false);
  });
});
