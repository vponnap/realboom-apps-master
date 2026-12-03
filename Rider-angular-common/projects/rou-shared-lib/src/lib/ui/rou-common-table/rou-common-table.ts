import { Component, ContentChild, ContentChildren, Directive, EventEmitter, Input, Output, QueryList, TemplateRef, inject } from '@angular/core';
import { ROU_COMMON_TABLE_DEFAULT_TEXTS, ROU_COMMON_TABLE_TEXTS, RouCommonTableTexts } from './rou-common-table.texts';

export interface RouCommonTableColumn<T extends object = Record<string, unknown>> {
  /** Dot-path into the row, e.g. "code" or "address.city". */
  key: string;
  /** Already-translated column heading. */
  label: string;
  render?: (row: T) => string;
  /** Header click sorts the rows shown (this page) by the cell text; also emits `sortChange` for server-side sorting. */
  sortable?: boolean;
  /** Shows the full cell text as a tooltip (for long, truncated values). */
  tooltip?: boolean;
}

export type RouSortDirection = 'asc' | 'desc';

export interface RouCommonTableSort {
  key: string;
  direction: RouSortDirection;
}

/** Context handed to the projected `#rowActions` template: `let-row` is the row itself. */
export interface RouCommonTableRowContext<T extends object> {
  $implicit: T;
}

/** Context of a projected cell template: `let-row` is the row. */
export interface RouCommonTableCellContext<T extends object> {
  $implicit: T;
}

/**
 * Marks an `<ng-template>` as the content of one column's cells, for cells that need markup (a badge, a link, two lines)
 * instead of text: `<ng-template rouCell="status" let-row><span class="badge">{{ row.status }}</span></ng-template>`.
 * The key is the column's `key`; a column without such a template renders its text as before.
 */
@Directive({ selector: 'ng-template[rouCell]', standalone: false })
export class RouCommonTableCell<T extends object = Record<string, unknown>> {
  @Input('rouCell') key = '';
  constructor(public readonly template: TemplateRef<RouCommonTableCellContext<T>>) {}
}

/**
 * Reusable table shell used across every list screen -- renders columns/rows generically and
 * projects an optional per-row actions template via #rowActions.
 * Usage:
 *   <rou-common-table [columns]="columns" [rows]="rows" [isLoading]="isLoading">
 *     <ng-template #rowActions let-row>
 *       <button (click)="edit(row)">Edit</button>
 *     </ng-template>
 *   </rou-common-table>
 * The library has no translation dependency: pass `emptyMessage` / `errorMessage` / `actionsLabel`
 * per usage, or provide ROU_COMMON_TABLE_TEXTS once for the app-wide fallbacks.
 */
@Component({
  selector: 'rou-common-table',
  standalone: false,
  templateUrl: './rou-common-table.html',
  styleUrl: './rou-common-table.scss',
})
export class RouCommonTable<T extends object = Record<string, unknown>> {
  private readonly texts: RouCommonTableTexts =
    inject(ROU_COMMON_TABLE_TEXTS, { optional: true }) ?? ROU_COMMON_TABLE_DEFAULT_TEXTS;

  @Input() columns: RouCommonTableColumn<T>[] = [];
  @Input() rows: T[] = [];
  @Input() isLoading = false;
  @Input() hasError = false;
  /** Caller-supplied text; empty falls back to ROU_COMMON_TABLE_TEXTS. */
  @Input() emptyMessage = '';
  @Input() errorMessage = '';
  @Input() showActionsColumn = true;
  @Input() actionsLabel = '';
  /** When set, rows render as clickable and emit `rowClick` -- used to navigate to a detail page. */
  @Input() clickableRows = false;
  @Output() rowClick = new EventEmitter<T>();
  /** Index (in `rows`) of a row to highlight, e.g. the one just edited; null for none. */
  @Input() highlightIndex: number | null = null;
  /** Emitted when a sortable header is clicked: key + direction (third click clears: null). */
  @Output() sortChange = new EventEmitter<RouCommonTableSort | null>();

  /** Whether a row also shows its `#rowDetail` template underneath (an expandable row); false for every row by default. */
  @Input() isRowExpanded: (row: T) => boolean = () => false;
  /** Rows shown as a full-width strip below the row while `isRowExpanded(row)` is true. */
  @ContentChild('rowDetail', { read: TemplateRef }) rowDetailTpl?: TemplateRef<RouCommonTableCellContext<T>>;
  @ContentChildren(RouCommonTableCell) private cellDefs?: QueryList<RouCommonTableCell<T>>;

  sort: RouCommonTableSort | null = null;

  @ContentChild('rowActions', { read: TemplateRef }) rowActionsTpl?: TemplateRef<RouCommonTableRowContext<T>>;

  get actionsHeading(): string {
    return this.actionsLabel || this.texts.actions();
  }

  get emptyText(): string {
    return this.emptyMessage || this.texts.noRecords();
  }

  get errorText(): string {
    return this.errorMessage || this.texts.loadFailed();
  }

  /** Rows in display order: `rows` as given, or sorted by the active column. */
  get displayRows(): T[] {
    const sort = this.sort;
    if (!sort) return this.rows;
    const col = this.columns.find(c => c.key === sort.key);
    if (!col) return this.rows;
    const factor = sort.direction === 'asc' ? 1 : -1;
    return [...this.rows].sort(
      (a, b) => factor * this.cellValue(a, col).localeCompare(this.cellValue(b, col), undefined, { numeric: true }),
    );
  }

  /** Cycles a sortable column: ascending, descending, none. */
  toggleSort(col: RouCommonTableColumn<T>): void {
    if (!col.sortable) return;
    if (this.sort?.key !== col.key) this.sort = { key: col.key, direction: 'asc' };
    else if (this.sort.direction === 'asc') this.sort = { key: col.key, direction: 'desc' };
    else this.sort = null;
    this.sortChange.emit(this.sort);
  }

  /** `aria-sort` value of a header. */
  ariaSort(col: RouCommonTableColumn<T>): 'ascending' | 'descending' | 'none' | null {
    if (!col.sortable) return null;
    if (this.sort?.key !== col.key) return 'none';
    return this.sort.direction === 'asc' ? 'ascending' : 'descending';
  }

  /** The projected template for a column's cells, if the screen supplied one (`<ng-template rouCell="key">`). */
  cellTemplate(col: RouCommonTableColumn<T>): TemplateRef<RouCommonTableCellContext<T>> | null {
    return this.cellDefs?.find(def => def.key === col.key)?.template ?? null;
  }

  /** Whether a row is the highlighted one (index within the given order). */
  isHighlighted(index: number): boolean {
    return this.highlightIndex !== null && this.highlightIndex === index;
  }

  cellValue(row: T, col: RouCommonTableColumn<T>): string {
    if (col.render) return col.render(row);
    const value = this.getByPath(row, col.key);
    if (Array.isArray(value)) return value.length ? value.join(', ') : '—';
    if (value === null || value === undefined || value === '') return '—';
    if (typeof value === 'boolean') return value ? this.texts.yes() : this.texts.no();
    return String(value);
  }

  private getByPath(obj: unknown, path: string): unknown {
    return path.split('.').reduce<unknown>((acc, key) => {
      if (acc === null || acc === undefined || typeof acc !== 'object') return undefined;
      return (acc as Record<string, unknown>)[key];
    }, obj);
  }
}
