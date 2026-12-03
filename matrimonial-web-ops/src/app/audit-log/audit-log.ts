import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';

import { TABLE_PAGE_SIZE_OPTIONS } from '../shared/constants/table-cell.constants';
import { AuditLog, Page } from '../shared/models/models';
import { ApiService } from '../shared/services/api-service';
import { AUDIT_LOG_EMPTY_KEY, AUDIT_LOG_I18N, buildAuditLogColumns } from './audit-log.constants';

@Component({
  selector: 'app-audit-log',
  standalone: false,
  templateUrl: './audit-log.html',
  styleUrl: './audit-log.scss',
})
export class AuditLogPage implements OnInit, OnDestroy {
  private readonly translate = inject(TranslateService);
  private languageSubscription?: Subscription;

  /** Headings are resolved from translation keys, so the set is rebuilt on a language change. */
  columns: RouCommonTableColumn<AuditLog>[] = [];
  readonly emptyKey = AUDIT_LOG_EMPTY_KEY;
  readonly sizeOptions = TABLE_PAGE_SIZE_OPTIONS;

  logs: AuditLog[] = [];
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
    const t = (key: string): string => this.translate.instant(key);
    this.columns = buildAuditLogColumns(t).map(({ labelKey, ...rest }) => ({ ...rest, label: t(labelKey) }));
  }

  load(): void {
    this.loading = true;
    this.errorMessage = null;
    this.api
      .get<Page<AuditLog>>('/ops/audit-logs', { page: this.page, size: this.size })
      .subscribe({
        next: (result) => {
          this.logs = result.content;
          this.hasMore = !result.last;
          this.totalItems = result.totalElements;
          this.loading = false;
        },
        error: () => {
          this.errorMessage = this.translate.instant(`${AUDIT_LOG_I18N}errors.load`);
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
