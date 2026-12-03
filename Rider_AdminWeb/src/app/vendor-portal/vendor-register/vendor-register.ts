import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators, AbstractControl } from '@angular/forms';
import { Router } from '@angular/router';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { finalize } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_FALLBACK_COUNTRY, rouPhoneValidator, rouReadSetting } from 'rou-shared-lib';
import { GST_REGEX, REGISTER_STEPS, VEHICLE_TYPES } from './vendor-register.constants';

@Component({
  selector: 'app-vendor-register',
  templateUrl: './vendor-register.html',
  styleUrl: './vendor-register.scss',
  standalone: false,
})
export class VendorRegister implements OnInit {
  /** Country a phone number without a country code is read in (the app default). */
  private readonly defaultPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (it may follow the current organization). */
  private get defaultPhoneCountry(): string {
    return rouReadSetting(this.defaultPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }

  currentStep = 0;
  submitting = false;
  submitError = '';
  readonly vehicleTypes = VEHICLE_TYPES;
  selectedVehicleTypes: string[] = [];

  readonly steps = REGISTER_STEPS;

  businessForm!: FormGroup;
  taxForm!: FormGroup;
  fleetForm!: FormGroup;
  bankForm!: FormGroup;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notify: NotificationService,
    private router: Router,
    private translate: TranslateService,
  ) {}

  ngOnInit(): void {
    this.businessForm = this.fb.group({
      business_name: ['', Validators.required],
      owner_name:    ['', Validators.required],
      email:         ['', [Validators.required, Validators.email]],
      phone:         ['', [Validators.required, rouPhoneValidator(this.defaultPhoneCountry)]],
      city:          ['', Validators.required],
    });

    this.taxForm = this.fb.group({
      gst_number: ['', [Validators.required, Validators.minLength(15), Validators.maxLength(15), Validators.pattern(GST_REGEX)]],
      pan_number: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(10)]],
    });

    this.fleetForm = this.fb.group({
      expected_fleet_size: [10, [Validators.required, Validators.min(10), Validators.max(40)]],
    });

    this.bankForm = this.fb.group({
      account_number: ['', Validators.required],
      ifsc:           ['', [Validators.required, Validators.minLength(11), Validators.maxLength(11)]],
      account_name:   ['', Validators.required],
    });
  }

  get fleetSize(): number {
    return this.fleetForm.get('expected_fleet_size')?.value ?? 10;
  }

  get progressPercent(): number {
    return (this.currentStep / (this.steps.length - 1)) * 100;
  }

  isStepActive(index: number): boolean {
    return index <= this.currentStep;
  }

  isStepCompleted(index: number): boolean {
    return index < this.currentStep;
  }

  toggleVehicleType(type: string): void {
    const idx = this.selectedVehicleTypes.indexOf(type);
    if (idx > -1) {
      this.selectedVehicleTypes = this.selectedVehicleTypes.filter(t => t !== type);
    } else {
      this.selectedVehicleTypes = [...this.selectedVehicleTypes, type];
    }
  }

  isVehicleSelected(type: string): boolean {
    return this.selectedVehicleTypes.includes(type);
  }

  validateCurrentStep(): boolean {
    switch (this.currentStep) {
      case 0:
        if (this.businessForm.invalid) {
          this.businessForm.markAllAsTouched();
          this.notify.error(this.translate.instant('adminVendorPortal.register.toast.businessIncomplete'));
          return false;
        }
        return true;

      case 1:
        if (this.taxForm.invalid) {
          this.taxForm.markAllAsTouched();
          const gstCtrl = this.taxForm.get('gst_number');
          const panCtrl = this.taxForm.get('pan_number');
          if (gstCtrl?.errors?.['required'] || panCtrl?.errors?.['required']) {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.taxBoth'));
          } else if (gstCtrl?.errors?.['minlength'] || gstCtrl?.errors?.['maxlength']) {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.gstLength'));
          } else if (gstCtrl?.errors?.['pattern']) {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.gstFormat'));
          } else if (panCtrl?.errors?.['minlength'] || panCtrl?.errors?.['maxlength']) {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.panLength'));
          } else {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.taxCheck'));
          }
          return false;
        }
        return true;

      case 2:
        if (this.fleetForm.invalid) {
          this.fleetForm.markAllAsTouched();
          this.notify.error(this.translate.instant('adminVendorPortal.register.toast.fleetRange'));
          return false;
        }
        if (this.selectedVehicleTypes.length === 0) {
          this.notify.error(this.translate.instant('adminVendorPortal.register.toast.vehicleRequired'));
          return false;
        }
        return true;

      case 3:
        if (this.bankForm.invalid) {
          this.bankForm.markAllAsTouched();
          const ifscCtrl = this.bankForm.get('ifsc');
          if (ifscCtrl?.errors?.['minlength'] || ifscCtrl?.errors?.['maxlength']) {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.ifscLength'));
          } else {
            this.notify.error(this.translate.instant('adminVendorPortal.register.toast.bankIncomplete'));
          }
          return false;
        }
        return true;

      default:
        return false;
    }
  }

  nextStep(): void {
    if (this.validateCurrentStep()) {
      this.submitError = '';
      this.currentStep = Math.min(this.currentStep + 1, this.steps.length - 1);
    }
  }

  prevStep(): void {
    this.submitError = '';
    this.currentStep = Math.max(this.currentStep - 1, 0);
  }

  onSubmit(): void {
    if (!this.validateCurrentStep() || this.submitting) return;

    this.submitting = true;
    this.submitError = '';
    const bv = this.businessForm.value;
    const tv = this.taxForm.value;
    const fv = this.fleetForm.value;
    const bankv = this.bankForm.value;

    const payload = {
      business_name:        bv.business_name,
      owner_name:           bv.owner_name,
      email:                bv.email,
      phone:                bv.phone,
      city:                 bv.city,
      gst_number:           (tv.gst_number as string).toUpperCase(),
      pan_number:           (tv.pan_number as string).toUpperCase(),
      expected_fleet_size:  parseInt(fv.expected_fleet_size, 10),
      vehicle_types:        this.selectedVehicleTypes,
      bank_details: {
        account_number: bankv.account_number,
        ifsc:           (bankv.ifsc as string).toUpperCase(),
        account_name:   bankv.account_name,
      },
    };

    this.api.post<any>('/vendors/register', payload)
      .pipe(finalize(() => {
        this.submitting = false;
      }))
      .subscribe({
      next: (res) => {
        const vendorId = res?.vendor_id || res?.id;
        if (!vendorId) {
          this.submitError = this.translate.instant('adminVendorPortal.register.toast.noVendorId');
          this.notify.error(this.submitError);
          return;
        }
        sessionStorage.setItem('bestride_vendor_application_id', vendorId);
        this.notify.success(this.translate.instant('adminVendorPortal.register.toast.success'));
        this.router.navigate(['/vendor/documents'], { state: { vendor_id: vendorId } });
      },
      error: (err) => {
        this.submitError = err.error?.detail || this.translate.instant('adminVendorPortal.register.toast.failed');
        this.notify.error(this.submitError);
      },
    });
  }
}
