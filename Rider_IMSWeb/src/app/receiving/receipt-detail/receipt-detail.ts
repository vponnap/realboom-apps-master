import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { ReceiptState } from '../../shared/models/enums';
import {
  AddReceiptLineRequest, CloseReceiptOutput, PostReceiptRequest, ReceiptDocument, ReceiptLine,
} from '../../shared/models/models';

// States in which the receipt is still being assembled (lines can still be added / posted). Once
// a receipt reaches POSTED it moves into ledger/reconciliation territory; the exact set of legal
// transitions beyond the happy path is not documented, so this only gates the UI's affordances --
// the backend remains the source of truth and rejects anything attempted out of turn.
const PRE_POST_STATES: ReceiptState[] = ['ARRIVED', 'IN_PROGRESS', 'PENDING_QA'];

type WorkingAction = 'post' | 'close' | 'reverse' | null;

interface AddLineForm {
  itemId: string;
  expectedQuantity: number | null;
  receivedQuantity: number | null;
  lot: string;
  serial: string;
  expiryDate: string;
  unitCost: number | null;
  requiresInspection: boolean;
  damaged: boolean;
  notes: string;
  overToleranceApproved: boolean;
  overToleranceApprover: string;
  shelfLifeOverride: boolean;
}

function emptyAddLineForm(): AddLineForm {
  return {
    itemId: '',
    expectedQuantity: null,
    receivedQuantity: null,
    lot: '',
    serial: '',
    expiryDate: '',
    unitCost: null,
    requiresInspection: false,
    damaged: false,
    notes: '',
    overToleranceApproved: false,
    overToleranceApprover: '',
    shelfLifeOverride: false,
  };
}

@Component({
  selector: 'app-receipt-detail',
  templateUrl: './receipt-detail.html',
  styleUrls: ['./receipt-detail.scss'],
  standalone: false,
})
export class ReceiptDetail implements OnInit {
  receiptId = '';
  receipt: ReceiptDocument | null = null;
  loading = false;
  hasError = false;

  showAddLinePanel = false;
  addingLine = false;
  newLine: AddLineForm = emptyAddLineForm();

  workingAction: WorkingAction = null;
  releasingLineIndex: number | null = null;

  closeResult: CloseReceiptOutput | null = null;

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private router: Router,
    private route: ActivatedRoute,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.receiptId = this.route.snapshot.paramMap.get('id') || '';
    if (!this.receiptId) {
      this.hasError = true;
      return;
    }
    this.fetchReceipt();
  }

  fetchReceipt(showSkeleton = true): void {
    if (showSkeleton) this.loading = true;
    this.hasError = false;
    this.api.get<ReceiptDocument>(`/v1/receipts/${this.receiptId}`)
      .pipe(finalize(() => {
        this.loading = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (data) => {
          this.receipt = data;
        },
        error: (err) => {
          this.hasError = true;
          this.receipt = null;
          this.notify.error(this.getErrorMessage(err, 'Failed to load receipt'));
        },
      });
  }

  goBack(): void {
    this.router.navigate(['..'], { relativeTo: this.route });
  }

  get canAddLine(): boolean {
    return !!this.receipt && PRE_POST_STATES.includes(this.receipt.state);
  }

  get canPostReceipt(): boolean {
    return !!this.receipt && this.receipt.lines.length > 0 && PRE_POST_STATES.includes(this.receipt.state);
  }

  get canCloseReceipt(): boolean {
    return !!this.receipt && (this.receipt.state === 'POSTED' || this.receipt.state === 'PUTAWAY_PENDING');
  }

  get canReverseReceipt(): boolean {
    return !!this.receipt && this.receipt.state !== 'REVERSED' && this.receipt.state !== 'CANCELLED';
  }

  canReleaseQuarantine(line: ReceiptLine): boolean {
    return !!line.requiresInspection;
  }

  toggleAddLinePanel(): void {
    this.showAddLinePanel = !this.showAddLinePanel;
    if (!this.showAddLinePanel) this.newLine = emptyAddLineForm();
  }

  cancelAddLine(): void {
    this.showAddLinePanel = false;
    this.newLine = emptyAddLineForm();
  }

  submitAddLine(): void {
    if (this.addingLine || !this.receipt) return;
    const validationError = this.validateAddLine();
    if (validationError) {
      this.notify.error(validationError);
      return;
    }

    this.addingLine = true;
    const body: AddReceiptLineRequest = {
      itemId: this.newLine.itemId.trim(),
      expectedQuantity: Number(this.newLine.expectedQuantity),
      receivedQuantity: Number(this.newLine.receivedQuantity),
      lot: this.newLine.lot.trim() || null,
      serial: this.newLine.serial.trim() || null,
      expiryDate: this.newLine.expiryDate || null,
      unitCost: this.newLine.unitCost !== null && this.newLine.unitCost !== undefined && String(this.newLine.unitCost) !== ''
        ? Number(this.newLine.unitCost) : null,
      requiresInspection: this.newLine.requiresInspection,
      damaged: this.newLine.damaged,
      notes: this.newLine.notes.trim() || null,
      overToleranceApproved: this.newLine.overToleranceApproved,
      overToleranceApprover: this.newLine.overToleranceApproved ? (this.newLine.overToleranceApprover.trim() || null) : null,
      shelfLifeOverride: this.newLine.shelfLifeOverride,
    };

    this.api.post<ReceiptDocument>(`/v1/receipts/${this.receiptId}/lines`, body)
      .pipe(finalize(() => {
        this.addingLine = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: () => {
          this.notify.success('Line added');
          this.showAddLinePanel = false;
          this.newLine = emptyAddLineForm();
          this.fetchReceipt(false);
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to add line')),
      });
  }

  promptPostReceipt(): void {
    if (!this.receipt) return;
    this.appDialog.form({
      title: 'Post Receipt',
      message: 'Post all lines on this receipt into the stock ledger.',
      icon: 'bi-journal-check',
      confirmText: 'Post',
      fields: [
        {
          key: 'effectiveDate', label: 'Effective Date', type: 'text', required: true,
          value: this.today(), placeholder: 'YYYY-MM-DD', helperText: 'Date the movements are effective in the ledger.',
        },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.postReceipt(result['effectiveDate']);
    });
  }

  private postReceipt(effectiveDate: string): void {
    this.workingAction = 'post';
    const body: PostReceiptRequest = { effectiveDate };
    this.api.post<ReceiptDocument>(`/v1/receipts/${this.receiptId}/post`, body)
      .pipe(finalize(() => {
        this.workingAction = null;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: () => {
          this.notify.success('Receipt posted');
          this.fetchReceipt(false);
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to post receipt')),
      });
  }

  promptCloseReceipt(): void {
    if (!this.receipt) return;
    this.appDialog.confirm({
      title: 'Close & Reconcile',
      message: 'Close this receipt and reconcile expected vs. received quantities? Any variances will be listed once closed.',
      icon: 'bi-clipboard-check',
      confirmText: 'Close & Reconcile',
    }).subscribe((ok) => {
      if (!ok) return;
      this.closeReceipt();
    });
  }

  private closeReceipt(): void {
    this.workingAction = 'close';
    this.api.post<CloseReceiptOutput>(`/v1/receipts/${this.receiptId}/close`, {})
      .pipe(finalize(() => {
        this.workingAction = null;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (output) => {
          this.closeResult = output;
          const varianceCount = output.variances?.length || 0;
          varianceCount === 0
            ? this.notify.success('Receipt closed -- all quantities reconciled')
            : this.notify.warning(`Receipt closed with ${varianceCount} variance(s)`);
          this.fetchReceipt(false);
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to close receipt')),
      });
  }

  promptReverse(): void {
    if (!this.receipt) return;
    this.appDialog.form({
      title: 'Reverse Receipt',
      message: 'Reverse this receipt? Compensating ledger entries will be posted; the original movements are never altered.',
      icon: 'bi-arrow-counterclockwise',
      variant: 'warning',
      confirmText: 'Reverse',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this receipt being reversed?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.reverseReceipt(result['reason']);
    });
  }

  private reverseReceipt(reason: string): void {
    this.workingAction = 'reverse';
    this.api.post<ReceiptDocument>(`/v1/receipts/${this.receiptId}/reverse`, { reason })
      .pipe(finalize(() => {
        this.workingAction = null;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: () => {
          this.notify.success('Receipt reversed');
          this.fetchReceipt(false);
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to reverse receipt')),
      });
  }

  releaseQuarantine(line: ReceiptLine, index: number): void {
    this.appDialog.confirm({
      title: 'Release Quarantine',
      message: `Release line ${index + 1} (item ${this.shortId(line.itemId)}) from QA quarantine?`,
      icon: 'bi-unlock',
      confirmText: 'Release',
    }).subscribe((ok) => {
      if (!ok) return;
      this.releasingLineIndex = index;
      this.api.post<ReceiptDocument>(`/v1/receipts/${this.receiptId}/lines/${index}/release-quarantine`, {})
        .pipe(finalize(() => {
          this.releasingLineIndex = null;
          this.cdr.detectChanges();
        }))
        .subscribe({
          next: () => {
            this.notify.success(`Line ${index + 1} released from quarantine`);
            this.fetchReceipt(false);
          },
          error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to release quarantine')),
        });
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

  private validateAddLine(): string | null {
    const f = this.newLine;
    if (!f.itemId.trim()) return 'Item id is required';
    if (f.expectedQuantity === null || f.expectedQuantity === undefined || Number(f.expectedQuantity) < 0) {
      return 'Expected quantity must be 0 or greater';
    }
    if (f.receivedQuantity === null || f.receivedQuantity === undefined || Number(f.receivedQuantity) < 0) {
      return 'Received quantity must be 0 or greater';
    }
    if (f.overToleranceApproved && !f.overToleranceApprover.trim()) {
      return 'Over-tolerance approver is required when over-tolerance is approved';
    }
    return null;
  }

  private today(): string {
    return new Date().toISOString().slice(0, 10);
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
