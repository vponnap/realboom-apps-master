import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { PageView } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { VikalpAllotment } from './vikalp.models';

/** Bookings that opted for Vikalp (privilege TRAIN_ADMIN_VIKALP_READ), newest first, paged. */
@Injectable({ providedIn: 'root' })
export class TrainVikalpService {
  private readonly api = inject(EnvelopeHttpService);

  list(page: number, pageSize: number): Observable<PageView<VikalpAllotment>> {
    return this.api.getPage<VikalpAllotment>('train', `${TRAIN_ADMIN_URL}/vikalp`, page, pageSize);
  }
}
