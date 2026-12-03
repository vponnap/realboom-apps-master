import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { DespatchTransferRequest, ReceiveTransferRequest, TransferOrder } from '../../shared/models/models';
import { TRANSFER_PRICE_METHODS, TransferPriceMethod, TransferState } from '../../shared/models/enums';

interface DespatchForm {
  priceMethod: TransferPriceMethod;
  transferPrice: number | null;
  currency: string;
  fxRate: number | null;
}

function emptyDespatchForm(): DespatchForm {
  return { priceMethod: 'NOT_APPLICABLE', transferPrice: null, currency: '', fxRate: null };
}

// Terminal states -- no further workflow actions are offered once a transfer reaches one of
// these. RECALLED has no corresponding endpoint in Phase 1 (no UI action here produces it), but
// the backend can still hand back a transfer already in that state, so it is treated as a
// read-only terminal state too rather than crashing the detail page.
const TERMINAL_STATES: TransferState[] = ['CLOSED', 'CANCELLED', 'RECALLED'];

@Component({
  selector: 'app-transfer-detail',
  templateUrl: './transfer-detail.html',
  styleUrls: ['./transfer-detail.scss'],
  standalone: false,
})
export class TransferDetail implements OnInit {
  transferId = '';
  transfer: TransferOrder | null = null;
  loading = false;
  hasError = false;
  actionLoading = false;

  showDespatchPanel = false;
  despatching = false;
  despatchForm: DespatchForm = emptyDespatchForm();

  readonly priceMethods = TRANSFER_PRICE_METHODS;

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private router: Router,
    private route: ActivatedRoute,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.transferId = this.route.snapshot.paramMap.get('id') || '';
    if (!this.transferId) {
      this.hasError = true;
      return;
    }
    this.fetchTransfer();
  }

  fetchTransfer(showSkeleton = true): void {
    if (showSkeleton) this.loading = true;
    this.hasError = false;
    this.api.get<TransferOrder>(`/v1/transfers/${this.transferId}`)
      .pipe(finalize(() => {
        this.loading = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: (data) => {
          this.transfer = data;
        },
        error: (err) => {
          this.hasError = true;
          this.transfer = null;
          this.notify.error(this.getErrorMessage(err, 'Failed to load transfer'));
        },
      });
  }

  goBack(): void {
    this.router.navigate(['..'], { relativeTo: this.route });
  }

  // Approximation of the backend's isCrossEntity() check (destEntityId !== sourceEntityId) --
  // purely informational here, used to hint that a real price method is expected; the despatch
  // form still always offers the full price-method select regardless of this flag.
  get isCrossEntity(): boolean {
    if (!this.transfer) return false;
    return !!this.transfer.sourceEntityId && !!this.transfer.destEntityId
      && this.transfer.sourceEntityId !== this.transfer.destEntityId;
  }

  isDraft(): boolean {
    return this.transfer?.state === 'DRAFT';
  }

  isReleased(): boolean {
    return this.transfer?.state === 'RELEASED';
  }

  isInTransit(): boolean {
    return this.transfer?.state === 'IN_TRANSIT';
  }

  isReceived(): boolean {
    return this.transfer?.state === 'RECEIVED';
  }

  isTerminal(): boolean {
    return !!this.transfer && TERMINAL_STATES.includes(this.transfer.state);
  }

  canCancel(): boolean {
    return !!this.transfer && !this.isTerminal();
  }

  releaseTransfer(): void {
    if (!this.transfer) return;
    this.appDialog.confirm({
      title: 'Release Transfer',
      message: `Release transfer ${this.shortId(this.transfer.id)}? It moves from DRAFT to RELEASED and becomes eligible for despatch.`,
      icon: 'bi-send-check',
      confirmText: 'Release',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/transfers/${this.transfer!.id}/release`), 'Transfer released', 'Failed to release transfer');
    });
  }

  toggleDespatchPanel(): void {
    this.showDespatchPanel = !this.showDespatchPanel;
    if (this.showDespatchPanel) this.despatchForm = emptyDespatchForm();
  }

  cancelDespatchPanel(): void {
    this.showDespatchPanel = false;
    this.despatchForm = emptyDespatchForm();
  }

  submitDespatch(): void {
    if (!this.transfer || this.despatching) return;
    const validationError = this.validateDespatchForm();
    if (validationError) {
      this.notify.error(validationError);
      return;
    }

    const needsPricing = this.despatchForm.priceMethod !== 'NOT_APPLICABLE';
    const body: DespatchTransferRequest = {
      priceMethod: this.despatchForm.priceMethod,
      transferPrice: needsPricing ? Number(this.despatchForm.transferPrice) : null,
      currency: needsPricing ? this.despatchForm.currency.trim() : null,
      fxRate: needsPricing && this.despatchForm.fxRate !== null && String(this.despatchForm.fxRate) !== ''
        ? Number(this.despatchForm.fxRate) : null,
    };

    this.despatching = true;
    this.api.post<TransferOrder>(`/v1/transfers/${this.transfer.id}/despatch`, body)
      .pipe(finalize(() => {
        this.despatching = false;
        this.cdr.detectChanges();
      }))
      .subscribe({
        next: () => {
          this.notify.success('Transfer despatched');
          this.showDespatchPanel = false;
          this.despatchForm = emptyDespatchForm();
          this.fetchTransfer(false);
        },
        error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to despatch transfer')),
      });
  }

  receiveTransfer(): void {
    if (!this.transfer) return;
    this.appDialog.form({
      title: 'Receive Transfer',
      message: 'Confirm the destination location and the quantity actually received.',
      icon: 'bi-box-arrow-in-down',
      confirmText: 'Receive',
      fields: [
        {
          key: 'destLocationId', label: 'Destination Location Id', type: 'text', required: true,
          placeholder: 'Location UUID', helperText: 'Location UUID at the destination site',
        },
        { key: 'actualReceivedQuantity', label: 'Actual Received Quantity', type: 'number', required: true, min: 0 },
      ],
    }).subscribe((result) => {
      if (!result) return;
      const body: ReceiveTransferRequest = {
        destLocationId: result['destLocationId'],
        actualReceivedQuantity: Number(result['actualReceivedQuantity']),
      };
      this.runAction(this.api.post<any>(`/v1/transfers/${this.transfer!.id}/receive`, body), 'Transfer received', 'Failed to receive transfer');
    });
  }

  closeTransfer(): void {
    if (!this.transfer) return;
    this.appDialog.confirm({
      title: 'Close Transfer',
      message: `Close transfer ${this.shortId(this.transfer.id)}? This finalizes the transfer.`,
      icon: 'bi-check2-circle',
      confirmText: 'Close',
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.runAction(this.api.post<any>(`/v1/transfers/${this.transfer!.id}/close`), 'Transfer closed', 'Failed to close transfer');
    });
  }

  cancelTransfer(): void {
    if (!this.transfer) return;
    this.appDialog.form({
      title: 'Cancel Transfer',
      message: `Cancel transfer ${this.shortId(this.transfer.id)}. Please provide a reason.`,
      icon: 'bi-x-octagon',
      variant: 'danger',
      confirmText: 'Cancel Transfer',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this transfer being cancelled?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.runAction(
        this.api.post<any>(`/v1/transfers/${this.transfer!.id}/cancel`, { reason: result['reason'] }),
        'Transfer cancelled',
        'Failed to cancel transfer',
      );
    });
  }

  private runAction(request: any, successMessage: string, failureMessage: string): void {
    this.actionLoading = true;
    request.subscribe({
      next: () => {
        this.notify.success(successMessage);
        this.actionLoading = false;
        this.cdr.detectChanges();
        this.fetchTransfer(false);
      },
      error: (err: any) => {
        this.notify.error(this.getErrorMessage(err, failureMessage));
        this.actionLoading = false;
        this.cdr.detectChanges();
      },
    });
  }

  private validateDespatchForm(): string | null {
    if (this.despatchForm.priceMethod !== 'NOT_APPLICABLE') {
      if (!(this.despatchForm.transferPrice !== null && Number(this.despatchForm.transferPrice) > 0)) {
        return 'Transfer price must be greater than 0 for this price method';
      }
      if (!this.despatchForm.currency.trim()) {
        return 'Currency is required for this price method';
      }
    }
    return null;
  }

  getStatePillClass(state: TransferState): string {
    const map: Record<TransferState, string> = {
      DRAFT: 'status-pill status-unknown',
      RELEASED: 'status-pill status-pending',
      IN_TRANSIT: 'status-pill status-suspended',
      RECEIVED: 'status-pill status-active',
      CLOSED: 'status-pill status-archived',
      CANCELLED: 'status-pill status-blocked',
      RECALLED: 'status-pill status-blocked',
    };
    return map[state] || 'status-pill status-unknown';
  }

  formatEnum(value: string | null | undefined): string {
    return value ? value.replace(/_/g, ' ') : '—';
  }

  shortId(id: string | null | undefined): string {
    return id ? id.split('-')[0] : '—';
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
