import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ApiService } from '../../shared/services/api-service';
import { PreferenceInput } from './customer-media.models';

const BASE = '/agent/customers';

/** The calls behind the photos, horoscope and preferences screen. */
@Injectable({ providedIn: 'root' })
export class CustomerMediaService {
  private readonly api = inject(ApiService);

  uploadPhoto(userId: string, file: File): Observable<{ photoId: string; possibleDuplicates?: number | null }> {
    return this.api.post<{ photoId: string; possibleDuplicates?: number | null }>(`${BASE}/${encodeURIComponent(userId)}/photos`, this.form(file));
  }

  uploadHoroscope(userId: string, file: File): Observable<{ documentId: string }> {
    return this.api.post<{ documentId: string }>(`${BASE}/${encodeURIComponent(userId)}/horoscope`, this.form(file));
  }

  savePreference(userId: string, input: PreferenceInput): Observable<unknown> {
    return this.api.put<unknown>(`${BASE}/${encodeURIComponent(userId)}/preference`, input);
  }

  private form(file: File): FormData {
    const form = new FormData();
    form.append('file', file, file.name);
    return form;
  }
}
