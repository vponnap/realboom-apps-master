import { formatNumber } from '@angular/common';
import { Component, ElementRef, LOCALE_ID, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { AbstractControl, FormBuilder, FormControl, ValidationErrors, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import {
  ROU_AMOUNT_DEFAULT_CURRENCY, RouAmount, RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem, rouAmountValue, rouMoneyText,
  rouReadSetting,
} from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { AuthService } from '../../shared/services/auth-service';
import { NotificationService } from '../../shared/services/notification-service';
import {
  CLASS_CODE_MAX,
  COMMISSION_CURRENCY_CODE,
  COMMISSION_MANAGE_PERMISSION,
  COMMISSION_ROW_ACTION_PRIVILEGES,
  COMMISSION_STAT_CARDS,
  COMMISSION_TABLE_COLUMNS,
  COMMISSION_TYPES,
  COMMISSION_TYPE_LABEL_KEYS,
  COMMISSION_VALUE_DIGITS,
  DEFAULT_COMMISSION_TYPE,
  DESCRIPTION_MAX,
  REASON_MAX,
} from './class-commissions.constants';
import { ClassCommission, CommissionFormValue, CommissionType, UpdateClassCommission } from './class-commissions.models';
import { TrainCommissionService } from './class-commissions.service';
import { commissionValueParts, diffCommission, flatAmountOf, maxValueFor } from './class-commissions.utils';

@Component({
  selector: 'app-train-admin-class-commissions',
  standalone: false,
  templateUrl: './class-commissions.html',
  styleUrl: './class-commissions.scss',
})
export class TrainAdminClassCommissions implements OnInit, OnDestroy {
  private readonly service = inject(TrainCommissionService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly auth = inject(AuthService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly locale = inject(LOCALE_ID);
  private readonly fb = inject(FormBuilder);
  private readonly appCurrencySetting = inject(ROU_AMOUNT_DEFAULT_CURRENCY, { optional: true });
  private readonly destroy$ = new Subject<void>();

  readonly types = COMMISSION_TYPES;
  readonly classCodeMax = CLASS_CODE_MAX;
  readonly descriptionMax = DESCRIPTION_MAX;

  columns: RouCommonTableColumn<ClassCommission>[] = [];
  statCards: RouStatCardItem[] = [];
  rows: ClassCommission[] = [];
  loading = true;
  errorMessage = '';

  /** True while the add/edit section replaces the list (no drawer or dialog). */
  formOpen = false;
  editing: ClassCommission | null = null;
  /** Row awaiting the inline delete confirmation. */
  pendingDelete: ClassCommission | null = null;
  /** Edit awaiting the inline confirmation (a reason is required before saving). */
  pendingEdit: { original: ClassCommission; patch: UpdateClassCommission } | null = null;
  readonly reasonMax = REASON_MAX;
  readonly reason = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(REASON_MAX)] });
  reasonTouched = false;
  private trigger: HTMLElement | null = null;

  @ViewChild('formHeading') set formHeading(el: ElementRef<HTMLElement> | undefined) {
    if (el) setTimeout(() => el.nativeElement.focus());
  }
  saving = false;
  formError = '';

  readonly form = this.fb.nonNullable.group({
    class_code: ['', [Validators.required, Validators.maxLength(CLASS_CODE_MAX)]],
    commission_type: [DEFAULT_COMMISSION_TYPE as CommissionType, [Validators.required]],
    /** The percentage (percentage commissions). */
    commission_value: [null as number | null, [(c: AbstractControl) => this.requiredFor(c, 'percentage'), Validators.min(0), (c: AbstractControl) => this.capValidator(c)]],
    /** The amount `{ code, value }` (flat commissions). */
    commission_amount: [null as RouAmount | null, [(c: AbstractControl) => this.requiredFor(c, 'flat'), (c: AbstractControl) => this.capValidator(c)]],
    description: ['', [Validators.maxLength(DESCRIPTION_MAX)]],
  });

  get canManage(): boolean {
    return this.auth.canAccess(COMMISSION_MANAGE_PERMISSION);
  }

  /** The actions column is shown only to users who can manage and hold at least one row-action privilege. */
  get showActions(): boolean {
    return this.canManage && this.access.can(COMMISSION_ROW_ACTION_PRIVILEGES);
  }

  get reasonMissing(): boolean {
    return this.reasonTouched && !this.reason.value.trim();
  }

  /** The value control of the form's type: the percentage or the amount. */
  get valueControl(): AbstractControl {
    return this.form.controls.commission_type.value === 'percentage' ? this.form.controls.commission_value : this.form.controls.commission_amount;
  }

  /** Currency of a new flat commission: the organisation's (the train service takes flat amounts in it). */
  get commissionCurrency(): string {
    return rouReadSetting(this.appCurrencySetting, COMMISSION_CURRENCY_CODE).toUpperCase();
  }

  get isEdit(): boolean {
    return this.editing !== null;
  }

  /** Current maximum of the value field (class cap and 100 for percentages), or null. */
  get maxValue(): number | null {
    return maxValueFor(this.form.controls.class_code.value, this.form.controls.commission_type.value);
  }

  ngOnInit(): void {
    this.columns = this.buildColumns();
    this.form.controls.class_code.valueChanges.pipe(takeUntil(this.destroy$)).subscribe(() => this.revalidateValue());
    this.form.controls.commission_type.valueChanges.pipe(takeUntil(this.destroy$)).subscribe(() => this.revalidateValue());
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.service
      .list()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (rows) => {
          this.loading = false;
          this.rows = rows ?? [];
          this.statCards = this.buildStatCards();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainCommissions.loadError');
        },
      });
  }

  typeLabel(type: string): string {
    const key = COMMISSION_TYPE_LABEL_KEYS[type];
    if (!key) return type;
    const text = this.translate.instant(key);
    return text === key ? type : text;
  }

  openCreate(): void {
    this.trigger = document.activeElement as HTMLElement | null;
    this.pendingDelete = null;
    this.pendingEdit = null;
    this.editing = null;
    this.formError = '';
    this.form.reset({ class_code: '', commission_type: DEFAULT_COMMISSION_TYPE, commission_value: null, commission_amount: null, description: '' });
    this.form.controls.class_code.enable();
    this.formOpen = true;
  }

  openEdit(row: ClassCommission): void {
    this.trigger = document.activeElement as HTMLElement | null;
    this.pendingDelete = null;
    this.pendingEdit = null;
    this.editing = row;
    this.formError = '';
    this.form.reset({
      class_code: row.class_code,
      commission_type: row.commission_type,
      commission_value: row.commission_type === 'percentage' && row.commission_value !== null ? Number(row.commission_value) : null,
      commission_amount: row.commission_type === 'percentage' ? null : flatAmountOf(row, this.commissionCurrency),
      description: row.description ?? '',
    });
    this.form.controls.class_code.disable();
    this.formOpen = true;
  }

  closeForm(): void {
    if (this.saving) return;
    this.formOpen = false;
    this.pendingEdit = null;
    const trigger = this.trigger;
    this.trigger = null;
    setTimeout(() => trigger?.focus());
  }

  submit(): void {
    this.formError = '';
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue() as CommissionFormValue;
    if (this.editing) {
      this.saveEdit(this.editing, value);
    } else {
      this.saveCreate(value);
    }
  }

  requestRemove(row: ClassCommission): void {
    this.pendingDelete = row;
  }

  cancelRemove(): void {
    this.pendingDelete = null;
  }

  confirmRemove(): void {
    const row = this.pendingDelete;
    if (!row) return;
    this.service
      .remove(row.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.pendingDelete = null;
          this.notifier.success(this.translate.instant('adminTrainCommissions.toast.deleted', { code: row.class_code }));
          this.load();
        },
        error: (e: unknown) => this.errors.notify(e, 'adminTrainCommissions.deleteError'),
      });
  }

  cancelEditConfirm(): void {
    this.pendingEdit = null;
  }

  /** Applies a confirmed edit; the mandatory reason is sent and recorded as the rule's last change reason. */
  confirmEdit(): void {
    const pending = this.pendingEdit;
    if (!pending) return;
    this.reasonTouched = true;
    if (!this.reason.value.trim() || this.reason.invalid) return;
    this.saving = true;
    this.service
      .update(pending.original.id, { ...pending.patch, reason: this.reason.value.trim() })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.pendingEdit = null;
          this.afterSave('adminTrainCommissions.toast.updated', pending.original.class_code);
        },
        error: (e: unknown) => this.saveFailed(e),
      });
  }

  private buildStatCards(): RouStatCardItem[] {
    return COMMISSION_STAT_CARDS.map((c) => ({
      label: this.translate.instant(c.labelKey),
      value: c.type === null ? this.rows.length : this.rows.filter((r) => r.commission_type === c.type).length,
      icon: c.icon,
      tone: c.tone,
    }));
  }

  /** Column headings in the current language plus the plain-text cell renderers. */
  private buildColumns(): RouCommonTableColumn<ClassCommission>[] {
    const renderers: Readonly<Record<string, (row: ClassCommission) => string>> = {
      commission_type: (r) => this.typeLabel(r.commission_type),
      commission_value: (r) => {
        if (r.commission_type === 'percentage') {
          return r.commission_value === null ? '' : `${formatNumber(r.commission_value, this.locale, COMMISSION_VALUE_DIGITS)}%`;
        }
        const amount = flatAmountOf(r, this.commissionCurrency);
        return amount ? rouMoneyText(amount.value, amount.code, this.locale) : '';
      },
      description: (r) => r.description || this.translate.instant('adminShared.fields.none'),
    };
    return COMMISSION_TABLE_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }

  private saveCreate(value: CommissionFormValue): void {
    this.saving = true;
    this.service
      .create({
        class_code: value.class_code,
        commission_type: value.commission_type,
        ...commissionValueParts(value),
        ...(value.description.trim() ? { description: value.description.trim() } : {}),
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => this.afterSave('adminTrainCommissions.toast.created', value.class_code),
        error: (e: unknown) => this.saveFailed(e),
      });
  }

  private saveEdit(original: ClassCommission, value: CommissionFormValue): void {
    const patch = diffCommission(original, value, this.commissionCurrency);
    if (Object.keys(patch).length === 0) {
      this.closeForm();
      return;
    }
    // A money/config change: confirmed inline with a mandatory reason before the update is sent.
    this.reason.reset('');
    this.reasonTouched = false;
    this.pendingEdit = { original, patch };
  }

  private afterSave(toastKey: string, code: string): void {
    this.saving = false;
    this.formOpen = false;
    this.notifier.success(this.translate.instant(toastKey, { code }));
    this.load();
  }

  private saveFailed(e: unknown): void {
    this.saving = false;
    this.formError = this.errors.messageFor(e, 'adminTrainCommissions.saveError');
  }

  private revalidateValue(): void {
    this.form.controls.commission_value.updateValueAndValidity({ emitEvent: false });
    this.form.controls.commission_amount.updateValueAndValidity({ emitEvent: false });
  }

  /** Required only when the form's type is {@code type} (the other value is not sent). */
  private requiredFor(control: AbstractControl, type: CommissionType): ValidationErrors | null {
    if (control.parent?.get('commission_type')?.value !== type) return null;
    const raw = control.value as RouAmount | number | null;
    const value = raw !== null && typeof raw === 'object' ? rouAmountValue(raw) : raw;
    return value === null || value === undefined || (value as unknown) === '' ? { required: true } : null;
  }

  private capValidator(control: AbstractControl): ValidationErrors | null {
    const value = control.value as RouAmount | number | null;
    const raw = value !== null && typeof value === 'object' ? rouAmountValue(value) : value;
    if (raw === null || raw === undefined || (raw as unknown) === '') return null;
    const parent = control.parent;
    const max = maxValueFor(parent?.get('class_code')?.value as string, parent?.get('commission_type')?.value as CommissionType);
    return max !== null && Number(raw) > max ? { maxValue: { max } } : null;
  }
}
