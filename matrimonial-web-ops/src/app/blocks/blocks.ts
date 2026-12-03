import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { OpsBlock, Page } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { BLOCKS_COLUMNS, BLOCKS_EMPTY_KEY, BLOCKS_I18N } from './blocks.constants';

@Component({
  selector: 'app-blocks',
  standalone: false,
  templateUrl: './blocks.html',
  styleUrl: './blocks.scss',
})
export class BlocksPage implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private languageSubscription?: Subscription;

  /** Headings are resolved from translation keys, so the set is rebuilt on a language change. */
  columns: RouCommonTableColumn<OpsBlock>[] = [];
  readonly emptyKey = BLOCKS_EMPTY_KEY;
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  blocks: OpsBlock[] = [];
  loading = false;
  errorMessage: string | null = null;

  page = 0;
  size = 20;
  hasMore = false;
  totalItems = 0;

  constructor(private readonly api: ApiService) {}

  ngOnInit(): void {
    this.rebuildColumns();
    this.languageSubscription = merge(this.translate.onLangChange, this.translate.onTranslationChange).subscribe(() =>
      this.rebuildColumns(),
    );
    this.load();
  }

  ngOnDestroy(): void {
    this.languageSubscription?.unsubscribe();
  }

  private rebuildColumns(): void {
    this.columns = BLOCKS_COLUMNS.map(({ labelKey, ...rest }) => ({
      ...rest,
      label: this.translate.instant(labelKey),
    }));
  }

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    this.api.get<Page<OpsBlock>>('/ops/blocks', { page: this.page, size: this.size }).subscribe({
      next: (result) => {
        this.blocks = result.content;
        this.hasMore = !result.last;
        this.totalItems = result.totalElements;
        this.loading = false;
      },
      error: () => {
        this.errorMessage = this.translate.instant(`${BLOCKS_I18N}errors.load`);
        this.loading = false;
      },
    });
  }

  goToPage(page: number): void {
    this.page = page;
    this.load();
  }

  changeSize(size: number): void {
    this.size = size;
    this.page = 0;
    this.load();
  }
}
