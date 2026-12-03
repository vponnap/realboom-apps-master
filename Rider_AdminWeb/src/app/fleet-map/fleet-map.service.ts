import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { LOCATION_LIVE_DRIVERS_URL } from '../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../shared/services/envelope-http.service';
import { LiveDriversPage } from './fleet-map.models';

/**
 * Live drivers of Rider_LocationService. Its envelope is `{status, object, errorMsg}` (the 'workflow' kind of the
 * shared client). `page` is zero-based here, exactly as the server takes it.
 */
@Injectable({ providedIn: 'root' })
export class FleetMapService {
  private readonly api = inject(EnvelopeHttpService);

  liveDrivers(page: number, size: number, activeWithinSeconds: number): Observable<LiveDriversPage> {
    return this.api.get<LiveDriversPage>('workflow', LOCATION_LIVE_DRIVERS_URL, { page, size, activeWithinSeconds });
  }
}
