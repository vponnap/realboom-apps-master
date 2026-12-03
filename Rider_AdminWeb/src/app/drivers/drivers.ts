import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { finalize, takeUntil } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouPrivilegeAccessService, RouStatCardItem } from 'rou-shared-lib';
import { ApiService } from '../shared/services/api-service';
import { AppDialogService } from '../shared/services/app-dialog-service';
import { NotificationService } from '../shared/services/notification-service';
import { DEFAULT_PAGE_SIZE_OPTIONS } from '../shared/ui/ui.constants';
import {
  DRIVER_DEFAULT_PAGE_SIZE,
  DRIVER_NO_VALUE,
  DRIVER_REVIEWS_PRIVILEGE,
  DRIVER_REVIEW_DIALOG_WIDTH,
  DRIVER_REVIEW_TASKS_URL,
  DRIVER_REVIEW_COLUMN,
  DRIVER_STAT_CARDS,
  DRIVER_SUSPEND_REASON,
  DRIVER_TABLE_COLUMNS,
  DriverStatId,
} from './drivers.constants';
import { Driver, DriverReviewDialogResult, DriversResponse, OpenReviewItem, isKycPendingDriver } from './drivers.models';
import { DriverReviewDialog, DriverReviewDialogData } from './driver-review-dialog/driver-review-dialog';
import { DriverReviewsService, reviewOf, reviewToDriver } from './driver-reviews.service';
import { DriversViewService } from './drivers-view.service';

export type { Driver, DriverDetail, DocumentInfo, AiCheckResult, DriversResponse } from './drivers.models';
export { isKycPendingDriver } from './drivers.models';

type DriversTab = 'pending' | 'all';

/** The drivers list: KYC-pending queue (each reviewed in a dialog) and every driver (each on its own page), with quick actions. */
@Component({
  selector: 'app-drivers',
  templateUrl: './drivers.html',
  styleUrl: './drivers.scss',
  standalone: false,
})
export class Drivers implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly appDialog = inject(AppDialogService);
  private readonly notify = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly translate = inject(TranslateService);
  private readonly reviewsApi = inject(DriverReviewsService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly dialog = inject(MatDialog);
  private readonly destroy$ = new Subject<void>();

  /** Status, name, vehicle and date formatting shared with the driver page. */
  readonly view = inject(DriversViewService);
  readonly pageSizeOptions: number[] = [...DEFAULT_PAGE_SIZE_OPTIONS];
  columns: RouCommonTableColumn<Driver>[] = this.buildColumns();

  activeTab: DriversTab = 'pending';
  drivers: Driver[] = [];
  loading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  searchTerm = '';
  vendorId: string | null = null;
  totalPending = 0;
  page = 1;
  pageSize = DRIVER_DEFAULT_PAGE_SIZE;
  total = 0;
  actionDriverId: string | null = null;

  ngOnInit(): void {
    // The first columns were built before the tab and privileges were known.
    this.columns = this.buildColumns();
    this.route.queryParamMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.vendorId = params.get('vendor_id');
      this.loadDrivers();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get activeCount(): number {
    return this.drivers.filter((d) => d.status === 'ACTIVE').length;
  }

  get suspendedCount(): number {
    return this.drivers.filter((d) => d.status === 'SUSPENDED').length;
  }

  /** Headline tiles: the grand total (all-drivers tab) or the pending queue size, plus counts over the loaded page. */
  get statCards(): RouStatCardItem[] {
    const values: Record<DriverStatId, number> = {
      total: this.activeTab === 'all' ? this.total : this.drivers.length,
      kycPending: this.totalPending,
      active: this.activeCount,
      suspended: this.suspendedCount,
    };
    return DRIVER_STAT_CARDS.map((card) => ({
      label: this.translate.instant(card.labelKey),
      value: values[card.id],
      icon: card.icon,
      tone: card.tone,
    }));
  }

  /** Column headings and cell text; names, phones, vehicles and vendors are API data and shown as received. */
  private buildColumns(): RouCommonTableColumn<Driver>[] {
    const renderers: Record<string, (d: Driver) => string> = {
      nameAndPhone: (d) =>
        [d.fullName || d.name || this.translate.instant('adminDrivers.noNameOnRecord'), this.view.phone(d), d.email]
          .filter(Boolean)
          .join(' · '),
      vehicle: (d) => `${this.view.vehicleType(d)} · ${this.view.vehicleNumber(d)}`,
      vendor: (d) => this.view.vendor(d),
      bgv: (d) => {
        const key = this.view.bgvKey(d.bgv_status);
        return key ? this.translate.instant(key) : d.bgv_status || '';
      },
      reviewStep: (d) => {
        const review = d.review;
        if (!review?.stepName) return DRIVER_NO_VALUE;
        return review.reference ? `${review.stepName} · ${review.reference}` : review.stepName;
      },
      status: (d) => {
        const key = this.view.statusKey(d.status);
        return key ? this.translate.instant(key) : this.view.formatStatus(d.status);
      },
    };
    const defs = this.showsReviewColumn ? [...DRIVER_TABLE_COLUMNS, DRIVER_REVIEW_COLUMN] : DRIVER_TABLE_COLUMNS;
    return defs.map((col) => ({ key: col.key, label: this.translate.instant(col.labelKey), render: renderers[col.key] }));
  }

  /** The rows on screen: the loaded page narrowed by the search box. */
  get rows(): Driver[] {
    const needle = this.searchTerm.trim().toLowerCase();
    if (!needle) return this.drivers;
    return this.drivers.filter(
      (d) =>
        this.view.name(d).toLowerCase().includes(needle) ||
        this.view.phone(d).includes(needle) ||
        this.view.vehicleNumber(d).toLowerCase().includes(needle),
    );
  }

  /** The review step is a KYC Pending column, for admins who may read open reviews. */
  private get showsReviewColumn(): boolean {
    return this.activeTab === 'pending' && this.access.can(DRIVER_REVIEWS_PRIVILEGE);
  }

  setTab(tab: DriversTab): void {
    this.activeTab = tab;
    this.columns = this.buildColumns();
    this.searchTerm = '';
    this.page = 1;
    this.loadDrivers();
  }

  loadDrivers(): void {
    this.loading = true;
    this.hasError = false;
    const params: Record<string, string | number> = { page: this.page - 1, size: this.pageSize };
    if (this.vendorId) params['vendorId'] = this.vendorId;
    const path = this.activeTab === 'pending' ? '/admin/drivers/pending' : '/admin/drivers';

    this.api
      .get<DriversResponse>(path, params)
      .pipe(finalize(() => { this.loading = false; this.cdr.detectChanges(); }))
      .subscribe({
        next: (res) => {
          this.drivers = (res.content ?? []).map((d) => this.view.normalizeDriver(d));
          this.total = res.totalElements ?? this.drivers.length;
          if (this.activeTab === 'pending') this.totalPending = this.total;
          this.lastUpdated = new Date();
          this.loadReviews();
        },
        error: (err: { error?: { detail?: string }; message?: string }) => {
          this.drivers = [];
          this.hasError = true;
          this.notify.error(err?.error?.detail ?? err?.message ?? this.translate.instant('adminDrivers.toast.loadFailed'));
        },
      });
  }

  /**
   * Fetches the open driver reviews. Each loaded driver gets its review step; an applicant whose review is open but
   * who has no driver account yet (it is created on approval) is added as a row of their own, on the first page.
   * The list shows without any of this until it arrives.
   */
  private loadReviews(): void {
    if (!this.showsReviewColumn) return;
    const tab = this.activeTab;
    this.reviewsApi
      .openDriverReviews()
      .pipe(takeUntil(this.destroy$))
      .subscribe((items) => {
        if (this.activeTab !== tab) return;
        this.applyReviews(items);
        this.cdr.detectChanges();
      });
  }

  private applyReviews(items: OpenReviewItem[]): void {
    const byDriverId = new Map(items.filter((item) => item.subjectId).map((item) => [item.subjectId as string, item]));
    this.drivers.forEach((driver) => {
      const item = byDriverId.get(this.idOf(driver));
      if (item) driver.review = reviewOf(item);
    });
    if (this.page !== 1) return;
    const known = new Set(this.drivers.map((driver) => this.idOf(driver)).filter(Boolean));
    const applicants = items.filter((item) => !item.subjectId || !known.has(item.subjectId)).map(reviewToDriver);
    this.drivers = [...this.drivers, ...applicants];
    this.total += applicants.length;
    this.totalPending = this.total;
  }

  onPage(page: number): void {
    if (page === this.page) return;
    this.page = page;
    this.loadDrivers();
  }

  onPageSize(size: number): void {
    this.pageSize = size;
    this.page = 1;
    this.loadDrivers();
  }

  idOf(driver: Driver): string {
    return driver.id ?? driver.driver_id ?? '';
  }

  /**
   * On the KYC Pending tab a driver opens in the review dialog (details, documents and the decision, like a workflow task);
   * elsewhere it opens on its own page (a child route of this screen).
   */
  openDriver(driver: Driver): void {
    if (this.activeTab === 'pending') {
      this.openReview(driver);
      return;
    }
    this.openDriverPage(driver);
  }

  /** The review dialog; the list is read again once a decision was saved, and the driver page opens when asked for. */
  openReview(driver: Driver): void {
    this.dialog
      .open<DriverReviewDialog, DriverReviewDialogData, DriverReviewDialogResult>(DriverReviewDialog, {
        data: { driver },
        width: DRIVER_REVIEW_DIALOG_WIDTH,
        maxWidth: '96vw',
        ariaLabelledBy: 'driver-review-title',
        autoFocus: false,
        restoreFocus: true,
      })
      .afterClosed()
      .pipe(takeUntil(this.destroy$))
      .subscribe((result) => {
        if (result === 'decided') this.loadDrivers();
        if (result === 'openPage') this.openDriverPage(driver);
      });
  }

  /** The driver's own page; an applicant with no account yet is worked on the Workflow screen instead. */
  private openDriverPage(driver: Driver): void {
    if (driver.reviewOnly) {
      // No driver account yet: the review itself is the thing to open (a task on the Workflow screen).
      void this.router.navigateByUrl(DRIVER_REVIEW_TASKS_URL);
      return;
    }
    const id = this.idOf(driver);
    if (id) void this.router.navigate([id], { relativeTo: this.route });
  }

  navigateToOnboard(): void {
    void this.router.navigate(['onboard'], { relativeTo: this.route });
  }

  isKycPending(driver: Driver): boolean {
    return isKycPendingDriver(driver);
  }

  suspendDriver(driver: Driver, event: Event): void {
    event.stopPropagation();
    this.confirmAction(driver, 'suspend', 'bi-pause-circle', 'warning', (id) =>
      this.api.post<unknown>(`/admin/drivers/${id}/suspend`, { reason: DRIVER_SUSPEND_REASON }), 'suspended', 'suspendFailed');
  }

  activateDriver(driver: Driver, event: Event): void {
    event.stopPropagation();
    this.confirmAction(driver, 'activate', 'bi-play-circle', undefined, (id) =>
      this.api.post<unknown>(`/admin/drivers/${id}/reactivate`), 'activated', 'activateFailed');
  }

  /** Confirms with the admin, runs the call, then reloads the list. Texts come from `adminDrivers.dialog.<action>`. */
  private confirmAction(
    driver: Driver,
    action: 'suspend' | 'activate',
    icon: string,
    variant: 'warning' | undefined,
    call: (id: string) => ReturnType<ApiService['post']>,
    successKey: string,
    failKey: string,
  ): void {
    const id = this.idOf(driver);
    if (!id) return;
    this.appDialog
      .confirm({
        title: this.translate.instant(`adminDrivers.dialog.${action}.title`),
        message: this.translate.instant(`adminDrivers.dialog.${action}.message`, { name: this.view.name(driver) }),
        icon,
        variant,
        confirmText: this.translate.instant(`adminDrivers.dialog.${action}.confirm`),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.actionDriverId = id;
        call(id)
          .pipe(finalize(() => { this.actionDriverId = null; this.cdr.detectChanges(); }))
          .subscribe({
            next: () => {
              this.notify.success(this.translate.instant(`adminDrivers.toast.${successKey}`));
              this.loadDrivers();
            },
            error: (err: { error?: { detail?: string } }) =>
              this.notify.error(err?.error?.detail ?? this.translate.instant(`adminDrivers.toast.${failKey}`)),
          });
      });
  }
}
