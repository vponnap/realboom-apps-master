import { Component, ElementRef, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, RouStatCardItem } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { debounceTime, takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { KeyValueItem } from '../../shared/ui/ui.constants';
import { TRAIN_DEFAULT_PAGE_SIZE, TRAIN_PAGE_SIZE_OPTIONS } from '../train-admin.constants';
import {
  GENDER_FILTERS,
  GENDER_LABEL_KEYS,
  SEARCH_DEBOUNCE_MS,
  TRAVEL_USER_STAT_CARD,
  TRAVEL_USER_TABLE_COLUMNS,
} from './travel-users.constants';
import { TravelUserAdmin } from './travel-users.models';
import { TrainTravelUsersService } from './travel-users.service';

@Component({
  selector: 'app-train-admin-travel-users',
  standalone: false,
  templateUrl: './travel-users.html',
  styleUrl: './travel-users.scss',
})
export class TrainAdminTravelUsers implements OnInit, OnDestroy {
  private readonly service = inject(TrainTravelUsersService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly destroy$ = new Subject<void>();
  private readonly search$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly genders = GENDER_FILTERS;
  readonly pageSizeOptions: number[] = [...TRAIN_PAGE_SIZE_OPTIONS];
  readonly columns: RouCommonTableColumn<TravelUserAdmin>[] = this.buildColumns();

  rows: TravelUserAdmin[] = [];
  total = 0;
  page = 1;
  pageSize = TRAIN_DEFAULT_PAGE_SIZE;
  gender = '';
  query = '';
  loading = true;
  errorMessage = '';
  selected: TravelUserAdmin | null = null;
  details: KeyValueItem[] = [];
  private trigger: HTMLElement | null = null;

  @ViewChild('detailHeading') set detailHeading(el: ElementRef<HTMLElement> | undefined) {
    if (el) setTimeout(() => el.nativeElement.focus());
  }

  ngOnInit(): void {
    this.search$.pipe(debounceTime(SEARCH_DEBOUNCE_MS), takeUntil(this.destroy$)).subscribe(() => this.load(1));
    this.load(1);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  onQueryChange(): void {
    this.search$.next();
  }

  load(page: number = this.page): void {
    this.page = page;
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .list(page, this.pageSize, { gender: this.gender, query: this.query })
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (view) => {
          this.loading = false;
          this.rows = view.items;
          this.total = view.total;
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminTrainTravelUsers.loadError');
        },
      });
  }

  setPageSize(size: number): void {
    this.pageSize = size;
    this.load(1);
  }

  genderLabel(code: string | null): string {
    if (!code) return '';
    const key = GENDER_LABEL_KEYS[code];
    if (!key) return code;
    const text = this.translate.instant(key);
    return text === key ? code : text;
  }

  owner(row: TravelUserAdmin): string {
    return row.ownerName || row.ownerPhone || '';
  }

  open(row: TravelUserAdmin): void {
    this.trigger = document.activeElement as HTMLElement | null;
    this.selected = row;
    const yes = this.translate.instant('adminShared.fields.yes');
    const no = this.translate.instant('adminShared.fields.no');
    this.details = [
      { labelKey: 'adminTrainTravelUsers.cols.name', value: row.fullName },
      { labelKey: 'adminTrainTravelUsers.cols.age', value: row.age },
      { labelKey: 'adminTrainTravelUsers.cols.gender', value: this.genderLabel(row.gender) },
      { labelKey: 'adminTrainTravelUsers.detail.berth', value: row.berthPreference },
      { labelKey: 'adminTrainTravelUsers.detail.nationality', value: row.nationality },
      { labelKey: 'adminTrainTravelUsers.detail.food', value: row.passengerFoodChoice },
      { labelKey: 'adminTrainTravelUsers.detail.bedroll', value: row.passengerBedrollChoice ? yes : no },
      { labelKey: 'adminTrainTravelUsers.detail.childBerth', value: row.childBerthFlag ? yes : no },
      { labelKey: 'adminTrainTravelUsers.detail.ownerName', value: row.ownerName },
      { labelKey: 'adminTrainTravelUsers.detail.ownerPhone', value: row.ownerPhone },
      { labelKey: 'adminTrainTravelUsers.detail.ownerId', value: row.userId, mono: true, copyable: true },
      { labelKey: 'adminTrainTravelUsers.detail.created', value: row.createdAt },
      { labelKey: 'adminTrainTravelUsers.detail.updated', value: row.updatedAt },
    ];
  }

  close(): void {
    this.selected = null;
    const trigger = this.trigger;
    this.trigger = null;
    setTimeout(() => trigger?.focus());
  }

  clearFilters(): void {
    this.query = '';
    this.gender = '';
    this.load(1);
  }

  get hasFilters(): boolean {
    return !!this.query || !!this.gender;
  }

  /** Whether the server has more passengers beyond the current page. */
  get hasMore(): boolean {
    return this.page * this.pageSize < this.total;
  }

  /** Headline tile: total saved passengers matching the filters. */
  get statCards(): RouStatCardItem[] {
    return [
      {
        label: this.translate.instant(TRAVEL_USER_STAT_CARD.labelKey),
        value: this.total,
        icon: TRAVEL_USER_STAT_CARD.icon,
        tone: TRAVEL_USER_STAT_CARD.tone,
      },
    ];
  }

  private buildColumns(): RouCommonTableColumn<TravelUserAdmin>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renders: Readonly<Record<string, (row: TravelUserAdmin) => string>> = {
      fullName: (row) => row.fullName,
      age: (row) => (row.age === null ? none() : String(row.age)),
      gender: (row) => this.genderLabel(row.gender) || none(),
      berthPreference: (row) => row.berthPreference || none(),
      ownerName: (row) => this.owner(row) || none(),
    };
    return TRAVEL_USER_TABLE_COLUMNS.map((def) => ({ key: def.key, label: this.translate.instant(def.labelKey), render: renders[def.key] }));
  }
}
