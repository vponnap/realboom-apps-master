import { ChangeDetectorRef, Component, HostListener, OnInit, OnDestroy, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { Inject, Optional } from '@angular/core';
import { MatDialogRef } from '@angular/material/dialog';
import { Subscription } from 'rxjs';
import { filter } from 'rxjs/operators';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { TranslateService } from '@ngx-translate/core';
import { ROU_PHONE_DEFAULT_COUNTRY, ROU_PHONE_FALLBACK_COUNTRY, rouPhoneValidator, rouReadSetting } from 'rou-shared-lib';
import { AdminUserRecord } from '../admin-users';
import { ROLE_OPTIONS, PERMISSIONS_LIST, DEFAULT_PERMISSIONS } from '../admin-users.constants';

@Component({
  standalone: false,
  selector: 'app-admin-user-dialog',
  templateUrl: './admin-user-dialog.html',
  styleUrls: ['./admin-user-dialog.scss'],
})
export class AdminUserDialog implements OnInit, OnDestroy {
  form!: FormGroup;
  isSubmitting = false;
  showPermissions = false;
  selectedPermissions: string[] = [];

  readonly roleOptions = ROLE_OPTIONS;
  readonly permissionsList = PERMISSIONS_LIST;

  /** Country a phone number without a country code is read in (the app default). */
  private readonly defaultPhoneCountrySetting = inject(ROU_PHONE_DEFAULT_COUNTRY, { optional: true });
  /** The app's default phone country now (it may follow the current organization). */
  private get defaultPhoneCountry(): string {
    return rouReadSetting(this.defaultPhoneCountrySetting, ROU_PHONE_FALLBACK_COUNTRY);
  }
  private roleSub?: Subscription;
  isEdit = false;
  /** Form state as first opened -- drives the "Unsaved changes" pill / discard prompt. */
  private formSnapshot = '';
  private confirmingClose = false;

  constructor(
    private fb: FormBuilder,
    private api: ApiService,
    private notification: NotificationService,
    private appDialog: AppDialogService,
    public dialogRef: MatDialogRef<AdminUserDialog>,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Optional() @Inject(MAT_DIALOG_DATA) public data: AdminUserRecord | null,
  ) {}

  ngOnInit(): void {
    this.isEdit = !!this.data?.id;
    this.form = this.fb.group({
      fullName: ['', [Validators.required]],
      email: ['', [Validators.required, Validators.email]],
      password: ['', this.isEdit ? [] : [Validators.required, Validators.minLength(12)]],
      role: ['', [Validators.required]],
      phone: ['', this.isEdit ? [rouPhoneValidator(this.defaultPhoneCountry)] : [Validators.required, rouPhoneValidator(this.defaultPhoneCountry)]],
    });

    if (this.data) {
      this.form.patchValue({
        fullName: this.data.fullName,
        email: this.data.email,
        role: this.data.role,
      });
      this.form.get('email')?.disable();
      this.selectedPermissions = (this.data.permissions || []).map(p => p.toLowerCase());
    }

    // Auto-assign default permissions when role changes
    this.roleSub = this.form.get('role')!.valueChanges.subscribe((role: string) => {
      this.selectedPermissions = role && DEFAULT_PERMISSIONS[role]
        ? [...DEFAULT_PERMISSIONS[role]]
        : [];
    });

    this.formSnapshot = JSON.stringify({ form: this.form.getRawValue(), permissions: this.selectedPermissions });
    this.interceptDialogClose();
  }

  get hasChanges(): boolean {
    return !!this.form && JSON.stringify({ form: this.form.getRawValue(), permissions: this.selectedPermissions }) !== this.formSnapshot;
  }

  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent): void {
    if (!this.hasChanges) return;
    event.preventDefault();
    event.returnValue = '';
  }

  /** Routes Esc / backdrop clicks through cancel() so they get the same discard prompt as Cancel/X. */
  private interceptDialogClose(): void {
    this.dialogRef.disableClose = true;
    this.dialogRef.backdropClick().subscribe(() => this.cancel());
    this.dialogRef.keydownEvents()
      .pipe(filter((e) => e.key === 'Escape'))
      .subscribe(() => this.cancel());
  }

  ngOnDestroy(): void {
    this.roleSub?.unsubscribe();
  }

  togglePermissions(): void {
    this.showPermissions = !this.showPermissions;
  }

  isPermissionSelected(permId: string): boolean {
    return this.selectedPermissions.includes(permId);
  }

  togglePermission(permId: string): void {
    const idx = this.selectedPermissions.indexOf(permId);
    if (idx >= 0) {
      this.selectedPermissions = this.selectedPermissions.filter(id => id !== permId);
    } else {
      this.selectedPermissions = [...this.selectedPermissions, permId];
    }
  }

  cancel(): void {
    if (!this.hasChanges) {
      this.dialogRef.close(null);
      return;
    }
    if (this.confirmingClose) return;
    this.confirmingClose = true;
    this.appDialog.confirm({
      title: this.translate.instant('adminUsers.dialog.discardTitle'),
      message: this.translate.instant('adminUsers.dialog.discardMessage'),
      icon: 'bi-exclamation-triangle',
      variant: 'warning',
      confirmText: this.translate.instant('adminUsers.dialog.discard'),
      cancelText: this.translate.instant('adminUsers.dialog.stay'),
    }).subscribe((confirmed) => {
      this.confirmingClose = false;
      if (confirmed) this.dialogRef.close(null);
    });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.isSubmitting = true;
    const payload: any = {
      fullName: this.form.value.fullName,
      email: this.form.getRawValue().email,
      role: this.form.value.role,
      permissions: this.selectedPermissions.map(p => p.toUpperCase()),
    };
    if (!this.isEdit) {
      payload.hashedPassword = this.form.value.password;
      payload.phone = this.form.value.phone;
    }

    const request$ = this.isEdit
      ? this.api.put<AdminUserRecord>(`/admin/admin-users/${this.data!.id}`, payload)
      : this.api.post<AdminUserRecord>('/admin/admin-users', payload);

    request$.subscribe({
      next: () => {
        this.notification.success(this.translate.instant(this.isEdit ? 'adminUsers.dialog.updated' : 'adminUsers.dialog.created'));
        this.isSubmitting = false;
        this.cdr.detectChanges();
        this.dialogRef.close(true);
      },
      error: (err) => {
        this.notification.error(err?.error?.detail || this.translate.instant(this.isEdit ? 'adminUsers.dialog.updateFailed' : 'adminUsers.dialog.createFailed'));
        this.isSubmitting = false;
        this.cdr.detectChanges();
      },
    });
  }

  hasError(field: string, error: string): boolean {
    const ctrl = this.form.get(field);
    return !!(ctrl && ctrl.touched && ctrl.hasError(error));
  }
}
