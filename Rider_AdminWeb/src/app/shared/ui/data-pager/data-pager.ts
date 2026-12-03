import { Component, EventEmitter, Input, Output } from '@angular/core';
import { DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE_OPTIONS } from '../ui.constants';

/**
 * One-based pager for server-paged tables: `<app-data-pager [page]="p" [pageSize]="s" [total]="n"
 * (pageChange)="load($event)" (pageSizeChange)="setSize($event)">`. Emits; the screen reloads and feeds the
 * new values back. Page numbers are always one-based (see PageView).
 */
@Component({
  selector: 'app-data-pager',
  standalone: false,
  templateUrl: './data-pager.html',
  styleUrl: './data-pager.scss',
})
export class DataPager {
  @Input() page = 1;
  @Input() pageSize = DEFAULT_PAGE_SIZE;
  @Input() total = 0;
  @Input() pageSizeOptions: readonly number[] = DEFAULT_PAGE_SIZE_OPTIONS;
  @Input() disabled = false;
  @Output() pageChange = new EventEmitter<number>();
  @Output() pageSizeChange = new EventEmitter<number>();

  get pages(): number {
    return Math.max(1, Math.ceil(this.total / Math.max(this.pageSize, 1)));
  }

  get current(): number {
    return Math.min(Math.max(this.page, 1), this.pages);
  }

  get start(): number {
    return this.total === 0 ? 0 : (this.current - 1) * this.pageSize + 1;
  }

  get end(): number {
    return Math.min(this.current * this.pageSize, this.total);
  }

  get hasPrevious(): boolean {
    return this.current > 1;
  }

  get hasNext(): boolean {
    return this.current < this.pages;
  }

  go(target: number): void {
    const next = Math.min(Math.max(target, 1), this.pages);
    if (this.disabled || next === this.current) return;
    this.pageChange.emit(next);
  }

  changeSize(value: string | number): void {
    const size = Number(value);
    if (this.disabled || !Number.isFinite(size) || size <= 0 || size === this.pageSize) return;
    this.pageSizeChange.emit(size);
  }
}
