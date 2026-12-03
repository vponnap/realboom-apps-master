import { Component, OnDestroy, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouCommonTableColumn } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { PNR_ERROR_KEYS, PNR_LENGTH, PNR_PASSENGER_COLUMNS, PNR_PATTERN } from './pnr.constants';
import { PnrPassenger, PnrStatus } from './pnr.models';
import { TrainPnrService } from './pnr.service';

@Component({
  selector: 'app-train-admin-pnr',
  standalone: false,
  templateUrl: './pnr.html',
  styleUrl: './pnr.scss',
})
export class TrainAdminPnr implements OnDestroy {
  private readonly service = inject(TrainPnrService);
  private readonly errors = inject(ApiErrorService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroy$ = new Subject<void>();
  private request$ = new Subject<void>();

  readonly pnrLength = PNR_LENGTH;
  readonly form = this.fb.nonNullable.group({
    pnr: ['', [Validators.required, Validators.pattern(PNR_PATTERN)]],
  });
  readonly passengerColumns: RouCommonTableColumn<PnrPassenger>[] = this.buildPassengerColumns();

  loading = false;
  errorMessage = '';
  result: PnrStatus | null = null;

  get passengers(): PnrPassenger[] {
    return this.result?.passengerList ?? [];
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.request$.complete();
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading = true;
    this.errorMessage = '';
    this.result = null;
    this.request$.next();
    this.service
      .lookup(this.form.getRawValue().pnr)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (status) => {
          this.loading = false;
          this.result = status ?? {};
        },
        error: (e: unknown) => {
          this.loading = false;
          this.errorMessage = this.messageFor(e);
        },
      });
  }

  /** Station as "Name (CODE)", or the code/name alone, or an empty string. */
  station(name: string | undefined, code: string | undefined): string {
    if (name && code && name !== code) return `${name} (${code})`;
    return name || code || '';
  }

  berth(coach: string | undefined, no: string | undefined, code: string | undefined): string {
    return [coach, no, code].filter((p) => !!p).join(' / ');
  }

  /** Passenger headings in the current language plus the plain-text cell renderers. */
  private buildPassengerColumns(): RouCommonTableColumn<PnrPassenger>[] {
    const none = (): string => this.translate.instant('adminShared.fields.none');
    const renderers: Readonly<Record<string, (p: PnrPassenger) => string>> = {
      passengerSerialNumber: (p) => p.passengerSerialNumber ?? '',
      bookingStatus: (p) => p.bookingStatus ?? '',
      currentStatus: (p) => p.currentStatus ?? '',
      bookingBerth: (p) => this.berth(p.bookingCoachId, p.bookingBerthNo, p.bookingBerthCode) || none(),
      currentBerth: (p) => this.berth(p.currentCoachId, p.currentBerthNo, p.currentBerthCode) || none(),
    };
    return PNR_PASSENGER_COLUMNS.map((c) => ({ key: c.key, label: this.translate.instant(c.labelKey), render: renderers[c.key] }));
  }

  private messageFor(e: unknown): string {
    const status = this.errors.toError(e).status;
    const key = PNR_ERROR_KEYS[status];
    return key ? this.translate.instant(key) : this.errors.messageFor(e, 'adminTrainPnr.errors.unknown');
  }
}
