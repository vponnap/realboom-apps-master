import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, NonNullableFormBuilder, ValidationErrors } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import {
  ALL_PARTIES, DAY_PATTERN, DEFAULT_PAGE_SIZE, FRANCHISE_ADMIN_PRIVILEGES, PAGE_SIZE_OPTIONS, PARTY_LABEL_KEYS,
} from '../franchise-admin.constants';
import { labelKey } from '../franchise-admin.helpers';
import { CommissionParty, CommissionStatement, LedgerEntry, LedgerFilter } from '../franchise-admin.models';
import { FranchiseAdminService, FranchiseErrorService } from '../franchise-admin.service';

export type LedgerTab = 'statement' | 'entries';

/** "From" may not be after "to" (the API answers 400 otherwise). */
export function ledgerRangeValidator(group: AbstractControl): ValidationErrors | null {
  const from = group.get('from')?.value as string;
  const to = group.get('to')?.value as string;
  return from && to && DAY_PATTERN.test(from) && DAY_PATTERN.test(to) && from > to ? { dateOrder: true } : null;
}

/**
 * Franchise ledger and commission statements (`franchise.ledger`): every entry booked in the organization (shadow mode: the figures
 * are what the rules compute, nothing here has been paid) and the per-party totals with net, GST and gross per currency.
 */
@Component({
  selector: 'app-franchise-ledger',
  standalone: false,
  templateUrl: './franchise-ledger.html',
  styleUrl: './franchise-screen.scss',
})
export class FranchiseLedgerScreen implements OnInit {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly service = inject(FranchiseAdminService);
  private readonly errors = inject(FranchiseErrorService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroyRef = inject(DestroyRef);

  readonly privileges = FRANCHISE_ADMIN_PRIVILEGES;
  readonly parties = ALL_PARTIES;
  readonly partyKeys = PARTY_LABEL_KEYS;
  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  readonly canStatement = this.access.can(FRANCHISE_ADMIN_PRIVILEGES.ledgerStatement);
  readonly canEntries = this.access.can(FRANCHISE_ADMIN_PRIVILEGES.ledgerEntries);

  readonly filter = this.fb.group({
    franchiseId: this.fb.control(''),
    party: this.fb.control<CommissionParty | ''>(''),
    partyRef: this.fb.control(''),
    eventType: this.fb.control(''),
    from: this.fb.control(''),
    to: this.fb.control(''),
  }, { validators: ledgerRangeValidator });

  readonly tab = signal<LedgerTab>('statement');
  readonly statement = signal<CommissionStatement | null>(null);
  readonly entries = signal<LedgerEntry[]>([]);
  readonly total = signal(0);
  readonly page = signal(1);
  readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  readonly loading = signal(false);
  readonly loadError = signal('');
  readonly hasEntries = computed(() => this.entries().length > 0);

  ngOnInit(): void {
    this.tab.set(this.canStatement || !this.canEntries ? 'statement' : 'entries');
    this.load();
  }

  select(tab: LedgerTab): void {
    this.tab.set(tab);
    this.load();
  }

  apply(): void {
    this.filter.markAllAsTouched();
    if (this.filter.invalid) {
      return;
    }
    this.page.set(1);
    this.load();
  }

  reset(): void {
    this.filter.reset({ franchiseId: '', party: '', partyRef: '', eventType: '', from: '', to: '' });
    this.page.set(1);
    this.load();
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.load();
  }

  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.page.set(1);
    this.load();
  }

  load(): void {
    this.loadError.set('');
    if (this.tab() === 'statement') {
      this.loadStatement();
    } else {
      this.loadEntries();
    }
  }

  enumLabel(map: Readonly<Record<string, string>>, code: string | null | undefined): string {
    const key = labelKey(map, code);
    return key ? this.translate.instant(key) : code ?? '';
  }

  private currentFilter(): LedgerFilter {
    return this.filter.getRawValue();
  }

  private loadStatement(): void {
    if (!this.canStatement) {
      this.statement.set(null);
      return;
    }
    this.loading.set(true);
    const filter = this.currentFilter();
    this.service.statement({ franchiseId: filter.franchiseId, party: filter.party, partyRef: filter.partyRef, from: filter.from, to: filter.to })
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (statement) => this.statement.set(statement),
        error: (err) => {
          this.statement.set(null);
          this.loadError.set(this.errors.messageFor(err, 'adminFranchise.ledger.loadError'));
        },
      });
  }

  private loadEntries(): void {
    if (!this.canEntries) {
      this.entries.set([]);
      this.total.set(0);
      return;
    }
    this.loading.set(true);
    this.service.listLedgerEntries(this.currentFilter(), this.page() - 1, this.pageSize())
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.entries.set(result?.items ?? []);
          this.total.set(result?.totalElements ?? 0);
        },
        error: (err) => {
          this.entries.set([]);
          this.total.set(0);
          this.loadError.set(this.errors.messageFor(err, 'adminFranchise.ledger.loadError'));
        },
      });
  }
}
