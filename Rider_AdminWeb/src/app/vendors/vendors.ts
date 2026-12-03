import { ChangeDetectorRef, Component, HostListener, Inject, LOCALE_ID, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { RouAmount, RouCommonTableColumn, RouMoneyPipe, RouStatCardItem, rouAmountValue } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { VendorDetailDialog } from './vendor-detail-dialog/vendor-detail-dialog';
import { TranslateService } from '@ngx-translate/core';
import {
  STATUS_BADGE,
  VENDOR_PAGE_SIZE_OPTIONS,
  VENDOR_SORT_OPTIONS,
  VENDOR_STAT_TILES,
  VENDOR_STATUS_LABEL_KEYS,
  VENDOR_TABLE_COLUMNS,
  VendorSortColumn,
} from './vendors.constants';

export interface VendorRecord {
  id?: string;
  vendor_id: string;
  businessName?: string;
  business_name: string;
  phoneNumber?: string;
  owner_name: string;
  phone: string;
  email: string;
  city: string;
  gst_number?: string;
  pan_number?: string;
  status: string;
  total_vehicles?: number;
  driver_count?: number;
  /** { code, value } (money stage 3); a legacy bare number is still read. */
  total_earnings?: RouAmount | null;
  total_rides?: number;
  application_number?: string;
  documents?: Record<string, { filename?: string; url?: string }>;
  bank_details?: {
    account_name: string;
    account_number: string;
    ifsc: string;
  };
}

interface VendorsResponse {
  content: VendorRecord[];
  totalElements: number;
}

@Component({
  selector: 'app-vendors',
  templateUrl: './vendors.html',
  styleUrl: './vendors.scss',
  standalone: false,
})
export class Vendors implements OnInit {
  private readonly money = new RouMoneyPipe();
  activeTab: 'pending' | 'all' = 'all';
  search = '';
  loading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  actionVendorId: string | null = null;

  sortColumn: VendorSortColumn | '' = '';
  sortDirection: 'asc' | 'desc' = 'asc';
  openMenuId: string | null = null;

  pendingVendors: VendorRecord[] = [];
  allVendors: VendorRecord[] = [];
  pendingTotal = 0;
  page = 1;
  limit = 20;
  total = 0;
  readonly pageSizeOptions: number[] = [...VENDOR_PAGE_SIZE_OPTIONS];
  readonly sortOptions = VENDOR_SORT_OPTIONS;
  columns: RouCommonTableColumn<VendorRecord>[] = [];

  get totalVehiclesOnPage(): number {
    return this.allVendors.reduce((s, v) => s + (v.total_vehicles || 0), 0);
  }
  get totalDriversOnPage(): number {
    return this.allVendors.reduce((s, v) => s + (v.driver_count || 0), 0);
  }

  get statCards(): RouStatCardItem[] {
    const values = [this.total, this.pendingTotal, this.totalVehiclesOnPage, this.totalDriversOnPage];
    return VENDOR_STAT_TILES.map((tile, i) => ({
      label: this.translate.instant(tile.labelKey),
      value: values[i],
      icon: tile.icon,
      tone: tile.tone,
    }));
  }

  get totalPages(): number { return Math.max(1, Math.ceil(this.total / this.limit)); }

  /** Footer page change; `page` is 0-indexed, the screen keeps a 1-based `page`. */
  onPage(page: number): void {
    const next = page + 1;
    if (next !== this.page) {
      this.page = next;
      this.reload();
    }
  }

  onPageSize(size: number): void {
    this.limit = size;
    this.page = 1;
    this.reload();
  }

  constructor(
    private api: ApiService,
    private appDialog: AppDialogService,
    private notify: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
    private translate: TranslateService,
    @Inject(LOCALE_ID) private locale: string,
  ) {}

  ngOnInit(): void {
    this.buildColumns();
    this.loadAll();
  }

  private reload(): void {
    if (this.activeTab === 'pending') {
      this.loadPending();
    } else {
      this.loadAll();
    }
  }

  private buildColumns(): void {
    const renders: Record<string, (v: VendorRecord) => string> = {
      phone: (v) => [v.phone, v.email].filter(Boolean).join(' · '),
      total_vehicles: (v) => String(v.total_vehicles || 0),
      driver_count: (v) => String(v.driver_count ?? 0),
      total_earnings: (v) => this.money.transform(rouAmountValue(v.total_earnings) ?? 0, v.total_earnings?.code),
      status: (v) => {
        const key = this.statusKey(v.status);
        return key ? this.translate.instant(key) : this.formatStatus(v.status);
      },
    };
    this.columns = VENDOR_TABLE_COLUMNS.map((def) => ({
      key: def.key,
      label: this.translate.instant(def.labelKey),
      render: renders[def.key],
    }));
  }

  setTab(tab: 'pending' | 'all'): void {
    this.activeTab = tab;
    this.page = 1;
    this.reload();
  }

  loadPending(): void {
    this.loading = true;
    this.hasError = false;
    this.api.get<VendorsResponse>('/admin/vendors/pending-approval', { page: this.page - 1, size: this.limit })
      .pipe(finalize(() => this.finishLoading()))
      .subscribe({
      next: (res) => {
        this.pendingVendors = (res.content || []).map(v => this.normalizeVendor(v));
        this.pendingTotal = res.totalElements ?? this.pendingVendors.length;
        this.total = this.pendingTotal;
        this.lastUpdated = new Date();
      },
      error: (err) => {
        this.hasError = true;
        this.notify.error(err.error?.detail || this.translate.instant('adminVendors.toast.pendingLoadFailed'));
      },
    });
  }

  loadAll(): void {
    this.loading = true;
    this.hasError = false;
    this.api.get<VendorsResponse>('/admin/vendors', { status: 'APPROVED', page: this.page - 1, size: this.limit })
      .pipe(finalize(() => this.finishLoading()))
      .subscribe({
      next: (res) => {
        this.allVendors = (res.content || []).map(v => this.normalizeVendor(v));
        this.total = res.totalElements ?? this.allVendors.length;
        this.lastUpdated = new Date();
      },
      error: (err) => {
        this.hasError = true;
        this.notify.error(err.error?.detail || this.translate.instant('adminVendors.toast.loadFailed'));
      },
    });
  }

  get displayedVendors(): VendorRecord[] {
    const source = this.activeTab === 'pending' ? this.pendingVendors : this.allVendors;
    const needle = this.search.trim().toLowerCase();
    return needle
      ? source.filter(v =>
          [v.business_name, v.businessName, v.owner_name, v.phone, v.phoneNumber, v.email, v.city]
            .some(val => String(val || '').toLowerCase().includes(needle))
        )
      : source;
  }

  get sortedVendors(): VendorRecord[] {
    const rows = [...this.displayedVendors];
    if (!this.sortColumn) return rows;
    const dir = this.sortDirection === 'asc' ? 1 : -1;
    const column = this.sortColumn;
    const sortValue = (v: VendorRecord): string | number => {
      switch (column) {
        case 'business': return v.business_name || '';
        case 'city':     return v.city || '';
        case 'vehicles': return v.total_vehicles || 0;
        case 'drivers':  return v.driver_count ?? 0;
        case 'earnings': return rouAmountValue(v.total_earnings) ?? 0;
      }
    };
    return rows.sort((a, b) => {
      const aVal = sortValue(a), bVal = sortValue(b);
      if (typeof aVal === 'string' && typeof bVal === 'string') return aVal.localeCompare(bVal) * dir;
      return (Number(aVal) - Number(bVal)) * dir;
    });
  }

  /** Sort-by selector above the table; an empty value restores the API order. */
  setSort(col: string): void {
    this.sortColumn = col as VendorSortColumn | '';
    this.sortDirection = 'asc';
  }

  toggleSortDirection(): void {
    this.sortDirection = this.sortDirection === 'asc' ? 'desc' : 'asc';
  }

  toggleMenu(vendorId: string, event: Event): void {
    event.stopPropagation();
    this.openMenuId = this.openMenuId === vendorId ? null : vendorId;
  }

  @HostListener('document:click')
  closeMenu(): void {
    this.openMenuId = null;
  }

  getStatusBadge(status: string): string {
    return STATUS_BADGE[this.normalizeStatus(status)] || 'badge-secondary';
  }

  formatStatus(status: string): string {
    return this.normalizeStatus(status).replace(/_/g, ' ');
  }

  /** Translation key for a vendor status code, or null when the code has no display key. */
  statusKey(status: string): string | null {
    return VENDOR_STATUS_LABEL_KEYS[this.normalizeStatus(status)] ?? null;
  }

  openDetail(vendor: VendorRecord): void {
    const ref = this.dialog.open(VendorDetailDialog, {
      width: '480px',
      maxWidth: '100vw',
      position: { right: '0', top: '0' },
      height: '100vh',
      panelClass: 'vendor-detail-panel',
      data: { vendor },
    });

    ref.afterClosed().subscribe((result) => {
      if (result === 'refresh') {
        this.pendingVendors = [];
        this.allVendors = [];
        this.reload();
      }
    });
  }

  suspendVendor(vendor: VendorRecord, event: Event): void {
    event.stopPropagation();
    const vendorId = vendor.vendor_id || vendor.id;
    if (!vendorId) return;
    this.appDialog.confirm({
      title: this.translate.instant('adminVendors.dialog.suspend.title'),
      message: this.translate.instant('adminVendors.dialog.suspend.message', { name: vendor.business_name || vendor.businessName }),
      icon: 'bi-building-x',
      variant: 'warning',
      confirmText: this.translate.instant('adminVendors.dialog.suspend.confirm'),
    }).subscribe((confirmed) => {
      if (!confirmed) return;
      this.actionVendorId = vendorId;
      this.api.post(`/admin/vendors/${vendorId}/suspend`).pipe(finalize(() => this.finishVendorAction())).subscribe({
        next: () => {
          this.notify.success(this.translate.instant('adminVendors.toast.suspended'));
          this.pendingVendors = [];
          this.allVendors = [];
          this.reload();
        },
        error: (err) => this.notify.error(err?.error?.detail || this.translate.instant('adminVendors.toast.suspendFailed')),
      });
    });
  }

  private finishLoading(): void {
    this.loading = false;
    this.cdr.detectChanges();
  }

  private finishVendorAction(): void {
    this.actionVendorId = null;
    this.cdr.detectChanges();
  }

  private normalizeVendor(vendor: VendorRecord): VendorRecord {
    return {
      ...vendor,
      business_name: vendor.business_name || vendor.businessName || '',
      owner_name: vendor.owner_name || '',
      phone: vendor.phone || vendor.phoneNumber || '',
      vendor_id: vendor.vendor_id || vendor.id || '',
      status: this.normalizeStatus(vendor.status),
    };
  }

  private normalizeStatus(status: string): string {
    return (status || '').toLowerCase();
  }
}
