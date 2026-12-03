import { ChangeDetectorRef, Component, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { ApiService } from '../shared/services/api-service';
import { NotificationService } from '../shared/services/notification-service';
import { Item, PageResult } from '../shared/models/models';
import { ItemStatus } from '../shared/models/enums';
import { ItemFormDialog } from './item-form-dialog/item-form-dialog';
import { ItemDetailDialog } from './item-detail-dialog/item-detail-dialog';

@Component({
  selector: 'app-items',
  templateUrl: './items.html',
  styleUrls: ['./items.scss'],
  standalone: false,
})
export class Items implements OnInit {
  items: Item[] = [];
  total = 0;
  loading = false;
  hasError = false;
  lastUpdated: Date | null = null;
  search = '';
  page = 1;
  limit = 20;

  readonly pageSizeOptions = [10, 20, 50, 100];

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.total / this.limit));
  }

  get startItem(): number {
    return this.total === 0 ? 0 : (this.page - 1) * this.limit + 1;
  }

  get endItem(): number {
    return Math.min(this.page * this.limit, this.total);
  }

  get pageNumbers(): number[] {
    const range = 2;
    const start = Math.max(1, this.page - range);
    const end = Math.min(this.totalPages, this.page + range);
    return Array.from({ length: end - start + 1 }, (_, i) => start + i);
  }

  constructor(
    private api: ApiService,
    private notify: NotificationService,
    private dialog: MatDialog,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    this.fetchItems();
  }

  fetchItems(showSnackbar = false): void {
    this.loading = true;
    const params: Record<string, any> = {
      page: this.page - 1,
      size: this.limit,
    };
    if (this.search) params['query'] = this.search;

    this.api.get<PageResult<Item>>('/v1/items', params).subscribe({
      next: (data) => {
        this.hasError = false;
        this.items = data.content || [];
        this.total = data.totalElements || 0;
        this.lastUpdated = new Date();
        if (showSnackbar) {
          this.showLoadMessage();
        }
        this.finishLoading();
      },
      error: (err) => {
        this.hasError = true;
        this.notify.error(this.getErrorMessage(err, 'Failed to load items'));
        this.items = [];
        this.finishLoading();
      },
    });
  }

  onSearch(): void {
    this.page = 1;
    this.fetchItems(true);
  }

  prevPage(): void {
    if (this.page > 1) {
      this.page--;
      this.fetchItems(true);
    }
  }

  nextPage(): void {
    if (this.page < this.totalPages) {
      this.page++;
      this.fetchItems(true);
    }
  }

  goToPage(p: number): void {
    if (p !== this.page) {
      this.page = p;
      this.fetchItems(true);
    }
  }

  onPageSizeChange(): void {
    this.page = 1;
    this.fetchItems(true);
  }

  createItem(): void {
    const dialogRef = this.dialog.open(ItemFormDialog, {
      width: '720px',
      maxWidth: '96vw',
      panelClass: 'item-dialog-panel',
      autoFocus: false,
    });

    dialogRef.afterClosed().subscribe((saved) => {
      if (saved) {
        this.fetchItems();
      }
    });
  }

  editItem(item: Item): void {
    const dialogRef = this.dialog.open(ItemFormDialog, {
      width: '720px',
      maxWidth: '96vw',
      panelClass: 'item-dialog-panel',
      autoFocus: false,
      data: { item },
    });

    dialogRef.afterClosed().subscribe((saved) => {
      if (saved) {
        this.fetchItems();
      }
    });
  }

  openDetail(item: Item): void {
    const dialogRef = this.dialog.open(ItemDetailDialog, {
      width: '640px',
      maxWidth: '96vw',
      panelClass: 'item-dialog-panel',
      data: { itemId: item.id },
    });

    dialogRef.afterClosed().subscribe(() => {
      this.fetchItems();
    });
  }

  getStatusBadgeClass(status: ItemStatus): string {
    const map: Record<ItemStatus, string> = {
      DRAFT: 'badge-status badge-draft',
      PENDING_APPROVAL: 'badge-status badge-pending',
      ACTIVE: 'badge-status badge-active',
      RESTRICTED: 'badge-status badge-restricted',
      DISCONTINUED: 'badge-status badge-discontinued',
      OBSOLETE: 'badge-status badge-obsolete',
    };
    return map[status] || 'badge-status badge-draft';
  }

  formatStatus(status: string): string {
    return status?.replace(/_/g, ' ').toUpperCase() || '';
  }

  formatTrackingMode(mode: string): string {
    return mode?.replace(/_/g, ' ') || '';
  }

  private getErrorMessage(err: any, fallback: string): string {
    return err?.error?.detail || err?.error?.title || fallback;
  }

  private showLoadMessage(): void {
    if (this.items.length === 0) {
      this.notify.info('No items found');
      return;
    }
    this.notify.success(`Loaded ${this.items.length} item(s)`);
  }

  private finishLoading(): void {
    this.loading = false;
    this.cdr.detectChanges();
  }
}
