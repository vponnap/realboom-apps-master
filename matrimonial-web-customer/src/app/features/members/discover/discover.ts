import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouNotificationService, RouReferenceBinder, RouReferenceList, RouReferenceOptionsService } from 'rou-shared-lib';
import { Observable } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { GEO_PARENT_FIELD, REFERENCE_CATEGORY_BY_FIELD } from '../../../core/constants/reference-lists.constants';
import { DIETS, FAMILY_TYPES, enumKey } from '../../profile/profile.constants';
import { AGE_RANGE, DISCOVER_TABS, DiscoverTab, EMPTY_FILTERS, SEARCH_PAGE_SIZE, TEXT_FILTERS } from '../members.constants';
import { ageOrderValidator, hasFilters, summaryOfMatch, summaryOfSearch } from '../members.helpers';
import { MemberSummary, SearchFilters } from '../members.models';
import { MembersService } from '../members.service';

/**
 * Finding someone: the profiles the platform suggests, and a search by name, age, place, community, education, work and
 * lifestyle. The server always searches the opposite gender, so there is no gender filter.
 */
@Component({
  selector: 'app-discover',
  templateUrl: './discover.html',
  styleUrl: './discover.scss',
  standalone: false,
})
export class Discover implements OnInit {
  private readonly service = inject(MembersService);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(RouNotificationService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  /** Which filter reads which reference list, and which waits for another (state for country, city for state). */
  private readonly references = new RouReferenceBinder(
    inject(RouReferenceOptionsService),
    REFERENCE_CATEGORY_BY_FIELD,
    GEO_PARENT_FIELD,
    (key) => this.form.get(key)?.value,
  );

  readonly tabs = DISCOVER_TABS;
  readonly textFilters = TEXT_FILTERS;
  readonly ageRange = AGE_RANGE;
  readonly diets = DIETS;
  readonly familyTypes = FAMILY_TYPES;
  readonly enumKey = enumKey;

  readonly form = this.fb.nonNullable.group({
    name: [''],
    minAge: this.fb.control<number | null>(null, [Validators.min(AGE_RANGE.min), Validators.max(AGE_RANGE.max)]),
    maxAge: this.fb.control<number | null>(null, [Validators.min(AGE_RANGE.min), Validators.max(AGE_RANGE.max)]),
    city: [''],
    state: [''],
    country: [''],
    community: [''],
    religion: [''],
    education: [''],
    profession: [''],
    diet: [''],
    familyType: [''],
  }, { validators: [ageOrderValidator] });

  tab: DiscoverTab = 'suggested';
  suggested: MemberSummary[] = [];
  results: MemberSummary[] = [];
  page = 0;
  hasMore = false;
  total = 0;
  searched = false;
  loading = true;
  failed = false;
  /** Placeholder cards shown while the first page loads. */
  readonly skeletons = [1, 2, 3, 4, 5, 6, 7, 8];
  /** Profile being dismissed from the suggestions, so only its button is disabled. */
  dismissingId: string | null = null;

  ngOnInit(): void {
    this.loadSuggestions();
    this.watchGeoParents();
  }

  /** The list of a place or background filter: read once per session, under the chosen country or state for a state or city. */
  listFor(key: string): Observable<RouReferenceList> {
    return this.references.list$(key);
  }

  /** "Choose Country first." for a state or city filter whose parent is not chosen, otherwise null. */
  blockedHint(key: string): string | null {
    const parentKey = this.references.parentKey(key);
    if (!parentKey || this.references.parentValue(key)) return null;
    const labelKey = this.textFilters.find((filter) => filter.key === parentKey)?.labelKey ?? parentKey;
    return this.translate.instant('customerApp.shared.searchableSelect.chooseFirst', { label: this.translate.instant(labelKey) });
  }

  /** The retry action of a list that could not be read. */
  retryList(key: string): void {
    this.references.retry(key);
  }

  setTab(tab: DiscoverTab): void {
    if (this.tab === tab) return;
    this.tab = tab;
    this.failed = false;
    if (tab === 'suggested') this.loadSuggestions();
    else this.loading = false;
  }

  get filtersUsed(): boolean {
    return hasFilters(this.form.getRawValue() as SearchFilters);
  }

  loadSuggestions(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .suggestions()
      .pipe(finalize(() => this.done()))
      .subscribe({
        next: (matches) => (this.suggested = matches.map(summaryOfMatch)),
        error: () => (this.failed = true),
      });
  }

  search(page = 0): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;
    this.failed = false;
    this.page = page;
    this.service
      .search(this.form.getRawValue() as SearchFilters, page, SEARCH_PAGE_SIZE)
      .pipe(finalize(() => this.done()))
      .subscribe({
        next: (result) => {
          this.results = result.content.map(summaryOfSearch);
          this.hasMore = !result.last;
          this.total = result.totalElements;
          this.searched = true;
        },
        error: () => (this.failed = true),
      });
  }

  reset(): void {
    this.form.reset({ ...EMPTY_FILTERS });
    this.results = [];
    this.searched = false;
    this.page = 0;
  }

  dismiss(member: MemberSummary): void {
    this.dismissingId = member.profileId;
    this.service
      .dismiss(member.profileId)
      .pipe(finalize(() => { this.dismissingId = null; this.cdr.markForCheck(); }))
      .subscribe({
        next: () => {
          this.suggested = this.suggested.filter((m) => m.profileId !== member.profileId);
          this.toast.info(this.translate.instant('customerApp.members.dismissed'));
        },
        error: () => this.toast.error(this.translate.instant('customerApp.members.errors.dismiss')),
      });
  }

  trackMember(_: number, member: MemberSummary): string {
    return member.profileId;
  }

  /** Changing the country or state clears the filter that followed it, so a search never mixes places. */
  private watchGeoParents(): void {
    for (const [childKey, parentKey] of Object.entries(GEO_PARENT_FIELD)) {
      this.form.get(parentKey)?.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => {
        const child = this.form.get(childKey);
        if (child && child.value) child.setValue('');
        this.cdr.markForCheck();
      });
    }
  }

  private done(): void {
    this.loading = false;
    this.cdr.markForCheck();
  }
}
