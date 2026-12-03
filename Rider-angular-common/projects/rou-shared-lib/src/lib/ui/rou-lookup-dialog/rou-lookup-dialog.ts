import { ChangeDetectorRef, Component, Inject, OnDestroy, OnInit, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable, Subject, Subscription, catchError, debounceTime, distinctUntilChanged, of, switchMap, tap } from 'rxjs';
import { RouCommonTableColumn } from '../rou-common-table/rou-common-table';
import { ROU_LOOKUP_DEFAULT_TEXTS, ROU_LOOKUP_TEXTS, RouLookupTexts } from '../rou-lookup.texts';

/** One page of results from the server. `total` is the number of matches across all pages (omit if unknown). */
export interface RouPickerPage<T> {
  items: T[];
  total?: number | null;
}

export interface RouLookupConfig<T extends object> {
  title: string;
  /** One line under the title, e.g. "Search and tick the people to add". */
  subtitle?: string;
  /** The first column is each record's headline; the other columns are shown beside it as a quieter detail line. */
  columns: RouCommonTableColumn<T>[];
  /** Server-side search: the text typed, the 0-indexed page and the page size. Never load the whole table here. */
  fetch: (query: string, page: number, size: number) => Observable<RouPickerPage<T>>;
  /** Stable id of a record; selections are kept by it across pages and searches. */
  idOf: (item: T) => string;
  multiple?: boolean;
  /** Already-chosen records, shown ticked and as chips. */
  selected?: T[];
  pageSize?: number;
  /** Search only starts once this many characters are typed (use 2-3 for very large sources). Default 0. */
  minQueryLength?: number;
  searchPlaceholder?: string;
  confirmText?: string;
  /** Text for a record in the chips of the selection; defaults to the first column's value. */
  chipLabel?: (item: T) => string;
}

const DEFAULT_PAGE_SIZE = 10;
const SEARCH_DEBOUNCE_MS = 300;

/** Search-and-pick dialog. Open it through RouLookupService. */
@Component({
  selector: 'rou-lookup-dialog',
  standalone: false,
  templateUrl: './rou-lookup-dialog.html',
  styleUrl: './rou-lookup-dialog.scss',
})
export class RouLookupDialog<T extends object> implements OnInit, OnDestroy {
  readonly texts: RouLookupTexts = inject(ROU_LOOKUP_TEXTS, { optional: true }) ?? ROU_LOOKUP_DEFAULT_TEXTS;

  query = '';
  page = 0;
  size: number;
  rows: T[] = [];
  total: number | null = null;
  isLoading = false;
  hasError = false;
  /** Why the last load failed (the server's own message when it sent one). */
  errorMessage = '';
  /** Placeholder rows shown while a page loads. */
  readonly skeleton = [0, 1, 2, 3, 4];
  /** Everyone ticked so far, by id, kept while the search and page change. */
  readonly chosen = new Map<string, T>();

  private readonly requests$ = new Subject<{ query: string; page: number }>();
  private readonly search$ = new Subject<string>();
  private readonly subscriptions = new Subscription();

  constructor(
    private ref: MatDialogRef<RouLookupDialog<T>, T[] | null>,
    @Inject(MAT_DIALOG_DATA) public config: RouLookupConfig<T>,
    private cdr: ChangeDetectorRef,
  ) {
    this.size = config.pageSize ?? DEFAULT_PAGE_SIZE;
    (config.selected ?? []).forEach((item) => this.chosen.set(config.idOf(item), item));
  }

  get multiple(): boolean { return !!this.config.multiple; }
  get minLength(): number { return this.config.minQueryLength ?? 0; }
  get tooShort(): boolean { return this.query.trim().length < this.minLength; }
  get chosenItems(): T[] { return [...this.chosen.values()]; }
  get hasMore(): boolean {
    return this.total != null ? (this.page + 1) * this.size < this.total : this.rows.length === this.size;
  }

  ngOnInit(): void {
    // switchMap drops the answer of an older request when a newer one starts, so fast typing never shows stale rows.
    this.subscriptions.add(this.requests$.pipe(
      tap(() => { this.isLoading = true; this.hasError = false; this.cdr.detectChanges(); }),
      switchMap(({ query, page }) =>
        this.config.fetch(query, page, this.size).pipe(
          catchError((err) => {
            this.hasError = true;
            this.errorMessage = err?.error?.detail ?? err?.error?.message ?? '';
            return of({ items: [] as T[], total: 0 } as RouPickerPage<T>);
          }),
        )),
    ).subscribe((result) => {
      this.rows = result.items ?? [];
      this.total = result.total ?? null;
      this.isLoading = false;
      this.cdr.detectChanges();
    }));
    this.subscriptions.add(
      this.search$.pipe(debounceTime(SEARCH_DEBOUNCE_MS), distinctUntilChanged()).subscribe((q) => this.load(q, 0)),
    );
    this.load('', 0);
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  onQuery(value: string): void {
    this.query = value;
    this.search$.next(value.trim());
  }

  goTo(page: number): void { this.load(this.query.trim(), page); }

  resize(size: number): void { this.size = size; this.load(this.query.trim(), 0); }

  private load(query: string, page: number): void {
    this.page = page;
    if (query.length < this.minLength) {
      this.rows = []; this.total = null; this.isLoading = false; this.cdr.detectChanges();
      return;
    }
    this.requests$.next({ query, page });
  }

  // ---- selection ------------------------------------------------------------------------------

  isChosen(item: T): boolean { return this.chosen.has(this.config.idOf(item)); }

  toggle(item: T): void {
    const id = this.config.idOf(item);
    if (this.multiple) {
      if (this.chosen.has(id)) this.chosen.delete(id); else this.chosen.set(id, item);
    } else {
      this.chosen.clear();
      this.chosen.set(id, item);
    }
  }

  /** In single-select mode a click on a row confirms straight away. */
  rowClick(item: T): void {
    this.toggle(item);
    if (!this.multiple) this.confirm();
  }

  clear(): void { this.chosen.clear(); }

  cell(item: T, column: RouCommonTableColumn<T>): string {
    if (column.render) return column.render(item);
    const value = column.key.split('.').reduce<unknown>((o, k) => (o as Record<string, unknown> | null)?.[k], item);
    return value == null ? '' : String(value);
  }

  label(item: T): string {
    return this.config.chipLabel ? this.config.chipLabel(item) : this.cell(item, this.config.columns[0]);
  }

  /** The quieter second line of a record: every column after the first, joined. */
  meta(item: T): string {
    return this.config.columns.slice(1).map((column) => this.cell(item, column)).filter(Boolean).join('  ·  ');
  }

  /** Up to two capital letters for the round avatar. */
  initials(item: T): string {
    const words = this.label(item).trim().split(/\s+/).filter(Boolean);
    return ((words[0]?.[0] ?? '') + (words.length > 1 ? words[words.length - 1][0] : '')).toUpperCase() || '?';
  }

  /** Reloads the current page after a failure. */
  retry(): void { this.load(this.query.trim(), this.page); }

  trackRow = (_: number, item: T): string => this.config.idOf(item);

  cancel(): void { this.ref.close(null); }

  confirm(): void { this.ref.close(this.chosenItems); }
}
