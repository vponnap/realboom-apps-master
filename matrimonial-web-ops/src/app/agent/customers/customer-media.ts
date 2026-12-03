import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';

import { AgentReferral, ApiErrorEnvelope } from '../../shared/models/models';
import { ToastService } from '../../shared/services/toast-service';
import { FranchiseMatrimonyService } from '../franchise/franchise-matrimony.service';
import {
  CUSTOMER_MEDIA_KEYS, CUSTOMER_MEDIA_PRIVILEGES, HOROSCOPE_ACCEPT, MEDIA_CUSTOMER_QUERY_PARAM, MIN_PARTNER_AGE, PHOTO_ACCEPT,
} from './customer-media.constants';
import { PreferenceInput } from './customer-media.models';
import { CustomerMediaService } from './customer-media.service';

/**
 * What an agent adds to a customer's profile for them: photos, the horoscope, and what they look for in a partner. The customer must be
 * one the agent manages; the server refuses anyone else.
 */
@Component({
  selector: 'app-customer-media',
  standalone: false,
  templateUrl: './customer-media.html',
})
export class CustomerMedia implements OnInit {
  private readonly service = inject(CustomerMediaService);
  private readonly customersService = inject(FranchiseMatrimonyService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  readonly privileges = CUSTOMER_MEDIA_PRIVILEGES;
  readonly photoAccept = PHOTO_ACCEPT;
  readonly horoscopeAccept = HOROSCOPE_ACCEPT;

  customers: AgentReferral[] = [];
  userId = '';
  busy = false;
  private photo: File | null = null;
  private horoscope: File | null = null;

  readonly preferenceForm = this.fb.nonNullable.group({
    minAge: MIN_PARTNER_AGE,
    maxAge: 40,
    minHeightCm: '',
    maxHeightCm: '',
    communities: '',
    locations: '',
    education: '',
    professions: '',
  });

  ngOnInit(): void {
    this.customersService.customers().subscribe({
      next: (page) => {
        this.customers = page.content;
        const preselected = this.route.snapshot.queryParamMap.get(MEDIA_CUSTOMER_QUERY_PARAM);
        if (preselected) {
          this.userId = preselected;
        }
      },
      error: () => (this.customers = []),
    });
  }

  customerLabel(customer: AgentReferral): string {
    return customer.fullName ?? customer.email ?? customer.referredUserId;
  }

  pickPhoto(event: Event): void {
    this.photo = (event.target as HTMLInputElement).files?.[0] ?? null;
  }

  pickHoroscope(event: Event): void {
    this.horoscope = (event.target as HTMLInputElement).files?.[0] ?? null;
  }

  uploadPhoto(): void {
    if (!this.requireCustomer() || !this.requireFile(this.photo)) {
      return;
    }
    this.run(this.service.uploadPhoto(this.userId, this.photo as File), CUSTOMER_MEDIA_KEYS.photoAdded, (result) => {
      // The same picture is already on another profile of the organization: tell the agent, without saying whose.
      const duplicates = (result as { possibleDuplicates?: number | null }).possibleDuplicates ?? 0;
      if (duplicates > 0) {
        this.toast.info(this.translate.instant(CUSTOMER_MEDIA_KEYS.duplicatePhoto, { count: duplicates }));
      }
    });
  }

  uploadHoroscope(): void {
    if (!this.requireCustomer() || !this.requireFile(this.horoscope)) {
      return;
    }
    this.run(this.service.uploadHoroscope(this.userId, this.horoscope as File), CUSTOMER_MEDIA_KEYS.horoscopeAdded);
  }

  savePreference(): void {
    if (!this.requireCustomer()) {
      return;
    }
    const value = this.preferenceForm.getRawValue();
    if (value.minAge < MIN_PARTNER_AGE || value.maxAge < value.minAge) {
      this.toast.error(this.translate.instant(CUSTOMER_MEDIA_KEYS.ages));
      return;
    }
    const input: PreferenceInput = {
      minAge: value.minAge,
      maxAge: value.maxAge,
      minHeightCm: this.numberOrNull(value.minHeightCm),
      maxHeightCm: this.numberOrNull(value.maxHeightCm),
      preferredCommunities: this.list(value.communities),
      preferredLocations: this.list(value.locations),
      preferredEducation: this.list(value.education),
      preferredProfessions: this.list(value.professions),
    };
    this.run(this.service.savePreference(this.userId, input), CUSTOMER_MEDIA_KEYS.preferenceSaved);
  }

  private run(call: Observable<unknown>, toastKey: string, after?: (result: unknown) => void): void {
    if (this.busy) {
      return;
    }
    this.busy = true;
    call.subscribe({
      next: (result) => {
        this.busy = false;
        this.toast.success(this.translate.instant(toastKey));
        after?.(result);
      },
      error: (err: HttpErrorResponse) => {
        this.busy = false;
        const envelope = err.error as ApiErrorEnvelope | undefined;
        this.toast.error(envelope?.message || this.translate.instant(CUSTOMER_MEDIA_KEYS.failed));
      },
    });
  }

  private requireCustomer(): boolean {
    if (!this.userId) {
      this.toast.error(this.translate.instant(CUSTOMER_MEDIA_KEYS.chooseCustomer));
      return false;
    }
    return true;
  }

  private requireFile(file: File | null): boolean {
    if (!file) {
      this.toast.error(this.translate.instant(CUSTOMER_MEDIA_KEYS.chooseFile));
      return false;
    }
    return true;
  }

  private numberOrNull(text: string): number | null {
    const value = Number(text);
    return text.trim() === '' || Number.isNaN(value) ? null : value;
  }

  /** A comma-separated text as a list without empty entries. */
  private list(text: string): string[] {
    return text.split(',').map((item) => item.trim()).filter((item) => item.length > 0);
  }
}
