import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { PageView } from '../shared/models/api-envelopes.models';
import { SOS_URL } from '../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { SosAlert, SosStatusUpdate } from './sos.models';

/**
 * SOS alerts of Rider_RideService. Its envelope is `{status, object, errorMsg}` (same as Workflow) and its lists
 * are Spring pages, so the 'workflow' kind of the shared client fits (zero-based `page`, `size`, plain bodies).
 */
@Injectable({ providedIn: 'root' })
export class SosService {
  private readonly api = inject(EnvelopeHttpService);

  search(page: number, pageSize: number, status?: string, userType?: string): Observable<PageView<SosAlert>> {
    return this.api.getPage<SosAlert>('workflow', `${SOS_URL}/search`, page, pageSize, {
      ...(status ? { status } : {}),
      ...(userType ? { userType } : {}),
    });
  }

  updateStatus(id: string, body: SosStatusUpdate): Observable<SosAlert> {
    return this.api.patch<SosAlert, SosStatusUpdate>('workflow', `${SOS_URL}/${encodeURIComponent(id)}/status`, body);
  }
}
