import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { Item, Location, PageResult, StockBucketBalance } from '../shared/models/models';

@Component({
  selector: 'app-dashboard',
  templateUrl: './dashboard.html',
  styleUrls: ['./dashboard.scss'],
  standalone: false,
})
export class Dashboard implements OnInit {
  lastUpdated: Date | null = null;

  itemsTotal = 0;
  recentItems: Item[] = [];
  itemsLoading = false;
  itemsError = false;

  sitesTotal = 0;
  sitesLoading = false;
  sitesError = false;

  stockTotal = 0;
  stockSnapshot: StockBucketBalance[] = [];
  stockLoading = false;
  stockError = false;

  get loading(): boolean {
    return this.itemsLoading || this.sitesLoading || this.stockLoading;
  }

  constructor(
    private api: ApiService,
    private notify: NotificationService,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.fetchItems();
    this.fetchSites();
    this.fetchStock();
  }

  fetchItems(): void {
    this.itemsLoading = true;
    this.itemsError = false;
    this.api.get<PageResult<Item>>('/v1/items', { page: 0, size: 5 }).subscribe({
      next: (data) => {
        this.itemsTotal = data.totalElements || 0;
        this.recentItems = data.content || [];
        this.itemsLoading = false;
        this.lastUpdated = new Date();
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.itemsLoading = false;
        this.itemsError = true;
        this.notify.error(this.getErrorMessage(err, 'Failed to load items'));
        this.cdr.detectChanges();
      },
    });
  }

  fetchSites(): void {
    this.sitesLoading = true;
    this.sitesError = false;
    this.api.get<Location[]>('/v1/sites').subscribe({
      next: (data) => {
        this.sitesTotal = (data || []).length;
        this.sitesLoading = false;
        this.lastUpdated = new Date();
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.sitesLoading = false;
        this.sitesError = true;
        this.notify.error(this.getErrorMessage(err, 'Failed to load sites'));
        this.cdr.detectChanges();
      },
    });
  }

  fetchStock(): void {
    this.stockLoading = true;
    this.stockError = false;
    this.api.get<PageResult<StockBucketBalance>>('/v1/stock', { page: 0, size: 5 }).subscribe({
      next: (data) => {
        this.stockTotal = data.totalElements || 0;
        this.stockSnapshot = data.content || [];
        this.stockLoading = false;
        this.lastUpdated = new Date();
        this.cdr.detectChanges();
      },
      error: (err) => {
        this.stockLoading = false;
        this.stockError = true;
        this.notify.error(this.getErrorMessage(err, 'Failed to load stock buckets'));
        this.cdr.detectChanges();
      },
    });
  }

  retryAll(): void {
    this.fetchItems();
    this.fetchSites();
    this.fetchStock();
  }

  getItemStatusClass(status: string): string {
    const map: Record<string, string> = {
      ACTIVE: 'status-pill status-active',
      PENDING_APPROVAL: 'status-pill status-pending',
      DRAFT: 'status-pill status-pending',
      RESTRICTED: 'status-pill status-suspended',
      DISCONTINUED: 'status-pill status-inactive',
      OBSOLETE: 'status-pill status-archived',
    };
    return map[status] || 'status-pill status-unknown';
  }

  getBucketStatusClass(status: string): string {
    const map: Record<string, string> = {
      UNRESTRICTED: 'status-pill status-active',
      QUARANTINE: 'status-pill status-pending',
      QA_HOLD: 'status-pill status-pending',
      ALLOCATED: 'status-pill status-active',
      IN_TRANSIT: 'status-pill status-pending',
      DAMAGED: 'status-pill status-blocked',
      EXPIRED: 'status-pill status-expired',
      CONSIGNED_IN: 'status-pill status-unknown',
      SCRAPPED: 'status-pill status-blocked',
    };
    return map[status] || 'status-pill status-unknown';
  }

  formatStatus(status: string): string {
    return status?.replace(/_/g, ' ') || '';
  }

  getIdShort(id: string | null | undefined): string {
    return id ? id.split('-')[0] : 'N/A';
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.message || fallback;
  }
}
