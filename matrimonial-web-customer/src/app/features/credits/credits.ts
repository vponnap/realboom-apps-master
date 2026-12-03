import { DatePipe } from '@angular/common';
import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn, rouAmountValue } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { formatMoney } from '../store/store.helpers';
import { journalTypeKey } from './credits.constants';
import { WalletEntry, WalletSummary } from './credits.models';
import { CreditsService } from './credits.service';

/** The member's credits: the balance, per-application totals and the history of credits earned and spent. */
@Component({
  selector: 'app-credits',
  templateUrl: './credits.html',
  styleUrl: './credits.scss',
  standalone: false,
  providers: [DatePipe],
})
export class Credits implements OnInit, OnDestroy {
  private readonly service = inject(CreditsService);
  private readonly translate = inject(TranslateService);
  private readonly datePipe = inject(DatePipe);
  private readonly cdr = inject(ChangeDetectorRef);
  private languageSubscription?: Subscription;

  readonly money = formatMoney;
  summary: WalletSummary | null = null;
  columns: RouCommonTableColumn<WalletEntry>[] = [];
  rows: WalletEntry[] = [];
  page = 0;
  hasMore = false;
  loading = true;
  entriesLoading = true;
  failed = false;
  entriesFailed = false;

  ngOnInit(): void {
    this.buildColumns();
    this.languageSubscription = merge(this.translate.onLangChange, this.translate.onTranslationChange).subscribe(() => this.buildColumns());
    this.load();
    this.loadEntries(0);
  }

  ngOnDestroy(): void {
    this.languageSubscription?.unsubscribe();
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.service
      .summary()
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (summary) => (this.summary = summary),
        error: () => (this.failed = true),
      });
  }

  loadEntries(page: number): void {
    this.entriesLoading = true;
    this.entriesFailed = false;
    this.service
      .entries(page)
      .pipe(finalize(() => { this.entriesLoading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.rows = result.content;
          this.page = page;
          this.hasMore = result.last === false;
        },
        error: () => (this.entriesFailed = true),
      });
  }

  /** True when part of the balance is on hold (a non-zero held amount). */
  hasHeld(summary: WalletSummary): boolean {
    return (rouAmountValue(summary.held) ?? 0) !== 0;
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'postedAt', label: t('customerApp.credits.date'), render: (r) => this.datePipe.transform(r.postedAt, 'medium') ?? '' },
      { key: 'journalType', label: t('customerApp.credits.type'), render: (r) => this.typeLabel(r.journalType) },
      { key: 'description', label: t('customerApp.credits.description') },
      { key: 'amount', label: t('customerApp.credits.amount'), render: (r) => `${r.direction === 'DEBIT' ? '−' : '+'}${formatMoney(r.amount)}` },
      { key: 'balanceAfter', label: t('customerApp.credits.balanceAfter'), render: (r) => formatMoney(r.balanceAfter) },
    ];
  }

  private typeLabel(type: string): string {
    const key = journalTypeKey(type);
    const text = this.translate.instant(key);
    return text === key ? type : text;
  }
}
