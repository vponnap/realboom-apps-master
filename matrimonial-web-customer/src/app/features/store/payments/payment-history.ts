import { DatePipe } from '@angular/common';
import { ChangeDetectorRef, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subscription, merge } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { paymentStatusKey } from '../store.constants';
import { formatMoney } from '../store.helpers';
import { PaymentTransaction } from '../store.models';
import { StoreService } from '../store.service';

/** The member's payments, newest first, in the shared table. */
@Component({
  selector: 'app-payment-history',
  templateUrl: './payment-history.html',
  styleUrl: './payment-history.scss',
  standalone: false,
  providers: [DatePipe],
})
export class PaymentHistory implements OnInit, OnDestroy {
  private readonly store = inject(StoreService);
  private readonly translate = inject(TranslateService);
  private readonly datePipe = inject(DatePipe);
  private readonly cdr = inject(ChangeDetectorRef);
  private languageSubscription?: Subscription;

  columns: RouCommonTableColumn<PaymentTransaction>[] = [];
  rows: PaymentTransaction[] = [];
  page = 0;
  hasMore = false;
  loading = true;
  failed = false;

  ngOnInit(): void {
    this.buildColumns();
    this.languageSubscription = merge(this.translate.onLangChange, this.translate.onTranslationChange).subscribe(() => this.buildColumns());
    this.load(0);
  }

  ngOnDestroy(): void {
    this.languageSubscription?.unsubscribe();
  }

  load(page: number): void {
    this.loading = true;
    this.failed = false;
    this.store
      .payments(page)
      .pipe(finalize(() => { this.loading = false; this.cdr.markForCheck(); }))
      .subscribe({
        next: (result) => {
          this.rows = result.content;
          this.page = page;
          this.hasMore = !result.last;
        },
        error: () => (this.failed = true),
      });
  }

  private buildColumns(): void {
    const t = (key: string) => this.translate.instant(key);
    this.columns = [
      { key: 'createdAt', label: t('customerApp.store.payments.date'), render: (r) => this.datePipe.transform(r.createdAt, 'medium') ?? '' },
      { key: 'productName', label: t('customerApp.store.payments.product') },
      { key: 'amount', label: t('customerApp.store.payments.amount'), render: (r) => formatMoney(r.amount) },
      { key: 'status', label: t('customerApp.store.payments.status'), render: (r) => t(paymentStatusKey(r.status)) },
    ];
  }
}
