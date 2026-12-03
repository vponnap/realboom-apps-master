import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { TrainAlert } from './alerts.models';

/** Operational alerts (privilege TRAIN_ADMIN_ALERTS_READ); critical first, max 200. */
@Injectable({ providedIn: 'root' })
export class TrainAlertsService {
  private readonly api = inject(EnvelopeHttpService);

  list(): Observable<TrainAlert[]> {
    return this.api.get<TrainAlert[]>('train', `${TRAIN_ADMIN_URL}/alerts`).pipe(map((rows) => rows ?? []));
  }
}
