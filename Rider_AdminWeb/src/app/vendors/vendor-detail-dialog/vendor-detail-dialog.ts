import { ChangeDetectorRef, Component, Inject, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../shared/services/api-service';
import { NotificationService } from '../../shared/services/notification-service';
import { TranslateService } from '@ngx-translate/core';
import { VendorRecord } from '../vendors';
import { STATUS_BADGE, VENDOR_DOCUMENT_TYPES, VENDOR_STATUS_LABEL_KEYS } from '../vendors.constants';

export interface VendorDetailDialogData {
  vendor: VendorRecord;
}

@Component({
  selector: 'app-vendor-detail-dialog',
  templateUrl: './vendor-detail-dialog.html',
  styleUrl: './vendor-detail-dialog.scss',
  standalone: false,
})
export class VendorDetailDialog implements OnInit {
  vendor: VendorRecord;
  activeTab: 'business' | 'documents' = 'business';

  // Approval flow: null | 'approve' | 'reject'
  approvalAction: 'approve' | 'reject' | null = null;
  approvalForm!: FormGroup;
  submitting = false;

  readonly documentTypes = VENDOR_DOCUMENT_TYPES;

  constructor(
    @Inject(MAT_DIALOG_DATA) public data: VendorDetailDialogData,
    private dialogRef: MatDialogRef<VendorDetailDialog>,
    private api: ApiService,
    private notify: NotificationService,
    private fb: FormBuilder,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
  ) {
    this.vendor = data.vendor;
  }

  ngOnInit(): void {
    this.approvalForm = this.fb.group({
      notes: [''],
    });
  }

  get vendorId(): string {
    return this.vendor.vendor_id || (this.vendor as any).id || '';
  }

  get isPending(): boolean {
    return this.vendor.status === 'pending_review';
  }

  get isApprove(): boolean {
    return this.approvalAction === 'approve';
  }

  getStatusBadge(status: string): string {
    return STATUS_BADGE[status] || 'badge-secondary';
  }

  formatStatus(status: string): string {
    return (status || '').replace(/_/g, ' ');
  }

  /** Translation key for a vendor status code, or null when the code has no display key. */
  statusKey(status: string): string | null {
    return VENDOR_STATUS_LABEL_KEYS[(status || '').toLowerCase()] ?? null;
  }

  openApproval(action: 'approve' | 'reject'): void {
    this.approvalAction = action;
    this.approvalForm.reset({ notes: '' });
    if (action === 'reject') {
      this.approvalForm.get('notes')!.setValidators([Validators.required]);
    } else {
      this.approvalForm.get('notes')!.clearValidators();
    }
    this.approvalForm.get('notes')!.updateValueAndValidity();
  }

  cancelApproval(): void {
    this.approvalAction = null;
    this.approvalForm.reset({ notes: '' });
  }

  submitApproval(): void {
    if (this.approvalForm.invalid || this.submitting) return;

    const notes = this.approvalForm.value.notes?.trim() || '';
    const vendorId = this.vendor.vendor_id || (this.vendor as any).id;

    if (this.approvalAction === 'reject' && !notes) {
      this.notify.warning(this.translate.instant('adminVendors.detail.toast.reasonRequired'));
      return;
    }

    this.submitting = true;

    const request$ = this.isApprove
      ? this.api.post(`/admin/vendors/${vendorId}/approve`, { notes })
      : this.api.post(`/admin/vendors/${vendorId}/reject`, { reason: notes });

    request$.subscribe({
      next: () => {
        this.notify.success(this.translate.instant(this.isApprove ? 'adminVendors.detail.toast.approved' : 'adminVendors.detail.toast.rejected'));
        this.submitting = false;
        this.cdr.detectChanges();
        this.dialogRef.close('refresh');
      },
      error: (err) => {
        this.notify.error(err.error?.detail || this.translate.instant(this.isApprove ? 'adminVendors.detail.toast.approveFailed' : 'adminVendors.detail.toast.rejectFailed'));
        this.submitting = false;
        this.cdr.detectChanges();
      },
    });
  }

  close(): void {
    this.dialogRef.close();
  }
}
