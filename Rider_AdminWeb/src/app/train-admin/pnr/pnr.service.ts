import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import { PNR_STATUS_TONES } from './pnr.constants';
import { PnrStatus } from './pnr.models';

/** Admin PNR lookup (privilege TRAIN_ADMIN_PNR_READ; no per-IP rate limiter). */
@Injectable({ providedIn: 'root' })
export class TrainPnrService {
  private readonly api = inject(EnvelopeHttpService);

  lookup(pnr: string): Observable<PnrStatus> {
    return this.api.get<PnrStatus>('train', `${TRAIN_ADMIN_URL}/pnr/${encodeURIComponent(pnr.trim())}`);
  }

  /** Tone for a passenger status such as "CNF", "RAC/3" or "WL/12". */
  toneFor(status: string | null | undefined): StatusTone {
    const code = (status ?? '').split('/')[0].trim().toUpperCase();
    return statusTone(PNR_STATUS_TONES, code);
  }
}
