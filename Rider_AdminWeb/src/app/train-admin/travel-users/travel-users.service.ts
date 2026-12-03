import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PageView } from '../../shared/models/api-envelopes.models';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { TravelUserAdmin, TravelUserFilter } from './travel-users.models';

const TRAVEL_USERS_URL = `${TRAIN_ADMIN_URL}/travel-users`;

/** Saved passengers of all users (privilege TRAIN_ADMIN_TRAVEL_USER_LIST_READ). Read-only. */
@Injectable({ providedIn: 'root' })
export class TrainTravelUsersService {
  private readonly api = inject(EnvelopeHttpService);

  list(page: number, pageSize: number, filter: TravelUserFilter): Observable<PageView<TravelUserAdmin>> {
    return this.api.getPage<TravelUserAdmin>('train', TRAVEL_USERS_URL, page, pageSize, {
      gender: filter.gender || undefined,
      query: filter.query.trim() || undefined,
    });
  }
}
