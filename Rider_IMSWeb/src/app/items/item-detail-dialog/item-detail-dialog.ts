import { ChangeDetectorRef, Component, Inject, OnInit } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { Item, ReasonedActionRequest } from '../../shared/models/models';
import { ItemStatus } from '../../shared/models/enums';

export interface ItemDetailDialogData {
  itemId: string;
}

@Component({
  selector: 'app-item-detail-dialog',
  templateUrl: './item-detail-dialog.html',
  styleUrls: ['./item-detail-dialog.scss'],
  standalone: false,
})
export class ItemDetailDialog implements OnInit {
  item: Item | null = null;
  loading = false;
  actionLoading = false;

  constructor(
    public dialogRef: MatDialogRef<ItemDetailDialog>,
    @Inject(MAT_DIALOG_DATA) public data: ItemDetailDialogData,
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.loadItem();
  }

  loadItem(): void {
    this.loading = true;
    this.api.get<Item>(`/v1/items/${this.data.itemId}`).subscribe({
      next: (item) => {
        this.item = item;
        this.loading = false;
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.notify.error(this.getErrorMessage(err, 'Failed to load item details'));
        this.loading = false;
        this.cdr.detectChanges();
        this.dialogRef.close();
      },
    });
  }

  close(): void {
    this.dialogRef.close();
  }

  submitForApproval(): void {
    if (!this.item) return;
    this.appDialog.confirm({
      title: 'Submit for approval',
      message: `Submit ${this.item.sku} for approval? It will move from DRAFT to PENDING APPROVAL.`,
      icon: 'bi-send-check',
      confirmText: 'Submit',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/submit`), 'Item submitted for approval', 'Failed to submit item');
    });
  }

  approveItem(): void {
    if (!this.item) return;
    this.appDialog.confirm({
      title: 'Approve item',
      message: `Approve ${this.item.sku}? It will become ACTIVE.`,
      icon: 'bi-patch-check',
      confirmText: 'Approve',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/approve`), 'Item approved', 'Failed to approve item');
    });
  }

  rejectItem(): void {
    if (!this.item) return;
    this.appDialog.form({
      title: 'Reject item',
      message: `Reject ${this.item.sku} back to DRAFT. Please provide a reason.`,
      icon: 'bi-x-circle',
      variant: 'warning',
      confirmText: 'Reject',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this item being rejected?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const payload: ReasonedActionRequest = { reason: result['reason'], override: false };
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/reject`, payload), 'Item rejected', 'Failed to reject item');
    });
  }

  restrictItem(): void {
    if (!this.item) return;
    this.appDialog.confirm({
      title: 'Restrict item',
      message: `Restrict ${this.item.sku}? Movement of this item will be limited.`,
      icon: 'bi-shield-exclamation',
      variant: 'warning',
      confirmText: 'Restrict',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/restrict`), 'Item restricted', 'Failed to restrict item');
    });
  }

  discontinueItem(): void {
    if (!this.item) return;
    this.appDialog.form({
      title: 'Discontinue item',
      message: `Discontinue ${this.item.sku}. Please provide a reason.`,
      icon: 'bi-slash-circle',
      variant: 'warning',
      confirmText: 'Discontinue',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this item being discontinued?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const payload: ReasonedActionRequest = { reason: result['reason'], override: false };
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/discontinue`, payload), 'Item discontinued', 'Failed to discontinue item');
    });
  }

  reinstateItem(): void {
    if (!this.item) return;
    this.appDialog.form({
      title: 'Reinstate item',
      message: `Reinstate ${this.item.sku} back to ACTIVE. Please provide a reason.`,
      icon: 'bi-arrow-counterclockwise',
      confirmText: 'Reinstate',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this item being reinstated?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const payload: ReasonedActionRequest = { reason: result['reason'], override: false };
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/reinstate`, payload), 'Item reinstated', 'Failed to reinstate item');
    });
  }

  markObsolete(): void {
    if (!this.item) return;
    this.appDialog.confirm({
      title: 'Mark obsolete',
      message: `Mark ${this.item.sku} as OBSOLETE? This is a terminal state and cannot be undone.`,
      icon: 'bi-archive',
      variant: 'danger',
      confirmText: 'Mark Obsolete',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/items/${this.item!.id}/obsolete`), 'Item marked obsolete', 'Failed to mark item obsolete');
    });
  }

  private runAction(request: any, successMessage: string, failureMessage: string): void {
    this.actionLoading = true;
    request.subscribe({
      next: () => {
        this.notify.success(successMessage);
        this.actionLoading = false;
        this.cdr.detectChanges();
        this.loadItem();
      },
      error: (err: any) => {
        this.notify.error(this.getErrorMessage(err, failureMessage));
        this.actionLoading = false;
        this.cdr.detectChanges();
      },
    });
  }

  canSubmit(status: ItemStatus): boolean {
    return status === 'DRAFT';
  }

  canApproveOrReject(status: ItemStatus): boolean {
    return status === 'PENDING_APPROVAL';
  }

  canRestrictOrDiscontinue(status: ItemStatus): boolean {
    return status === 'ACTIVE';
  }

  canReinstate(status: ItemStatus): boolean {
    return status === 'RESTRICTED' || status === 'DISCONTINUED';
  }

  canMarkObsolete(status: ItemStatus): boolean {
    return status === 'ACTIVE' || status === 'RESTRICTED' || status === 'DISCONTINUED';
  }

  isTerminal(status: ItemStatus): boolean {
    return status === 'OBSOLETE';
  }

  getStatusBadgeClass(status: ItemStatus): string {
    const map: Record<ItemStatus, string> = {
      DRAFT: 'badge-status badge-draft',
      PENDING_APPROVAL: 'badge-status badge-pending',
      ACTIVE: 'badge-status badge-active',
      RESTRICTED: 'badge-status badge-restricted',
      DISCONTINUED: 'badge-status badge-discontinued',
      OBSOLETE: 'badge-status badge-obsolete',
    };
    return map[status] || 'badge-status badge-draft';
  }

  formatStatus(status: string): string {
    return status?.replace(/_/g, ' ').toUpperCase() || '';
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.title || fallback;
  }
}
