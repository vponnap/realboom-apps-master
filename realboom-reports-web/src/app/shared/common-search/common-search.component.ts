import { Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { searchObj } from '../model';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../service/post.service';
import { APIPath } from '../api-enum';
import { catchError, map, of, tap } from 'rxjs';
import { ToastService } from '../service/toast.service';
import { SEARCH_DELIVERY_CHANNELS, SEARCH_DELIVERY_STATUSES, SEARCH_FILE_STATUSES, SEARCH_REPORT_FORMATS } from './common-search.constants';
import { toIsoDate } from '../utils/iso-date.util';

/**
 * Inline filter bar of a list screen (same pattern as the Rider_Web lists). It edits a copy of the list's filters and
 * emits it on Filter (`applied`) or tells the list to reset on Clear (`cleared`); the list screen runs the search.
 */
@Component({
  selector: 'app-common-search',
  standalone: false,
  templateUrl: './common-search.component.html',
  styleUrl: './common-search.component.scss'
})
export class CommonSearchComponent implements OnInit {
  @Input() tableID!: string;
  /** Filters currently applied by the list; the bar edits a copy of them. */
  @Input() set appliedFilters(value: searchObj | null | undefined) {
    this.filters = value ? { ...value } : new searchObj();
  }
  @Output() applied = new EventEmitter<searchObj>();
  @Output() cleared = new EventEmitter<void>();
  filters = new searchObj();
  readonly reportFormats: readonly string[] = SEARCH_REPORT_FORMATS;
  readonly filestatus: readonly string[] = SEARCH_FILE_STATUSES;
  readonly deliveryStatus: readonly string[] = SEARCH_DELIVERY_STATUSES;
  readonly deliveryChannel: readonly string[] = SEARCH_DELIVERY_CHANNELS;
  /** Upper bound of the date filter (today, yyyy-MM-dd as the native date input expects). */
  todayIso = toIsoDate(new Date());
  isLoading = false;
  productNames: Array<{ productName: string }> = [];
  private readonly translate = inject(TranslateService);

  constructor(public postService: PostService, private toaster: ToastService) { }

  ngOnInit(): void {
    this.todayIso = toIsoDate(new Date());
    this.getProductNames();
  }

  /** Resets the bar and tells the list to drop its filters. */
  clearFilters(): void {
    this.filters = new searchObj();
    this.cleared.emit();
  }

  applyFilters(): void {
    if (!this.isAnyFilterSet()) return;
    this.applied.emit(this.filters);
  }

  isAnyFilterSet(): boolean {
    return Object.values(this.filters || {}).some(value =>
      value !== null &&
      value !== undefined &&
      value !== ''
      && (!Array.isArray(value) || value.length > 0)
    );
  }

  getProductNames(): void {
    this.isLoading = true;
    this.postService.getAllData(APIPath.SYSTEM_PRODUCTNAMES).pipe(
      tap((response: any) => {
        this.isLoading = false;
        if (!response.responseObject) {
          this.toaster.error(this.translate.instant('reports.common.toasts.apiFailed'), String(response.message));
        }
      }),
      map((response: any) => response.responseObject),
      catchError(err => {
        this.isLoading = false;
        this.toaster.error(this.translate.instant('reports.common.toasts.apiFailed'), String(err?.errorMessage));
        return of(null);
      })
    ).subscribe((productNames: Array<{ productName: string }> | null) => {
      this.productNames = productNames ?? [];
    });
  }
}
