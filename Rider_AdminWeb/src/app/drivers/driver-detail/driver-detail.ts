import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Observable, Subject, of } from 'rxjs';
import { catchError, finalize, map, switchMap, takeUntil, tap } from 'rxjs/operators';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { ApiService } from '../../shared/services/api-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { NotificationService } from '../../shared/services/notification-service';
import { OnboardingRuntimeService } from '../driver-onboarding/onboarding-runtime.service';
import { DriverFranchiseOption } from '../driver-onboarding/onboarding-schema.models';
import { DriverFranchiseLinkService } from '../driver-franchise-link.service';
import {
  DRIVER_DETAIL_ID_PARAM, DRIVER_DMS_CATEGORIES, DRIVER_FRANCHISE_LINK_PRIVILEGES, DRIVER_FRANCHISE_LINK_STATUS, DRIVER_NO_VALUE,
  DRIVER_SUSPEND_REASON,
} from '../drivers.constants';
import { DocumentInfo, Driver, DriverDetail, isKycPendingDriver } from '../drivers.models';
import { DriversViewService } from '../drivers-view.service';

/** What one load of the driver produced: the detail, or the reason it could not be read. */
type DriverLoad = { detail: DriverDetail } | { error: unknown };

/** One driver on their own page (a child route of the drivers screen): profile, documents and the KYC / status actions. */
@Component({
  selector: 'app-driver-detail',
  standalone: false,
  templateUrl: './driver-detail.html',
  styleUrl: './driver-detail.scss',
})
export class DriverDetailPage implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly errors = inject(ApiErrorService);
  private readonly notify = inject(NotificationService);
  private readonly dialog = inject(AppDialogService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly onboarding = inject(OnboardingRuntimeService);
  private readonly franchiseLink = inject(DriverFranchiseLinkService);
  private readonly destroy$ = new Subject<void>();
  private readonly reload$ = new Subject<string>();

  /** Status, name, vehicle and date formatting shared with the drivers list. */
  readonly view = inject(DriversViewService);
  readonly dmsCategories = DRIVER_DMS_CATEGORIES;

  driverId = '';
  detail: DriverDetail | null = null;
  loading = true;
  notFound = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  reviewNotes = '';
  acting = false;

  /** Franchise link: the organization's active ride franchises and the one chosen in the picker. */
  franchiseOptions: DriverFranchiseOption[] = [];
  franchisesLoading = false;
  franchisesFailed = false;
  selectedFranchiseId = '';

  /** Staff may link a driver when they can list the franchises and link (FRANCHISE_ADMIN_DRIVER_CREATE). */
  get canLinkFranchise(): boolean {
    return this.access.can(DRIVER_FRANCHISE_LINK_PRIVILEGES.options) && this.access.can(DRIVER_FRANCHISE_LINK_PRIVILEGES.link);
  }

  /** Staff may remove a driver from the franchise chosen in the picker (FRANCHISE_ADMIN_DRIVER_DELETE). */
  get canUnlinkFranchise(): boolean {
    return this.access.can(DRIVER_FRANCHISE_LINK_PRIVILEGES.options) && this.access.can(DRIVER_FRANCHISE_LINK_PRIVILEGES.unlink);
  }

  ngOnInit(): void {
    if (this.canLinkFranchise || this.canUnlinkFranchise) this.loadFranchiseOptions();

    // Every load replaces the one before it; a failed read becomes a value so Refresh keeps working.
    this.reload$
      .pipe(
        tap(() => { this.loading = true; this.errorMessage = ''; this.notFound = false; }),
        switchMap((id) => this.read(id)),
        takeUntil(this.destroy$),
      )
      .subscribe((result) => {
        this.loading = false;
        if ('detail' in result) {
          this.detail = result.detail;
          this.lastUpdated = new Date();
        } else {
          const status = this.errors.toError(result.error).status;
          this.notFound = status === 404;
          this.errorMessage = this.notFound ? '' : this.errors.messageFor(result.error, 'adminDrivers.toast.detailsLoadFailed');
        }
      });

    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      this.driverId = params.get(DRIVER_DETAIL_ID_PARAM) ?? '';
      this.detail = null;
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    if (this.driverId) this.reload$.next(this.driverId);
  }

  get driver(): Driver | undefined {
    return this.detail?.driver;
  }

  get kycPending(): boolean {
    return isKycPendingDriver(this.driver);
  }

  get documents(): [string, DocumentInfo][] {
    return Object.entries(this.detail?.documents ?? {});
  }

  documentLink(doc: DocumentInfo): string {
    return doc?.url || doc?.preview_url || doc?.storage_url || '';
  }

  approve(): void {
    if (!this.kycPending || this.acting) return;
    this.run(this.api.post<unknown>(`/admin/drivers/${this.driverId}/approve`), 'approved', 'approveFailed');
  }

  reject(): void {
    if (!this.kycPending || this.acting || !this.reviewNotes.trim()) return;
    this.run(this.api.post<unknown>(`/admin/drivers/${this.driverId}/reject`, { reason: this.reviewNotes }), 'rejected', 'rejectFailed');
  }

  suspend(): void {
    this.confirm('suspend', 'bi-pause-circle', 'warning', () =>
      this.api.post<unknown>(`/admin/drivers/${this.driverId}/suspend`, { reason: DRIVER_SUSPEND_REASON }), 'suspended', 'suspendFailed');
  }

  activate(): void {
    this.confirm('activate', 'bi-play-circle', undefined, () =>
      this.api.post<unknown>(`/admin/drivers/${this.driverId}/reactivate`), 'activated', 'activateFailed');
  }

  loadFranchiseOptions(): void {
    this.franchisesLoading = true;
    this.franchisesFailed = false;
    this.onboarding
      .getDriverFranchiseOptions()
      .pipe(finalize(() => (this.franchisesLoading = false)), takeUntil(this.destroy$))
      .subscribe({
        next: (options) => (this.franchiseOptions = options ?? []),
        error: () => {
          this.franchiseOptions = [];
          this.franchisesFailed = true;
        },
      });
  }

  /** A franchise in the picker: its city (when it has one) and its code. */
  franchiseLabel(option: DriverFranchiseOption): string {
    return option.cityName ? `${option.cityName} · ${option.name || option.code}` : option.name || option.code;
  }

  private get selectedFranchise(): DriverFranchiseOption | undefined {
    return this.franchiseOptions.find((o) => o.franchiseId === this.selectedFranchiseId);
  }

  /** Links this driver to the chosen franchise (drivers approved before franchises existed have none). */
  linkToFranchise(): void {
    const franchise = this.selectedFranchise;
    if (!franchise || this.acting || !this.canLinkFranchise) return;
    this.confirmFranchise('link', franchise, () => {
      const d = this.driver;
      const details = {
        name: this.known(this.view.name(d)),
        phone: this.known(this.view.phone(d)),
        email: d?.email || undefined,
      };
      this.acting = true;
      this.franchiseLink.link(franchise.franchiseId, this.driverId, details)
        .pipe(finalize(() => (this.acting = false)))
        .subscribe({
          next: (result) => this.notify.success(this.translate.instant(
            result?.created === false ? 'adminDrivers.franchiseLink.toast.alreadyLinked' : 'adminDrivers.franchiseLink.toast.linked',
            { franchise: this.franchiseLabel(franchise) })),
          error: (err: unknown) => this.notify.error(
            this.errors.toError(err).status === DRIVER_FRANCHISE_LINK_STATUS.otherFranchise
              ? this.translate.instant('adminDrivers.franchiseLink.toast.otherFranchise')
              : this.errors.messageFor(err, 'adminDrivers.franchiseLink.toast.linkFailed')),
        });
    });
  }

  /** Removes this driver from the chosen franchise, so they become company-run and can be linked to another one. */
  removeFromFranchise(): void {
    const franchise = this.selectedFranchise;
    if (!franchise || this.acting || !this.canUnlinkFranchise) return;
    this.confirmFranchise('unlink', franchise, () => {
      this.acting = true;
      this.franchiseLink.unlink(franchise.franchiseId, this.driverId)
        .pipe(finalize(() => (this.acting = false)))
        .subscribe({
          next: () => this.notify.success(this.translate.instant('adminDrivers.franchiseLink.toast.unlinked',
            { franchise: this.franchiseLabel(franchise) })),
          error: (err: unknown) => this.notify.error(
            this.errors.toError(err).status === DRIVER_FRANCHISE_LINK_STATUS.notInFranchise
              ? this.translate.instant('adminDrivers.franchiseLink.toast.notInFranchise', { franchise: this.franchiseLabel(franchise) })
              : this.errors.messageFor(err, 'adminDrivers.franchiseLink.toast.unlinkFailed')),
        });
    });
  }

  private confirmFranchise(action: 'link' | 'unlink', franchise: DriverFranchiseOption, onConfirm: () => void): void {
    const params = { name: this.view.name(this.driver), franchise: this.franchiseLabel(franchise) };
    this.dialog
      .confirm({
        title: this.translate.instant(`adminDrivers.franchiseLink.dialog.${action}.title`),
        message: this.translate.instant(`adminDrivers.franchiseLink.dialog.${action}.message`, params),
        icon: action === 'link' ? 'bi-diagram-3' : 'bi-box-arrow-right',
        variant: action === 'unlink' ? 'warning' : undefined,
        confirmText: this.translate.instant(`adminDrivers.franchiseLink.dialog.${action}.confirm`),
      })
      .subscribe((confirmed) => {
        if (confirmed) onConfirm();
      });
  }

  private known(value: string): string | undefined {
    return value && value !== DRIVER_NO_VALUE ? value : undefined;
  }

  private confirm(
    action: 'suspend' | 'activate',
    icon: string,
    variant: 'warning' | undefined,
    call: () => Observable<unknown>,
    successKey: string,
    failKey: string,
  ): void {
    if (this.acting) return;
    this.dialog
      .confirm({
        title: this.translate.instant(`adminDrivers.dialog.${action}.title`),
        message: this.translate.instant(`adminDrivers.dialog.${action}.message`, { name: this.view.name(this.driver) }),
        icon,
        variant,
        confirmText: this.translate.instant(`adminDrivers.dialog.${action}.confirm`),
      })
      .subscribe((confirmed) => {
        if (confirmed) this.run(call(), successKey, failKey);
      });
  }

  private run(call: Observable<unknown>, successKey: string, failKey: string): void {
    this.acting = true;
    call.pipe(finalize(() => (this.acting = false))).subscribe({
      next: () => {
        this.notify.success(this.translate.instant(`adminDrivers.toast.${successKey}`));
        this.reviewNotes = '';
        this.load();
      },
      error: (err: { error?: { detail?: string } }) =>
        this.notify.error(err?.error?.detail ?? this.translate.instant(`adminDrivers.toast.${failKey}`)),
    });
  }

  private read(id: string): Observable<DriverLoad> {
    return this.api.get<DriverDetail | Driver>(`/admin/drivers/${id}`).pipe(
      map((raw): DriverLoad => ({ detail: this.view.normalizeDriverDetail(raw) })),
      catchError((error: unknown) => of<DriverLoad>({ error })),
    );
  }
}
