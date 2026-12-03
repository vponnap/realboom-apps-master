import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { CreateTransferRequest, Location, TransferOrder } from '../shared/models/models';
import { TransferState } from '../shared/models/enums';

interface NewTransferForm {
  sourceSiteId: string;
  sourceLocationId: string;
  destSiteId: string;
  itemId: string;
  quantity: number | null;
  lot: string;
  serial: string;
}

function emptyNewTransferForm(): NewTransferForm {
  return { sourceSiteId: '', sourceLocationId: '', destSiteId: '', itemId: '', quantity: null, lot: '', serial: '' };
}

@Component({
  selector: 'app-transfers',
  templateUrl: './transfers.html',
  styleUrls: ['./transfers.scss'],
  standalone: false,
})
export class Transfers implements OnInit {
  // TransferController has no list/search endpoint (only POST /v1/transfers and
  // GET /v1/transfers/{id}) -- so, exactly like the Ledger and Receiving modules, this page keeps
  // a session-only, in-memory log of transfers created or opened in this browser session. It is
  // not a persisted history view and resets on page reload.
  sessionActivity: TransferOrder[] = [];
  lastUpdated: Date | null = null;

  // Populated from GET /v1/sites (a cheap, already-existing, read-only endpoint) purely to offer a
  // friendlier <select> for the two site fields on the create form. Location/item ids stay as
  // plain text inputs since there is no equivalent lightweight lookup for those in this phase.
  sites: Location[] = [];
  sitesLoading = false;

  showNewTransferPanel = false;
  creating = false;
  newTransfer: NewTransferForm = emptyNewTransferForm();

  openByIdValue = '';
  openingById = false;

  constructor(
    private api: ApiService,
    private notify: NotificationService,
    private router: Router,
    private route: ActivatedRoute,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.fetchSites();
  }

  fetchSites(): void {
    this.sitesLoading = true;
    this.api.get<Location[]>('/v1/sites').subscribe({
      next: (data) => {
        this.sites = data || [];
        this.sitesLoading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.sites = [];
        this.sitesLoading = false;
        this.cdr.detectChanges();
      },
    });
  }

  toggleNewTransferPanel(): void {
    this.showNewTransferPanel = !this.showNewTransferPanel;
    if (!this.showNewTransferPanel) {
      this.newTransfer = emptyNewTransferForm();
    }
  }

  cancelNewTransfer(): void {
    this.showNewTransferPanel = false;
    this.newTransfer = emptyNewTransferForm();
  }

  submitNewTransfer(): void {
    if (this.creating) return;
    const validationError = this.validateNewTransfer();
    if (validationError) {
      this.notify.error(validationError);
      return;
    }

    this.creating = true;
    const body: CreateTransferRequest = {
      sourceSiteId: this.newTransfer.sourceSiteId.trim(),
      sourceLocationId: this.newTransfer.sourceLocationId.trim(),
      destSiteId: this.newTransfer.destSiteId.trim(),
      itemId: this.newTransfer.itemId.trim(),
      quantity: Number(this.newTransfer.quantity),
      lot: this.newTransfer.lot.trim() || null,
      serial: this.newTransfer.serial.trim() || null,
    };

    this.api.post<TransferOrder>('/v1/transfers', body).subscribe({
      next: (created) => {
        this.creating = false;
        this.sessionActivity = [created, ...this.sessionActivity];
        this.showNewTransferPanel = false;
        this.newTransfer = emptyNewTransferForm();
        this.lastUpdated = new Date();
        this.notify.success(`Transfer ${this.shortId(created.id)} created`);
        this.cdr.detectChanges();
        this.router.navigate([created.id], { relativeTo: this.route });
      },
      error: (err) => {
        this.creating = false;
        this.notify.error(this.getErrorMessage(err, 'Failed to create transfer'));
        this.cdr.detectChanges();
      },
    });
  }

  openTransferById(): void {
    const id = this.openByIdValue.trim();
    if (!id) {
      this.notify.error('Enter a transfer id');
      return;
    }
    this.openingById = true;
    this.api.get<TransferOrder>(`/v1/transfers/${id}`).subscribe({
      next: (transfer) => {
        this.openingById = false;
        this.sessionActivity = [transfer, ...this.sessionActivity.filter((t) => t.id !== transfer.id)];
        this.openByIdValue = '';
        this.lastUpdated = new Date();
        this.cdr.detectChanges();
        this.router.navigate([transfer.id], { relativeTo: this.route });
      },
      error: (err) => {
        this.openingById = false;
        this.notify.error(this.getErrorMessage(err, `Transfer ${id} was not found`));
        this.cdr.detectChanges();
      },
    });
  }

  getSiteLabel(siteId: string | null | undefined): string {
    if (!siteId) return '—';
    const site = this.sites.find((s) => s.id === siteId);
    return site ? site.code : this.shortId(siteId);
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

  private validateNewTransfer(): string | null {
    const f = this.newTransfer;
    if (!f.sourceSiteId.trim()) return 'Source site is required';
    if (!f.sourceLocationId.trim()) return 'Source location id is required';
    if (!f.destSiteId.trim()) return 'Destination site is required';
    if (!f.itemId.trim()) return 'Item id is required';
    if (f.quantity === null || f.quantity === undefined || Number(f.quantity) <= 0) {
      return 'Quantity must be greater than 0';
    }
    return null;
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.message || err?.message || fallback;
  }
}
