import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { BucketStatus, OwnershipType } from '../shared/models/enums';
import { MovementEndpoint, PageResult, PostMovementsOutput, StockBucketBalance } from '../shared/models/models';
import { PostMovementDialog } from './post-movement-dialog/post-movement-dialog';

interface StockFilters {
  legalEntityId: string;
  siteId: string;
  locationId: string;
  itemId: string;
  lot: string;
  serial: string;
}

function emptyFilters(): StockFilters {
  return { legalEntityId: '', siteId: '', locationId: '', itemId: '', lot: '', serial: '' };
}

@Component({
  selector: 'app-ledger',
  templateUrl: './ledger.html',
  styleUrls: ['./ledger.scss'],
  standalone: false,
})
export class Ledger implements OnInit {
  balances: StockBucketBalance[] = [];
  total = 0;
  loading = false;
  hasError = false;
  lastUpdated: Date | null = null;

  filters: StockFilters = emptyFilters();

  page = 1;
  limit = 20;
  readonly pageSizeOptions = [10, 20, 50, 100];

  // No endpoint exists to list/browse historical movements or movement sets (LedgerController
  // only exposes post/reverse/query-balances) -- so this is a session-only, in-memory log of
  // PostMovementsOutput results from movements posted/reversed during this browser session. It
  // is intentionally not a persisted history view and resets on page reload.
  sessionActivity: PostMovementsOutput[] = [];
  reversedSetIds = new Set<string>();
  reversingSetId: string | null = null;

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.total / this.limit));
  }

  get startItem(): number {
    return this.total === 0 ? 0 : (this.page - 1) * this.limit + 1;
  }

  get endItem(): number {
    return Math.min(this.page * this.limit, this.total);
  }

  get pageNumbers(): number[] {
    const range = 2;
    const start = Math.max(1, this.page - range);
    const end = Math.min(this.totalPages, this.page + range);
    return Array.from({ length: end - start + 1 }, (_, i) => start + i);
  }

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.fetchBalances();
  }

  fetchBalances(showSnackbar = false): void {
    this.loading = true;
    const params: Record<string, any> = {
      page: this.page - 1,
      size: this.limit,
    };
    if (this.filters.legalEntityId) params['legalEntityId'] = this.filters.legalEntityId;
    if (this.filters.siteId) params['siteId'] = this.filters.siteId;
    if (this.filters.locationId) params['locationId'] = this.filters.locationId;
    if (this.filters.itemId) params['itemId'] = this.filters.itemId;
    if (this.filters.lot) params['lot'] = this.filters.lot;
    if (this.filters.serial) params['serial'] = this.filters.serial;

    this.api.get<PageResult<StockBucketBalance>>('/v1/stock', params)
      .pipe(finalize(() => this.finishLoading()))
      .subscribe({
        next: (data) => {
          this.hasError = false;
          this.balances = data.content || [];
          this.total = data.totalElements || 0;
          this.lastUpdated = new Date();
          if (showSnackbar) {
            this.balances.length === 0
              ? this.notify.info('No stock buckets match those filters')
              : this.notify.success(`Loaded ${this.balances.length} stock bucket(s)`);
          }
        },
        error: () => {
          this.hasError = true;
          this.notify.error('Failed to load stock balances');
          this.balances = [];
        },
      });
  }

  applyFilters(): void {
    this.page = 1;
    this.fetchBalances(true);
  }

  clearFilters(): void {
    this.filters = emptyFilters();
    this.page = 1;
    this.fetchBalances(true);
  }

  prevPage(): void {
    if (this.page > 1) {
      this.page--;
      this.fetchBalances();
    }
  }

  nextPage(): void {
    if (this.page < this.totalPages) {
      this.page++;
      this.fetchBalances();
    }
  }

  goToPage(p: number): void {
    if (p !== this.page) {
      this.page = p;
      this.fetchBalances();
    }
  }

  onPageSizeChange(): void {
    this.page = 1;
    this.fetchBalances();
  }

  openPostMovementDialog(): void {
    const dialogRef = this.dialog.open(PostMovementDialog, {
      width: '860px',
      maxWidth: '96vw',
      autoFocus: false,
    });

    dialogRef.afterClosed().subscribe((result: PostMovementsOutput | null | undefined) => {
      if (result) {
        this.sessionActivity = [result, ...this.sessionActivity];
        this.notify.success(`Posted ${result.movements.length} movement line(s)`);
        this.fetchBalances();
        this.cdr.detectChanges();
      }
    });
  }

  canReverse(entry: PostMovementsOutput): boolean {
    return entry.movementSet.reversalOfSetId == null && !this.reversedSetIds.has(entry.movementSet.id);
  }

  reverseMovementSet(entry: PostMovementsOutput): void {
    this.appDialog.form({
      title: 'Reverse movement set',
      message: `Reverse set ${this.shortId(entry.movementSet.id)}? Compensating entries will be posted; the original movements are never altered.`,
      icon: 'bi-arrow-counterclockwise',
      variant: 'warning',
      confirmText: 'Reverse',
      fields: [
        { key: 'reason', label: 'Reason', type: 'textarea', required: true, placeholder: 'Why is this movement set being reversed?' },
      ],
    }).subscribe((result) => {
      if (!result) return;
      this.reversingSetId = entry.movementSet.id;
      this.cdr.detectChanges();
      this.api.post<PostMovementsOutput>(`/v1/movements/sets/${entry.movementSet.id}/reverse`, { reason: result['reason'] })
        .pipe(finalize(() => {
          this.reversingSetId = null;
          this.cdr.detectChanges();
        }))
        .subscribe({
          next: (reversal) => {
            this.reversedSetIds.add(entry.movementSet.id);
            this.sessionActivity = [reversal, ...this.sessionActivity];
            this.notify.success('Movement set reversed');
            this.fetchBalances();
          },
          error: (err) => this.notify.error(this.getErrorMessage(err, 'Failed to reverse movement set')),
        });
    });
  }

  describeEndpoint(e: MovementEndpoint): string {
    if (e.systemBucket) {
      return `System · ${e.systemBucket}`;
    }
    const parts: string[] = [];
    if (e.itemId) parts.push(`Item ${this.shortId(e.itemId)}`);
    if (e.locationId) parts.push(`Loc ${this.shortId(e.locationId)}`);
    else if (e.siteId) parts.push(`Site ${this.shortId(e.siteId)}`);
    else if (e.legalEntityId) parts.push(`Entity ${this.shortId(e.legalEntityId)}`);
    if (e.lot) parts.push(`Lot ${e.lot}`);
    if (e.serial) parts.push(`Serial ${e.serial}`);
    return parts.length ? parts.join(' · ') : '—';
  }

  getStatusPillClass(status: BucketStatus): string {
    const map: Record<BucketStatus, string> = {
      UNRESTRICTED: 'status-pill status-active',
      QUARANTINE: 'status-pill status-pending',
      QA_HOLD: 'status-pill status-pending',
      ALLOCATED: 'status-pill status-pending',
      IN_TRANSIT: 'status-pill status-pending',
      CONSIGNED_IN: 'status-pill status-unknown',
      DAMAGED: 'status-pill status-blocked',
      SCRAPPED: 'status-pill status-blocked',
      EXPIRED: 'status-pill status-expired',
    };
    return map[status] || 'status-pill status-unknown';
  }

  getOwnershipBadgeClass(ownership: OwnershipType): string {
    const map: Record<OwnershipType, string> = {
      OWNED: 'badge-status badge-owned',
      CONSIGNED_IN: 'badge-status badge-consigned-in',
      CONSIGNED_OUT: 'badge-status badge-consigned-out',
      CUSTOMER: 'badge-status badge-customer',
    };
    return map[ownership] || 'badge-status badge-owned';
  }

  formatStatus(status: string): string {
    return status?.replace(/_/g, ' ').toUpperCase() || '';
  }

  shortId(id: string | null | undefined): string {
    return id ? id.split('-')[0] : '—';
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }

  private finishLoading(): void {
    this.loading = false;
    this.cdr.detectChanges();
  }
}
