import { Component, Inject, OnInit, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService, rouAmountCode, rouAmountValue } from 'rou-shared-lib';

import { OpsPaymentTransaction, OpsProfile } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { ToastService } from '../../shared/services/toast-service';
import { cellAmount } from '../../shared/utils/table-cells';
import {
  PROFILE_REVIEW_CONFIRM_KEYS,
  PROFILE_REVIEW_PRIVILEGES,
  PROFILE_REVIEW_TOAST_KEYS,
  REVIEW_STATUS_LABEL_KEYS,
  translateCode,
} from '../profile-review.constants';
import { PROFILE_DETAIL_FIELD_LABEL_KEYS, PROFILE_DETAIL_NS, PROFILE_DETAIL_PAYMENT_KEYS } from './profile-detail-dialog.constants';

export interface ProfileDetailDialogData {
  profile: OpsProfile;
}

interface FieldRow {
  label: string;
  value: string | number | null;
  icon: string;
}

@Component({
  selector: 'app-profile-detail-dialog',
  standalone: false,
  templateUrl: './profile-detail-dialog.html',
  styleUrl: './profile-detail-dialog.scss',
})
export class ProfileDetailDialog implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);

  readonly privileges = PROFILE_REVIEW_PRIVILEGES;
  /** The payment history is a separately privileged call; without it the section is hidden and never requested. */
  readonly canViewPayments = this.access.can(PROFILE_REVIEW_PRIVILEGES.paymentsList);
  readonly canDecide = this.access.can([PROFILE_REVIEW_PRIVILEGES.approve, PROFILE_REVIEW_PRIVILEGES.reject]);

  acting = false;

  /**
   * This customer's payment history, loaded alongside the profile so an RM handling a case
   * sees what they've bought without going hunting in the payments console. Read-only here -
   * refunds and overrides stay on that console, where the warnings around them live.
   */
  payments: OpsPaymentTransaction[] = [];
  paymentsLoading = true;

  constructor(
    private readonly dialogRef: MatDialogRef<ProfileDetailDialog>,
    @Inject(MAT_DIALOG_DATA) readonly data: ProfileDetailDialogData,
    private readonly api: ApiService,
    private readonly appDialog: AppDialogService,
    private readonly toast: ToastService,
  ) {}

  ngOnInit(): void {
    if (!this.canViewPayments) {
      this.paymentsLoading = false;
      return;
    }
    this.api
      .get<OpsPaymentTransaction[]>(`/ops/payments/profile/${this.profile.id}`)
      .subscribe({
        next: (payments) => {
          this.payments = payments;
          this.paymentsLoading = false;
        },
        // A payments lookup failing must not blank out the profile the reviewer came for.
        error: () => {
          this.paymentsLoading = false;
        },
      });
  }

  get profile(): OpsProfile {
    return this.data.profile;
  }

  get totalPaid(): string | null {
    const paid = this.payments.filter((payment) => payment.status === 'SUCCEEDED');
    if (paid.length === 0) return null;
    const total = paid.reduce((sum, payment) => sum + (rouAmountValue(payment.amount) ?? 0), 0);
    return cellAmount(total, rouAmountCode(paid[0].amount));
  }

  get age(): number {
    const diff = Date.now() - new Date(this.profile.dateOfBirth).getTime();
    return Math.floor(diff / (365.25 * 24 * 60 * 60 * 1000));
  }

  get basics(): FieldRow[] {
    const p = this.profile;
    const f = PROFILE_DETAIL_FIELD_LABEL_KEYS;
    return [
      { label: this.t(f.maritalStatus), value: this.code('maritalStatus', p.maritalStatus), icon: 'bi-heart' },
      {
        label: this.t(f.height),
        value: p.heightCm ? this.t(`${PROFILE_DETAIL_NS}.heightCm`, { value: p.heightCm }) : null,
        icon: 'bi-rulers',
      },
      { label: this.t(f.community), value: p.community, icon: 'bi-people' },
      { label: this.t(f.religion), value: p.religion, icon: 'bi-building' },
      { label: this.t(f.motherTongue), value: p.motherTongue, icon: 'bi-translate' },
      { label: this.t(f.gothram), value: p.gothram, icon: 'bi-star' },
      { label: this.t(f.nakshatra), value: p.nakshatra, icon: 'bi-moon-stars' },
    ];
  }

  get careerAndLifestyle(): FieldRow[] {
    const p = this.profile;
    const f = PROFILE_DETAIL_FIELD_LABEL_KEYS;
    return [
      { label: this.t(f.education), value: p.education, icon: 'bi-mortarboard' },
      { label: this.t(f.profession), value: p.profession, icon: 'bi-briefcase' },
      { label: this.t(f.annualIncome), value: p.annualIncome ? cellAmount(p.annualIncome) : null, icon: 'bi-cash-coin' },
      { label: this.t(f.diet), value: this.code('diet', p.diet), icon: 'bi-egg-fried' },
      { label: this.t(f.bodyType), value: this.code('bodyType', p.bodyType), icon: 'bi-person' },
      { label: this.t(f.familyType), value: this.code('familyType', p.familyType), icon: 'bi-house' },
      { label: this.t(f.familyValues), value: this.code('familyValues', p.familyValues), icon: 'bi-diagram-3' },
      { label: this.t(f.createdBy), value: this.code('createdBy', p.createdBy), icon: 'bi-pencil-square' },
    ];
  }

  /** Label for the review status pill; the raw code still drives the pill's colour class. */
  get reviewStatusLabel(): string {
    const key = REVIEW_STATUS_LABEL_KEYS[this.profile.reviewStatus];
    return key ? this.t(key) : this.profile.reviewStatus;
  }

  /** Name of a payment line: the product, or a translated fallback by transaction type. */
  paymentName(payment: OpsPaymentTransaction): string {
    return (
      payment.productName ??
      this.t(payment.type === 'SUBSCRIPTION' ? PROFILE_DETAIL_PAYMENT_KEYS.subscription : PROFILE_DETAIL_PAYMENT_KEYS.creditPack)
    );
  }

  /** Translated payment status; an unknown code is shown as-is. */
  paymentStatusLabel(status: string): string {
    return translateCode((key, params) => this.t(key, params), PROFILE_DETAIL_PAYMENT_KEYS.statusPrefix, status);
  }

  /** The "N paid across M payment(s)" line, or null while nothing has succeeded. */
  get totalPaidLabel(): string | null {
    const total = this.totalPaid;
    return total ? this.t(PROFILE_DETAIL_PAYMENT_KEYS.total, { total, count: this.payments.length }) : null;
  }

  get location(): string {
    return (
      [this.profile.city, this.profile.state, this.profile.country].filter((v) => v).join(', ') ||
      '—'
    );
  }

  close(changed = false): void {
    this.dialogRef.close(changed);
  }

  approve(): void {
    if (!this.access.can(PROFILE_REVIEW_PRIVILEGES.approve)) return;
    this.appDialog
      .confirm({
        icon: 'bi-check-circle',
        title: this.t(PROFILE_REVIEW_CONFIRM_KEYS.approve.title, { name: this.profile.fullName }),
        message: this.t(PROFILE_REVIEW_CONFIRM_KEYS.approve.message),
        confirmLabel: this.t(PROFILE_REVIEW_CONFIRM_KEYS.approve.confirmLabel),
        withNotes: true,
        notesLabel: this.t(PROFILE_REVIEW_CONFIRM_KEYS.approve.notesLabel),
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.acting = true;
        this.api
          .post(`/ops/profiles/${this.profile.id}/approve`, { notes: notes || undefined })
          .subscribe({
            next: () => {
              this.toast.success(this.t(PROFILE_REVIEW_TOAST_KEYS.approved));
              this.close(true);
            },
            error: () => {
              this.acting = false;
              this.toast.error(this.t(PROFILE_REVIEW_TOAST_KEYS.approveFailed));
            },
          });
      });
  }

  reject(): void {
    if (!this.access.can(PROFILE_REVIEW_PRIVILEGES.reject)) return;
    this.appDialog
      .confirm({
        icon: 'bi-x-circle',
        title: this.t(PROFILE_REVIEW_CONFIRM_KEYS.reject.title, { name: this.profile.fullName }),
        message: this.t(PROFILE_REVIEW_CONFIRM_KEYS.reject.message),
        confirmLabel: this.t(PROFILE_REVIEW_CONFIRM_KEYS.reject.confirmLabel),
        destructive: true,
        withNotes: true,
        notesLabel: this.t(PROFILE_REVIEW_CONFIRM_KEYS.reject.notesLabel),
        notesRequired: true,
      })
      .subscribe((notes) => {
        if (notes === null) return;
        this.acting = true;
        this.api.post(`/ops/profiles/${this.profile.id}/reject`, { notes }).subscribe({
          next: () => {
            this.toast.success(this.t(PROFILE_REVIEW_TOAST_KEYS.rejected));
            this.close(true);
          },
          error: () => {
            this.acting = false;
            this.toast.error(this.t(PROFILE_REVIEW_TOAST_KEYS.rejectFailed));
          },
        });
      });
  }

  private t(key: string, params?: Record<string, unknown>): string {
    return this.translate.instant(key, params);
  }

  /** Translated label for an enum code of this profile (`null` stays empty; unknown codes show raw). */
  private code(group: string, code: string | null): string | null {
    return code ? translateCode((key, params) => this.t(key, params), `${PROFILE_DETAIL_NS}.${group}`, code) : null;
  }
}
