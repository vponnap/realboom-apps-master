import { ChangeDetectorRef, Component } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { OpenReceiptRequest, ReceiptDocument } from '../shared/models/models';
import { RECEIPT_SOURCE_TYPES, ReceiptSourceType, ReceiptState } from '../shared/models/enums';

interface NewReceiptForm {
  sourceType: ReceiptSourceType | '';
  sourceRef: string;
  legalEntityId: string;
  siteId: string;
  supplierRef: string;
  blindReason: string;
  blindApprover: string;
}

function emptyNewReceiptForm(): NewReceiptForm {
  return {
    sourceType: '',
    sourceRef: '',
    legalEntityId: '',
    siteId: '',
    supplierRef: '',
    blindReason: '',
    blindApprover: '',
  };
}

@Component({
  selector: 'app-receiving',
  templateUrl: './receiving.html',
  styleUrls: ['./receiving.scss'],
  standalone: false,
})
export class Receiving {
  readonly sourceTypes = RECEIPT_SOURCE_TYPES;

  // ReceiptController has no list/search endpoint (only POST /v1/receipts and
  // GET /v1/receipts/{id}) -- so, exactly like the Ledger module, this page keeps a session-only,
  // in-memory log of receipts opened or created in this browser session. It is not a persisted
  // history view and resets on page reload.
  sessionReceipts: ReceiptDocument[] = [];

  showNewReceiptPanel = false;
  creating = false;
  newReceipt: NewReceiptForm = emptyNewReceiptForm();

  openByIdValue = '';
  openingById = false;

  constructor(
    private api: ApiService,
    private notify: NotificationService,
    private router: Router,
    private route: ActivatedRoute,
    private cdr: ChangeDetectorRef,
  ) {}

  get isBlind(): boolean {
    return this.newReceipt.sourceType === 'BLIND';
  }

  toggleNewReceiptPanel(): void {
    this.showNewReceiptPanel = !this.showNewReceiptPanel;
    if (!this.showNewReceiptPanel) {
      this.newReceipt = emptyNewReceiptForm();
    }
  }

  cancelNewReceipt(): void {
    this.showNewReceiptPanel = false;
    this.newReceipt = emptyNewReceiptForm();
  }

  submitNewReceipt(): void {
    if (this.creating) return;
    const validationError = this.validateNewReceipt();
    if (validationError) {
      this.notify.error(validationError);
      return;
    }

    this.creating = true;
    const body: OpenReceiptRequest = {
      sourceType: this.newReceipt.sourceType as ReceiptSourceType,
      sourceRef: this.newReceipt.sourceRef.trim() || null,
      legalEntityId: this.newReceipt.legalEntityId.trim(),
      siteId: this.newReceipt.siteId.trim(),
      supplierRef: this.newReceipt.supplierRef.trim() || null,
      blindReason: this.isBlind ? this.newReceipt.blindReason.trim() : null,
      blindApprover: this.isBlind ? this.newReceipt.blindApprover.trim() : null,
    };

    this.api.post<ReceiptDocument>('/v1/receipts', body).subscribe({
      next: (created) => {
        this.creating = false;
        this.sessionReceipts = [created, ...this.sessionReceipts];
        this.showNewReceiptPanel = false;
        this.newReceipt = emptyNewReceiptForm();
        this.notify.success(`Receipt ${created.reference} opened`);
        this.cdr.detectChanges();
        this.router.navigate([created.id], { relativeTo: this.route });
      },
      error: (err) => {
        this.creating = false;
        this.notify.error(this.getErrorMessage(err, 'Failed to open receipt'));
        this.cdr.detectChanges();
      },
    });
  }

  openReceiptById(): void {
    const id = this.openByIdValue.trim();
    if (!id) {
      this.notify.error('Enter a receipt id');
      return;
    }
    this.openingById = true;
    this.api.get<ReceiptDocument>(`/v1/receipts/${id}`).subscribe({
      next: (receipt) => {
        this.openingById = false;
        this.sessionReceipts = [receipt, ...this.sessionReceipts.filter((r) => r.id !== receipt.id)];
        this.openByIdValue = '';
        this.cdr.detectChanges();
        this.router.navigate([receipt.id], { relativeTo: this.route });
      },
      error: (err) => {
        this.openingById = false;
        this.notify.error(this.getErrorMessage(err, `Receipt ${id} was not found`));
        this.cdr.detectChanges();
      },
    });
  }

  getStatePillClass(state: ReceiptState): string {
    const map: Record<ReceiptState, string> = {
      ARRIVED: 'status-pill status-pending',
      IN_PROGRESS: 'status-pill status-pending',
      PENDING_QA: 'status-pill status-suspended',
      POSTED: 'status-pill status-active',
      PUTAWAY_PENDING: 'status-pill status-pending',
      CLOSED: 'status-pill status-archived',
      REVERSED: 'status-pill status-blocked',
      CANCELLED: 'status-pill status-blocked',
      REFUSED: 'status-pill status-blocked',
      REJECTED: 'status-pill status-blocked',
    };
    return map[state] || 'status-pill status-unknown';
  }

  formatEnum(value: string | null | undefined): string {
    return value ? value.replace(/_/g, ' ') : '—';
  }

  shortId(id: string | null | undefined): string {
    return id ? id.split('-')[0] : '—';
  }

  private validateNewReceipt(): string | null {
    const f = this.newReceipt;
    if (!f.sourceType) return 'Source type is required';
    if (!f.legalEntityId.trim()) return 'Legal entity id is required';
    if (!f.siteId.trim()) return 'Site id is required';
    if (f.sourceType === 'BLIND') {
      if (!f.blindReason.trim()) return 'Blind reason is required for a BLIND receipt';
      if (!f.blindApprover.trim()) return 'Blind approver is required for a BLIND receipt';
    }
    return null;
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
