import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TRAIN_ADMIN_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { ClassCommission, CreateClassCommission, UpdateClassCommission } from './class-commissions.models';

const COMMISSIONS_URL = `${TRAIN_ADMIN_URL}/class-commissions`;

/**
 * Class commission CRUD (privileges TRAIN_ADMIN_COMMISSION_LIST_READ / _CREATE / _UPDATE / _DELETE).
 * Create and update bodies are wrapped as `{ requestObject }` by EnvelopeHttpService.
 */
@Injectable({ providedIn: 'root' })
export class TrainCommissionService {
  private readonly api = inject(EnvelopeHttpService);

  list(): Observable<ClassCommission[]> {
    return this.api.get<ClassCommission[]>('train', COMMISSIONS_URL);
  }

  create(body: CreateClassCommission): Observable<ClassCommission> {
    return this.api.post<ClassCommission, CreateClassCommission>('train', COMMISSIONS_URL, {
      ...body,
      class_code: body.class_code.trim().toUpperCase(),
    });
  }

  update(id: number, body: UpdateClassCommission): Observable<void> {
    return this.api.patch<void, UpdateClassCommission>('train', `${COMMISSIONS_URL}/${id}`, body);
  }

  remove(id: number): Observable<void> {
    return this.api.delete<void>('train', `${COMMISSIONS_URL}/${id}`);
  }
}
