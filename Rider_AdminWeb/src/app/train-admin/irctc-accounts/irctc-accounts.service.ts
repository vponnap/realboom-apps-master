import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { EMPTY_STATUS_COUNTS } from './irctc-accounts.constants';
import { IrctcAccountFilter, IrctcAccountPage } from './irctc-accounts.models';
import { map } from 'rxjs/operators';

const ACCOUNTS_URL = `${TRAIN_ADMIN_URL}/irctc-accounts`;

/** Linked IRCTC accounts (privilege TRAIN_ADMIN_IRCTC_ACCOUNT_LIST_READ). Read-only. */
@Injectable({ providedIn: 'root' })
export class TrainIrctcAccountsService {
  private readonly api = inject(EnvelopeHttpService);

  /** One-based `page`; the raw page is read (not PageView) because it carries `statusCounts`. */
  list(page: number, pageSize: number, filter: IrctcAccountFilter): Observable<IrctcAccountPage> {
    return this.api
      .get<IrctcAccountPage>('train', ACCOUNTS_URL, {
        page,
        pageSize,
        status: filter.status === 'All' ? undefined : filter.status,
        query: filter.query.trim() || undefined,
      })
      .pipe(
        map((p) => ({
          items: p?.items ?? [],
          total: p?.total ?? 0,
          page: p?.page ?? page,
          pageSize: p?.pageSize ?? pageSize,
          statusCounts: p?.statusCounts ?? EMPTY_STATUS_COUNTS,
        })),
      );
  }
}
