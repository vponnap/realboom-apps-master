import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem, RouTimezoneService } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, distinctUntilChanged, takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../shared/services/api-error.service';
import { NotificationService } from '../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS, KeyValueItem, StatusTone, statusTone } from '../shared/ui/ui.constants';
import {
  CUSTOMER_BLOCK_FROM,
  CUSTOMER_BLOCK_UNTIL_TIME,
  CUSTOMER_REASON_MAX,
  CUSTOMER_SEARCH_DEBOUNCE_MS,
  CUSTOMER_SEARCH_MAX,
  CUSTOMER_STATS_PRIVILEGE,
  CUSTOMER_STAT_CARDS,
  CUSTOMER_STATUSES,
  CUSTOMER_STATUS_LABEL_KEYS,
  CUSTOMER_STATUS_TONES,
  CUSTOMER_TABLE_COLUMNS,
  CUSTOMER_UNBLOCK_FROM,
  CustomerAction,
} from './customers.constants';
import { AdminCustomer, AdminCustomerStats, BlockCustomerBody } from './customers.models';
import { CustomersService } from './customers.service';
import { formatAdminDateTime } from '../shared/utils/admin-date.helpers';

@Component({
  selector: 'app-customers',
  standalone: false,
  templateUrl: './customers.html',
  styleUrl: './customers.scss',
})
export class Customers implements OnInit, OnDestroy {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly service = inject(CustomersService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly privileges = inject(RouPrivilegeAccessService);
  private readonly locale = inject(LOCALE_ID);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();
  private readonly search$ = new Subject<string>();

  readonly statuses = CUSTOMER_STATUSES;
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  readonly reasonMax = CUSTOMER_REASON_MAX;
  readonly searchMax = CUSTOMER_SEARCH_MAX;
  readonly columns: RouCommonTableColumn<AdminCustomer>[] = this.buildColumns();

  rows: AdminCustomer[] = [];
  total = 0;
  page = 1;
  pageSize = DEFAULT_PAGE_SIZE;
  search = '';
  status = '';
  loading = true;
  errorMessage = '';
  lastUpdated: Date | null = null;
  /** Counts by status; stays null when the user may not see them or the call failed (the list still works). */
  stats: AdminCustomerStats | null = null;
  /** The counts as headline tiles; empty while `stats` is null. */
  statCards: RouStatCardItem[] = [];
  /** Optional end day (yyyy-MM-dd) of a temporary block. */
  until = '';
  /** Earliest day a temporary block may end: today. */
  readonly minUntil = new Date().toISOString().slice(0, 10);

  /** Customer shown in the detail drawer. */
  selected: AdminCustomer | null = null;
  /** Block/unblock awaiting the inline confirmation (with its mandatory reason). */
  pending: CustomerAction | null = null;
  saving = false;

  ngOnInit(): void {
    this.search$
      .pipe(debounceTime(CUSTOMER_SEARCH_DEBOUNCE_MS), distinctUntilChanged(), takeUntil(this.destroy$))
      .subscribe(() => this.onFilter());
    this.load();
    this.loadStats();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
    this.search$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list(this.page, this.pageSize, this.search, this.status)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminCustomers.loadError');
        },
      });
  }

  private loadStats(): void {
    if (!this.privileges.can(CUSTOMER_STATS_PRIVILEGE)) return;
    this.service
      .stats()
      .pipe(takeUntil(this.destroy$))
      .subscribe({ next: (s) => this.setStats(s), error: () => this.setStats(null) });
  }

  private setStats(stats: AdminCustomerStats | null): void {
    this.stats = stats;
    this.statCards = stats
      ? CUSTOMER_STAT_CARDS.map((card) => ({
          label: this.translate.instant(card.labelKey),
          value: stats[card.field],
          icon: card.icon,
          tone: card.tone,
        }))
      : [];
  }

  /** Column headings and cell text of the list; API data is shown as received, only statuses and dates are formatted. */
  private buildColumns(): RouCommonTableColumn<AdminCustomer>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renderers: Partial<Record<keyof AdminCustomer, (c: AdminCustomer) => string>> = {
      name: (c) => `${c.name || none()} · ${c.id}`,
      phoneNumber: (c) => `${c.phoneNumber || none()} · ${c.email || none()}`,
      city: (c) => c.city || none(),
      status: (c) => this.statusLabel(c.status),
      createdAt: (c) => (c.createdAt ? this.rouTimezone.formatDateTime(c.createdAt, 'mediumDate', this.locale) : none()),
    };
    return CUSTOMER_TABLE_COLUMNS.map((col) => ({
      key: col.key,
      label: this.translate.instant(col.labelKey),
      render: renderers[col.key],
    }));
  }

  onSearchInput(value: string): void {
    this.search$.next(value.trim());
  }

  onFilter(): void {
    this.page = 1;
    this.load();
  }

  onPage(page: number): void {
    this.page = page;
    this.load();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.load();
  }

  open(customer: AdminCustomer): void {
    this.selected = customer;
    this.pending = null;
    this.until = '';
  }

  close(): void {
    if (this.saving) return;
    this.selected = null;
    this.pending = null;
  }

  canBlock(c: AdminCustomer): boolean {
    return CUSTOMER_BLOCK_FROM.includes(c.status);
  }

  canUnblock(c: AdminCustomer): boolean {
    return CUSTOMER_UNBLOCK_FROM.includes(c.status);
  }

  ask(action: CustomerAction): void {
    this.pending = action;
    this.until = '';
  }

  cancelAsk(): void {
    this.pending = null;
  }

  confirm(reason: string): void {
    const customer = this.selected;
    const action = this.pending;
    if (!customer || !action || !reason) return;
    this.saving = true;
    const call = action === 'block' ? this.service.block(customer.id, this.blockBody(reason)) : this.service.unblock(customer.id, { reason });
    call.pipe(takeUntil(this.destroy$)).subscribe({
      next: (updated) => {
        this.saving = false;
        this.pending = null;
        this.selected = updated;
        this.rows = this.rows.map((r) => (r.id === updated.id ? updated : r));
        this.loadStats();
        this.notifier.success(this.translate.instant(action === 'block' ? 'adminCustomers.toast.blocked' : 'adminCustomers.toast.unblocked'));
      },
      error: (e: unknown) => {
        this.saving = false;
        this.errors.notify(e, action === 'block' ? 'adminCustomers.errors.block' : 'adminCustomers.errors.unblock');
      },
    });
  }

  private blockBody(reason: string): BlockCustomerBody {
    return this.until ? { reason, until: `${this.until}${CUSTOMER_BLOCK_UNTIL_TIME}` } : { reason };
  }

  /** Rows of the detail drawer; API data (name, phone, ids) is shown as received, never translated. */
  detailItems(c: AdminCustomer): KeyValueItem[] {
    const items: KeyValueItem[] = [
      { labelKey: 'adminCustomers.detail.id', value: c.id, mono: true, copyable: true },
      { labelKey: 'adminCustomers.detail.name', value: c.name },
      { labelKey: 'adminCustomers.detail.phone', value: c.phoneNumber, mono: true },
      { labelKey: 'adminCustomers.detail.email', value: c.email },
      { labelKey: 'adminCustomers.detail.city', value: c.city },
      { labelKey: 'adminCustomers.detail.status', value: this.statusLabel(c.status), tone: this.tone(c.status) },
    ];
    if (c.status !== 'ACTIVE') {
      items.push(
        { labelKey: 'adminCustomers.detail.blockReason', value: c.suspensionReason },
        { labelKey: 'adminCustomers.detail.blockedUntil', value: c.suspendedUntil ? this.dateText(c.suspendedUntil) : this.translate.instant('adminCustomers.detail.untilFurtherNotice') },
        { labelKey: 'adminCustomers.detail.blockedBy', value: c.suspendedBy, mono: true },
      );
    }
    items.push(
      { labelKey: 'adminCustomers.detail.createdAt', value: this.dateText(c.createdAt) },
      { labelKey: 'adminCustomers.detail.updatedAt', value: this.dateText(c.updatedAt) },
    );
    return items;
  }

  private dateText(iso: string | null): string {
    if (!iso) return '';
    return formatAdminDateTime(this.rouTimezone, iso) || iso;
  }

  statusLabel(code: string): string {
    const key = CUSTOMER_STATUS_LABEL_KEYS[code];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  tone(code: string): StatusTone {
    return statusTone(CUSTOMER_STATUS_TONES, code);
  }
}
